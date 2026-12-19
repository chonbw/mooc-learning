package com.mooc.learning.service;

import com.mooc.learning.domain.po.PointsRecord;
import com.baomidou.mybatisplus.extension.service.IService;
import com.mooc.learning.domain.vo.PointsStatisticsVO;
import com.mooc.learning.enums.PointsRecordType;

import java.util.List;

/**
 * <p>
 * 学习积分记录，每个月底清零 服务类
 * </p>
 *
 * @author author
 * @since 2026-07-29
 */
public interface IPointsRecordService extends IService<PointsRecord> {

    void addPointsRecord(Long userId, int i, PointsRecordType pointsRecordType);

    List<PointsStatisticsVO> queryMyPointsToday();
}
