package com.mooc.course.service.impl;

import com.mooc.api.client.trade.TradeClient;
import com.mooc.common.exceptions.BadRequestException;
import com.mooc.common.exceptions.ForbiddenException;
import com.mooc.common.exceptions.UnauthorizedException;
import com.mooc.common.utils.UserContext;
import com.mooc.course.domain.dto.CourseReviewCreateDTO;
import com.mooc.course.domain.vo.CourseFeedbackViews.ReviewAggregate;
import com.mooc.course.mapper.CourseFeedbackMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CourseFeedbackServiceTest {
    private final CourseFeedbackMapper mapper = mock(CourseFeedbackMapper.class);
    private final TradeClient trade = mock(TradeClient.class);
    private final CourseFeedbackService service = new CourseFeedbackService(mapper, trade);

    @BeforeEach void setup() { UserContext.setUser(12L); when(mapper.publicCourse(5L)).thenReturn(1L); }
    @AfterEach void cleanUp() { UserContext.removeUser(); }

    @Test void favoriteIsIdempotentAndUsesAuthenticatedUser() {
        doThrow(new DuplicateKeyException("duplicate")).when(mapper).addFavorite(12L, 5L);
        assertTrue(service.favorite(5L).isFavorite());
        assertFalse(service.unfavorite(5L).isFavorite());
        verify(mapper).removeFavorite(12L, 5L);
    }

    @Test void anonymousFavoriteRejected() {
        UserContext.removeUser();
        assertThrows(UnauthorizedException.class, () -> service.favorite(5L));
        verifyNoInteractions(mapper, trade);
    }

    @Test void unpaidCannotReview() {
        when(trade.checkMyLesson(5L)).thenReturn(false);
        assertThrows(ForbiddenException.class, () -> service.review(5L, input(5)));
        verify(mapper, never()).addReview(anyLong(), anyLong(), anyInt(), anyString());
    }

    @Test void paidCanReviewOnceAndRaceIsRejected() {
        when(trade.checkMyLesson(5L)).thenReturn(true);
        assertTrue(service.review(5L, input(5)).isReviewed());
        verify(mapper).addReview(12L, 5L, 5, "说明清楚");
        doThrow(new DuplicateKeyException("duplicate")).when(mapper).addReview(12L, 5L, 5, "说明清楚");
        assertThrows(BadRequestException.class, () -> service.review(5L, input(5)));
    }

    @Test void noReviewsHasNoAverageAndInvalidScoreCannotReachTrade() {
        when(mapper.reviewAggregate(5L)).thenReturn(new ReviewAggregate());
        assertNull(service.reviews(5L, 1, 10).getAverageScore());
        assertTrue(service.reviews(5L, 1, 10).getList().isEmpty());
        assertThrows(BadRequestException.class, () -> service.review(5L, input(6)));
        verifyNoInteractions(trade);
    }

    private CourseReviewCreateDTO input(int score) {
        CourseReviewCreateDTO input = new CourseReviewCreateDTO();
        input.setScore(score);
        input.setContent(" 说明清楚 ");
        return input;
    }
}
