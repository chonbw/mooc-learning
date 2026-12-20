package com.mooc.learning.controller;


import com.mooc.common.utils.BeanUtils;
import com.mooc.common.utils.CollUtils;
import com.mooc.learning.domain.po.PointsBoardSeason;
import com.mooc.learning.domain.query.PointsBoardQuery;
import com.mooc.learning.domain.vo.PointsBoardSeasonVO;
import com.mooc.learning.domain.vo.PointsBoardVO;
import com.mooc.learning.service.IPointsBoardSeasonService;
import com.mooc.learning.service.IPointsBoardService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

/**
 * <p>
 * 学霸天梯榜 前端控制器
 * </p>
 *
 * @author author
 * @since 2026-07-29
 */
@RestController
@RequestMapping("/boards")
@RequiredArgsConstructor
public class PointsBoardController {
    private final IPointsBoardService pointsBoardService;

    private final IPointsBoardSeasonService seasonService;

    @Operation(summary = "分页查询指定赛季的积分排行榜")
    @GetMapping
    public PointsBoardVO queryPointsBoardBySeason(PointsBoardQuery query) {
        return pointsBoardService.queryPointsBoardBySeason(query);
    }

    @Operation(summary = "查询赛季信息列表")
    @GetMapping("/seasons/list")
    public List<PointsBoardSeasonVO> queryPointsBoardSeasons() {
        // 1.获取时间
        LocalDateTime now = LocalDateTime.now();

        // 2.查询赛季列表，必须是当前赛季之前的（开始时间小于等于当前时间）
        List<PointsBoardSeason> list = seasonService.lambdaQuery()
                .le(PointsBoardSeason::getBeginTime, now).orderByAsc(PointsBoardSeason::getBeginTime).list();
        if (CollUtils.isEmpty(list)) {
            return CollUtils.emptyList();
        }
        // 3.返回VO
        return BeanUtils.copyToList(list, PointsBoardSeasonVO.class);
    }
}
