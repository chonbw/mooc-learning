package com.mooc.promotion.service.impl;

import com.mooc.common.autoconfigure.mq.RabbitMqHelper;
import com.mooc.common.exceptions.DbException;
import com.mooc.promotion.domain.dto.UserCouponDTO;
import com.mooc.promotion.domain.po.CouponReceiveOutbox;
import com.mooc.promotion.mapper.CouponReceiveOutboxMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CouponOutboxServiceTest {
    private CouponReceiveOutboxMapper mapper;
    private RabbitMqHelper mq;
    private CouponOutboxService service;
    private UserCouponDTO message;
    private CouponReceiveOutbox record;

    @BeforeEach
    void setUp() {
        mapper = mock(CouponReceiveOutboxMapper.class);
        mq = mock(RabbitMqHelper.class);
        service = new CouponOutboxService(mapper, mq);
        message = UserCouponDTO.builder().requestId("request-1").userId(1L).couponId(2L).build();
        record = new CouponReceiveOutbox();
        record.setRequestId("request-1");
        record.setUserId(1L);
        record.setCouponId(2L);
        record.setAttemptCount(0);
        when(mapper.findPending()).thenReturn(Collections.singletonList(record));
    }

    @Test
    void enqueueGeneratesStableIdBeforeSaving() {
        message.setRequestId(null);
        when(mapper.insert(message)).thenReturn(1);
        service.enqueue(message);
        assertNotNull(message.getRequestId());
        verify(mapper).insert(message);
        verifyNoInteractions(mq);
    }

    @Test
    void duplicateEnqueueReusesMatchingRecord() {
        when(mapper.insert(message)).thenThrow(new DuplicateKeyException("duplicate"));
        when(mapper.find("request-1")).thenReturn(record);
        assertDoesNotThrow(() -> service.enqueue(message));
    }

    @Test
    void ambiguousInsertWithMatchingRecordIsAccepted() {
        when(mapper.insert(message)).thenThrow(new IllegalStateException("connection lost"));
        when(mapper.find("request-1")).thenReturn(record);
        assertDoesNotThrow(() -> service.enqueue(message));
    }

    @Test
    void ambiguousInsertWithoutRecordDoesNotPermitStockCompensation() {
        when(mapper.insert(message)).thenThrow(new IllegalStateException("connection lost"));
        assertThrows(CouponOutboxService.EnqueueUncertainException.class, () -> service.enqueue(message));
    }

    @Test
    void losingClaimDoesNotSend() {
        service.dispatchPending();
        verify(mapper).claim("request-1", 0);
        verifyNoInteractions(mq);
    }

    @Test
    void confirmedMessageMarksSentWithSameRequestId() {
        when(mapper.claim("request-1", 0)).thenReturn(1);
        service.dispatchPending();
        verify(mq).sendConfirmed(anyString(), anyString(), eq(message), eq("request-1"));
        verify(mapper).markSent("request-1", 1);
        verify(mapper, never()).retry(anyString(), anyInt(), anyInt(), anyString());
    }

    @Test
    void failedSendRetriesWithSameIdAndBackoff() {
        when(mapper.claim("request-1", 0)).thenReturn(1);
        doThrow(new IllegalStateException("timeout")).when(mq).sendConfirmed(anyString(), anyString(), eq(message), eq("request-1"));
        service.dispatchPending();
        verify(mapper).retry("request-1", 1, 2, "timeout");
        verify(mapper, never()).markSent(anyString(), anyInt());
    }

    @Test
    void consumptionClaimAndDuplicateAreDistinct() {
        when(mapper.markConsumed(message)).thenReturn(1, 0);
        record.setConsumed(true);
        when(mapper.find("request-1")).thenReturn(record);
        assertTrue(service.claimConsumption(message));
        assertFalse(service.claimConsumption(message));
    }

    @Test
    void mismatchedConsumptionCannotBeSilentlyAcknowledged() {
        record.setCouponId(99L);
        record.setConsumed(true);
        when(mapper.find("request-1")).thenReturn(record);
        assertThrows(DbException.class, () -> service.claimConsumption(message));
    }
}