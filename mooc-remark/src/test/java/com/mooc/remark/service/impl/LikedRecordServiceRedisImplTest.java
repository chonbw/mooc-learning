package com.mooc.remark.service.impl;

import com.mooc.api.client.learning.LearningClient;
import com.mooc.common.autoconfigure.mq.RabbitMqHelper;
import com.mooc.common.exceptions.BadRequestException;
import com.mooc.common.utils.UserContext;
import com.mooc.remark.constants.RedisConstants;
import com.mooc.remark.domain.dto.LikeRecordFormDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class LikedRecordServiceRedisImplTest {
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final LearningClient learning = mock(LearningClient.class);
    private final LikedRecordServiceRedisImpl service =
            new LikedRecordServiceRedisImpl(mock(RabbitMqHelper.class), redis, learning);

    @BeforeEach
    void login() {
        UserContext.setUser(12L);
    }

    @AfterEach
    void logout() {
        UserContext.removeUser();
    }

    @Test
    void noteLikeUsesAnIsolatedSetAndUnlikeUsesTheSameId() {
        when(learning.isLikeable(7L, "NOTE")).thenReturn(true);
        service.addLikeRecord(form("NOTE", true));
        service.addLikeRecord(form("NOTE", false));
        List<String> keys = List.of(RedisConstants.LIKES_BIZ_KEY_PREFIX + "NOTE:7",
                RedisConstants.LIKES_TIMES_KEY_PREFIX + "NOTE");
        verify(redis).execute(any(org.springframework.data.redis.core.script.RedisScript.class),
                eq(keys), eq("1"), eq("12"), eq("7"));
        verify(redis).execute(any(org.springframework.data.redis.core.script.RedisScript.class),
                eq(keys), eq("0"), eq("12"), eq("7"));
    }

    @Test
    void rejectsMissingPrivateOrHiddenTargetBeforeRedisWrite() {
        when(learning.isLikeable(7L, "NOTE")).thenReturn(false);
        assertThrows(BadRequestException.class, () -> service.addLikeRecord(form("NOTE", true)));
        verifyNoInteractions(redis);
    }

    @Test
    void rejectsUnknownBusinessTypeBeforeAnyRemoteCall() {
        assertThrows(BadRequestException.class, () -> service.addLikeRecord(form("OTHER", true)));
        verifyNoInteractions(learning, redis);
    }

    @Test
    void liveReadPreservesRealZeroAndDoesNotInventFallbackValues() {
        var states = LikedRecordServiceRedisImpl.zipNoteLikeStates(
                List.of(7L, 10L), List.of(0L, false, 3L, true));
        assertEquals(2, states.size());
        assertEquals(0, states.get(0).getLikedTimes());
        assertEquals(false, states.get(0).isLiked());
        assertEquals(3, states.get(1).getLikedTimes());
        assertEquals(true, states.get(1).isLiked());
        assertEquals(0, LikedRecordServiceRedisImpl.zipNoteLikeStates(List.of(7L), List.of(0L)).size());
    }

    private LikeRecordFormDTO form(String type, boolean liked) {
        LikeRecordFormDTO dto = new LikeRecordFormDTO();
        dto.setBizId(7L);
        dto.setBizType(type);
        dto.setLiked(liked);
        return dto;
    }
}
