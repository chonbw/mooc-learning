package com.mooc.remark.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.mooc.api.dto.remark.LikedTimesDTO;
import com.mooc.api.dto.remark.NoteLikeStateDTO;
import com.mooc.api.client.learning.LearningClient;
import com.mooc.common.exceptions.BadRequestException;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import com.mooc.common.autoconfigure.mq.RabbitMqHelper;
import com.mooc.common.utils.CollUtils;
import com.mooc.common.utils.StringUtils;
import com.mooc.common.utils.UserContext;
import com.mooc.remark.constants.RedisConstants;
import com.mooc.remark.domain.dto.LikeRecordFormDTO;
import com.mooc.remark.domain.po.LikedRecord;
import com.mooc.remark.mapper.LikedRecordMapper;
import com.mooc.remark.service.ILikedRecordService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.connection.StringRedisConnection;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Collections;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.mooc.common.constants.MqConstants.Exchange.LIKE_RECORD_EXCHANGE;
import static com.mooc.common.constants.MqConstants.Key.LIKED_TIMES_KEY_TEMPLATE;

/**
 * <p>
 * 点赞记录表 服务实现类
 * </p>
 *
 * @author 虎哥
 */
@Service
@RequiredArgsConstructor
public class LikedRecordServiceRedisImpl extends ServiceImpl<LikedRecordMapper, LikedRecord> implements ILikedRecordService {

    private final RabbitMqHelper mqHelper;
    private final StringRedisTemplate redisTemplate;
    private final LearningClient learningClient;

    private static final DefaultRedisScript<Long> UPDATE_LIKE = new DefaultRedisScript<>(
            "local changed; if ARGV[1] == '1' then changed = redis.call('SADD', KEYS[1], ARGV[2]); "
                    + "else changed = redis.call('SREM', KEYS[1], ARGV[2]); end; "
                    + "if changed > 0 then redis.call('ZADD', KEYS[2], redis.call('SCARD', KEYS[1]), ARGV[3]); end; "
                    + "return changed;", Long.class);

    private static String likeKey(String bizType, Long id) {
        return RedisConstants.LIKES_BIZ_KEY_PREFIX + ("NOTE".equals(bizType) ? "NOTE:" : "") + id;
    }

    @Override
    public void addLikeRecord(LikeRecordFormDTO recordDTO) {
        Long userId = UserContext.getUser();
        Long id = recordDTO.getBizId();
        String type = recordDTO.getBizType();
        if (userId == null || id == null || id <= 0 || (!"QA".equals(type) && !"NOTE".equals(type))) {
            throw new BadRequestException("无效的点赞操作");
        }
        if (!Boolean.TRUE.equals(learningClient.isLikeable(id, type))) {
            throw new BadRequestException("点赞对象不存在或不可点赞");
        }
        redisTemplate.execute(UPDATE_LIKE, List.of(likeKey(type, id), RedisConstants.LIKES_TIMES_KEY_PREFIX + type),
                Boolean.TRUE.equals(recordDTO.getLiked()) ? "1" : "0", userId.toString(), id.toString());
    }

    @Override
    public Set<Long> isBizLiked(List<Long> bizIds) {
        return readUserLikes("QA", bizIds);
    }

    @Override
    public Set<Long> isNoteLiked(List<Long> bizIds) {
        return readUserLikes("NOTE", bizIds);
    }

    @Override
    public List<NoteLikeStateDTO> queryNoteLikeStates(List<Long> bizIds) {
        if (CollUtils.isEmpty(bizIds)) return Collections.emptyList();
        if (bizIds.size() > 200) throw new BadRequestException("最多查询 200 条笔记");
        Long userId = UserContext.getUser();
        if (userId == null) return Collections.emptyList();
        List<Long> ids = bizIds.stream().filter(Objects::nonNull).filter(id -> id > 0)
                .distinct().collect(Collectors.toList());
        if (ids.isEmpty()) return Collections.emptyList();
        List<Object> pipeline = redisTemplate.executePipelined((RedisCallback<Object>) connection -> {
            StringRedisConnection src = (StringRedisConnection) connection;
            for (Long id : ids) {
                String key = likeKey("NOTE", id);
                src.sCard(key);
                src.sIsMember(key, userId.toString());
            }
            return null;
        });
        return zipNoteLikeStates(ids, pipeline);
    }

    static List<NoteLikeStateDTO> zipNoteLikeStates(List<Long> ids, List<Object> pipeline) {
        // A failed/incomplete Redis read is distinct from a successful zero count.
        if (pipeline == null || pipeline.size() != ids.size() * 2) return Collections.emptyList();
        List<NoteLikeStateDTO> snapshots = new ArrayList<>(ids.size());
        for (int i = 0; i < ids.size(); i++) {
            Object count = pipeline.get(i * 2);
            Object liked = pipeline.get(i * 2 + 1);
            if (!(count instanceof Number) || !(liked instanceof Boolean)) continue;
            long total = Math.max(0L, ((Number) count).longValue());
            snapshots.add(new NoteLikeStateDTO(ids.get(i), Boolean.TRUE.equals(liked),
                    (int) Math.min(Integer.MAX_VALUE, total)));
        }
        return snapshots;
    }

    private Set<Long> readUserLikes(String bizType, List<Long> bizIds) {
        Long userId = UserContext.getUser();
        if (userId == null || CollUtils.isEmpty(bizIds)) return CollUtils.emptySet();
        // 2.查询点赞状态
        List<Object> objects = redisTemplate.executePipelined((RedisCallback<Object>) connection -> {
            StringRedisConnection src = (StringRedisConnection) connection;
            for (Long bizId : bizIds) {
                String key = likeKey(bizType, bizId);
                src.sIsMember(key, userId.toString());
            }
            return null;
        });
        // 3.返回结果
        return IntStream.range(0, objects.size())
                .filter(i -> (boolean) objects.get(i))
                .mapToObj(bizIds::get)
                .collect(Collectors.toSet());
    }

    @Override
    public void readLikedTimesAndSendMessage(String bizType, int maxBizSize) {
        // 1.读取并移除Redis中缓存的点赞总数
        String key = RedisConstants.LIKES_TIMES_KEY_PREFIX + bizType;
        Set<ZSetOperations.TypedTuple<String>> tuples = redisTemplate.opsForZSet().popMin(key, maxBizSize);
        if (CollUtils.isEmpty(tuples)) {
            return;
        }
        // 2.数据转换
        List<LikedTimesDTO> list = new ArrayList<>(tuples.size());
        for (ZSetOperations.TypedTuple<String> tuple : tuples) {
            String bizId = tuple.getValue();
            Double likedTimes = tuple.getScore();
            if (bizId == null || likedTimes == null) {
                continue;
            }
            list.add(LikedTimesDTO.of(Long.valueOf(bizId), likedTimes.intValue()));
        }
        // 3.发送MQ消息
        mqHelper.send(
                LIKE_RECORD_EXCHANGE,
                StringUtils.format(LIKED_TIMES_KEY_TEMPLATE, bizType),
                list);
    }

}
