package com.mooc.learning.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.mooc.api.client.user.UserClient;
import com.mooc.api.dto.user.UserDTO;
import com.mooc.common.utils.CollUtils;
import com.mooc.common.utils.DateUtils;
import com.mooc.common.utils.UserContext;
import com.mooc.learning.constants.RedisConstants;
import com.mooc.learning.domain.po.PointsBoard;
import com.mooc.learning.domain.query.PointsBoardQuery;
import com.mooc.learning.domain.vo.PointsBoardItemVO;
import com.mooc.learning.domain.vo.PointsBoardVO;
import com.mooc.learning.mapper.PointsBoardMapper;
import com.mooc.learning.domain.po.PointsBoardSeason;
import com.mooc.learning.mapper.PointsBoardSeasonMapper;
import com.mooc.learning.service.IPointsBoardService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.mooc.learning.utils.TableInfoContext;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.BoundZSetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

import static com.mooc.learning.constants.LearningConstants.POINTS_BOARD_TABLE_PREFIX;

/**
 * <p>
 * 学霸天梯榜 服务实现类
 * </p>
 *
 * @author author
 * @since 2026-07-29
 */
@Service
@RequiredArgsConstructor
public class PointsBoardServiceImpl extends ServiceImpl<PointsBoardMapper, PointsBoard> implements IPointsBoardService {

    private final StringRedisTemplate redisTemplate;

    private final UserClient userClient;
    private final PointsBoardSeasonMapper seasons;

    @Override
    public PointsBoardVO queryPointsBoardBySeason(PointsBoardQuery query) {
        // 1.判断是否是查询当前赛季
        Long season = query.getSeason();
        PointsBoardVO vo = new PointsBoardVO();
        vo.setBoardList(Collections.emptyList());
        vo.setRank(0);
        vo.setPoints(0);
        LocalDateTime now = LocalDateTime.now();
        String key = RedisConstants.POINTS_BOARD_KEY_PREFIX + now.format(DateUtils.POINTS_BOARD_SUFFIX_FORMATTER);
        boolean archived = false;
        if (season != null && season != 0) {
            PointsBoardSeason selected = seasons.selectById(season);
            if (selected == null || selected.getBeginTime().isAfter(now.toLocalDate())) return vo;
            archived = baseMapper.countBoardTable(POINTS_BOARD_TABLE_PREFIX + season) > 0;
            // 部分旧赛季尚未归档，按赛季起始月份读取原 Redis 榜单。
            key = RedisConstants.POINTS_BOARD_KEY_PREFIX +
                    selected.getBeginTime().format(DateUtils.POINTS_BOARD_SUFFIX_FORMATTER);
        }
        PointsBoard myBoard;
        List<PointsBoard> list;
        if (archived) {
            try {
                myBoard = queryMyHistoryBoard(season);
                list = queryHistoryBoardList(query);
            } finally {
                TableInfoContext.remove();
            }
        } else {
            myBoard = queryMyCurrentBoard(key);
            list = queryCurrentBoardList(key, query.getPageNo(), query.getPageSize());
        }
        if (myBoard != null) {
            vo.setPoints(myBoard.getPoints());
            vo.setRank(myBoard.getRank());
        }
        if (CollUtils.isEmpty(list)) {
            return vo;
        }
        // 4.2.查询用户信息
        Set<Long> uIds = list.stream().map(PointsBoard::getUserId).collect(Collectors.toSet());
        List<UserDTO> users = userClient.queryUserByIds(uIds);
        Map<Long, String> userMap = new HashMap<>(uIds.size());
        if(CollUtils.isNotEmpty(users)) {
            userMap = users.stream().collect(Collectors.toMap(UserDTO::getId, UserDTO::getName));
        }
        // 4.3.转换VO
        List<PointsBoardItemVO> items = new ArrayList<>(list.size());
        for (PointsBoard p : list) {
            PointsBoardItemVO v = new PointsBoardItemVO();
            v.setPoints(p.getPoints());
            v.setRank(p.getRank());
            v.setName(userMap.getOrDefault(p.getUserId(), "学员" + p.getUserId()));
            items.add(v);
        }
        vo.setBoardList(items);
        return vo;
    }

    @Override
    public void createPointsBoardTableBySeason(Integer season) {
        getBaseMapper().createPointsBoardTable(POINTS_BOARD_TABLE_PREFIX + season);
    }

    private List<PointsBoard> queryHistoryBoardList(PointsBoardQuery query) {
        // 1.计算表名
        TableInfoContext.setInfo(POINTS_BOARD_TABLE_PREFIX + query.getSeason());
        // 2.查询数据
        // 榜单只返回列表；自动 COUNT 先于动态分表改写，会误读空的模板表。
        Page<PointsBoard> page = lambdaQuery().orderByAsc(PointsBoard::getId)
                .page(new Page<>(query.getPageNo(), query.getPageSize(), false));
        // 3.数据处理
        List<PointsBoard> records = page.getRecords();
        if (CollUtils.isEmpty(records)) {
            return CollUtils.emptyList();
        }
        records.forEach(b -> b.setRank(b.getId().intValue()));
        return records;
    }

    @Override
    public List<PointsBoard> queryCurrentBoardList(String key, Integer pageNo, Integer pageSize) {
        // 1.计算分页
        int from = (pageNo - 1) * pageSize;
        // 2.查询
        Set<ZSetOperations.TypedTuple<String>> tuples = redisTemplate.opsForZSet()
                .reverseRangeWithScores(key, from, from + pageSize - 1);
        if (CollUtils.isEmpty(tuples)) {
            return CollUtils.emptyList();
        }
        // 3.封装
        int rank = from + 1;
        List<PointsBoard> list = new ArrayList<>(tuples.size());
        for (ZSetOperations.TypedTuple<String> tuple : tuples) {
            String userId = tuple.getValue();
            Double points = tuple.getScore();
            if (userId == null || points == null) {
                continue;
            }
            PointsBoard p = new PointsBoard();
            p.setUserId(Long.valueOf(userId));
            p.setPoints(points.intValue());
            p.setRank(rank++);
            list.add(p);
        }
        return list;
    }

    private PointsBoard queryMyHistoryBoard(Long season) {
        // 1.获取登录用户
        Long userId = UserContext.getUser();
        // 2.计算表名
        TableInfoContext.setInfo(POINTS_BOARD_TABLE_PREFIX + season);
        // 3.查询数据
        Optional<PointsBoard> opt = lambdaQuery().eq(PointsBoard::getUserId, userId).oneOpt();
        if (opt.isEmpty()) {
            return null;
        }
        // 4.转换数据
        PointsBoard pointsBoard = opt.get();
        pointsBoard.setRank(pointsBoard.getId().intValue());
        return pointsBoard;
    }

    private PointsBoard queryMyCurrentBoard(String key) {
        // 1.绑定key
        BoundZSetOperations<String, String> ops = redisTemplate.boundZSetOps(key);
        // 2.获取当前用户信息
        String userId = UserContext.getUser().toString();
        // 3.查询积分
        Double points = ops.score(userId);
        // 4.查询排名
        Long rank = ops.reverseRank(userId);
        // 5.封装返回
        PointsBoard p = new PointsBoard();
        p.setPoints(points == null ? 0 : points.intValue());
        p.setRank(rank == null ? 0 : rank.intValue() + 1);
        return p;
    }
}
