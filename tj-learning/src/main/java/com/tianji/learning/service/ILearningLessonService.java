package com.tianji.learning.service;

import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.domain.query.PageQuery;
import com.tianji.learning.domain.po.LearningLesson;
import com.baomidou.mybatisplus.extension.service.IService;
import com.tianji.learning.domain.vo.LearningLessonVO;
import com.tianji.learning.domain.vo.LearningPlanPageVO;

import java.util.List;

/**
 * <p>
 * 学生课程表 服务类
 * </p>
 *
 * @author author
 * @since 2026-07-11
 */
public interface ILearningLessonService extends IService<LearningLesson> {
    // 添加课程到课程表
    void addUserLessons(Long userId, List<Long> courseIds);
    // 分页查询我的课表
    PageDTO<LearningLessonVO> queryMyLessons(PageQuery query);
    // 查询我最近学习的课程
    LearningLessonVO queryMyCurrentLesson();
    // 根据id查询指定课程的学习状态
    LearningLessonVO queryLessonByCourseId(Long courseId);
    // 删除课表中的某课程
    void deleteCourseFromLesson(Long userId, Long courseId);
    // 校验当前课程是否已经报名
    Long isLessonValid(Long courseId);
    // 统计课程学习人数
    Integer countLearningLessonByCourse(Long courseId);

    LearningLesson queryByUserAndCourseId(Long userId, Long courseId);

    void createLearningPlan(Long courseId, Integer freq);

    LearningPlanPageVO queryMyPlans(PageQuery query);
}
