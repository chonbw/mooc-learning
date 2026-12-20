package com.mooc.course.service.impl;

import com.mooc.api.client.trade.TradeClient;
import com.mooc.common.exceptions.BadRequestException;
import com.mooc.common.exceptions.ForbiddenException;
import com.mooc.common.exceptions.UnauthorizedException;
import com.mooc.common.utils.UserContext;
import com.mooc.course.domain.dto.CourseReviewCreateDTO;
import com.mooc.course.domain.vo.CourseFeedbackViews.*;
import com.mooc.course.mapper.CourseFeedbackMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import java.util.Collections;

@Service
@RequiredArgsConstructor
public class CourseFeedbackService {
    private final CourseFeedbackMapper mapper;
    private final TradeClient tradeClient;

    public FavoriteStatus favoriteStatus(long courseId) {
        long userId = currentUser();
        checkCourseId(courseId);
        return new FavoriteStatus(mapper.hasFavorite(userId, courseId) > 0);
    }

    public FavoriteStatus favorite(long courseId) {
        long userId = currentUser();
        requireVisibleCourse(courseId);
        try {
            mapper.addFavorite(userId, courseId);
        } catch (DuplicateKeyException ignored) {
            // The composite key makes repeated requests safe.
        }
        return new FavoriteStatus(true);
    }

    public FavoriteStatus unfavorite(long courseId) {
        long userId = currentUser();
        checkCourseId(courseId);
        mapper.removeFavorite(userId, courseId);
        return new FavoriteStatus(false);
    }

    public FavoritePage favorites(int pageNo, int pageSize) {
        long userId = currentUser();
        long offset = offset(pageNo, pageSize);
        long total = mapper.favoriteTotal(userId);
        return new FavoritePage(total, pages(total, pageSize), offset >= total
                ? Collections.emptyList() : mapper.favoriteRows(userId, pageSize, offset));
    }

    public ReviewPage reviews(long courseId, int pageNo, int pageSize) {
        requireVisibleCourse(courseId);
        long offset = offset(pageNo, pageSize);
        ReviewAggregate summary = mapper.reviewAggregate(courseId);
        long total = summary.getTotal();
        return new ReviewPage(total, pages(total, pageSize), summary.getAverageScore(), offset >= total
                ? Collections.emptyList() : mapper.reviewRows(courseId, pageSize, offset));
    }

    public ReviewStatus myReview(long courseId) {
        long userId = currentUser();
        requireVisibleCourse(courseId);
        boolean reviewed = mapper.hasReview(userId, courseId) > 0;
        return new ReviewStatus(reviewed, !reviewed && Boolean.TRUE.equals(tradeClient.checkMyLesson(courseId)));
    }

    public ReviewStatus review(long courseId, CourseReviewCreateDTO input) {
        long userId = currentUser();
        requireVisibleCourse(courseId);
        if (input == null || input.getScore() == null || input.getScore() < 1 || input.getScore() > 5
                || input.getContent() == null || input.getContent().isBlank() || input.getContent().length() > 500) {
            throw new BadRequestException("请填写1至5星评分和500字以内的评价");
        }
        if (mapper.hasReview(userId, courseId) > 0) {
            throw new BadRequestException("该课程已评价");
        }
        if (!Boolean.TRUE.equals(tradeClient.checkMyLesson(courseId))) {
            throw new ForbiddenException("仅可评价已购买或报名且仍有效的课程");
        }
        try {
            mapper.addReview(userId, courseId, input.getScore(), input.getContent().strip());
        } catch (DuplicateKeyException e) {
            throw new BadRequestException("该课程已评价");
        }
        return new ReviewStatus(true, false);
    }

    private long currentUser() {
        Long userId = UserContext.getUser();
        if (userId == null || userId <= 0) throw new UnauthorizedException("请先登录");
        return userId;
    }

    private void checkCourseId(long courseId) {
        if (courseId <= 0) throw new BadRequestException("课程编号无效");
    }

    private void requireVisibleCourse(long courseId) {
        checkCourseId(courseId);
        if (mapper.publicCourse(courseId) == 0) throw new BadRequestException("课程不存在或不可访问");
    }

    private long offset(int pageNo, int pageSize) {
        if (pageNo < 1 || pageSize < 1 || pageSize > 50) throw new BadRequestException("分页参数无效");
        return ((long) pageNo - 1) * pageSize;
    }

    private long pages(long total, int size) {
        return total / size + (total % size == 0 ? 0 : 1);
    }
}
