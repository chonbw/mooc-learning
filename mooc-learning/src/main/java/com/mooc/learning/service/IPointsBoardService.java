package com.mooc.learning.service;

import com.mooc.learning.domain.po.PointsBoard;
import com.baomidou.mybatisplus.extension.service.IService;
import com.mooc.learning.domain.query.PointsBoardQuery;
import com.mooc.learning.domain.vo.PointsBoardVO;

import java.util.List;

/**
 * <p>
 * 学霸天梯榜 服务类
 * </p>
 *
 * @author author
 * @since 2026-07-29
 */
public interface IPointsBoardService extends IService<PointsBoard> {

    PointsBoardVO queryPointsBoardBySeason(PointsBoardQuery query);

    void createPointsBoardTableBySeason(Integer season);

    List<PointsBoard> queryCurrentBoardList(String key, Integer pageNo, Integer pageSize);
}
