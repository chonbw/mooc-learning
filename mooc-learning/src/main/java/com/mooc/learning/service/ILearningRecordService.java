package com.mooc.learning.service;

import com.mooc.api.dto.leanring.LearningLessonDTO;
import com.mooc.api.dto.leanring.LearningRecordFormDTO;
import com.mooc.learning.domain.po.LearningRecord;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 * 学习记录表 服务类
 * </p>
 *
 * @author author
 * @since 2026-07-13
 */
public interface ILearningRecordService extends IService<LearningRecord> {

    LearningLessonDTO queryLearningRecordByCourse(Long courseId);

    void addLearningRecord(LearningRecordFormDTO formDTO);
}
