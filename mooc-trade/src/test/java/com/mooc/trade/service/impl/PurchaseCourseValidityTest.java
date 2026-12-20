package com.mooc.trade.service.impl;

import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import static org.junit.jupiter.api.Assertions.*;

class PurchaseCourseValidityTest {
    private final LocalDateTime paidAt = LocalDateTime.of(2026, 12, 20, 21, 6, 4);

    @Test void paymentUsesMonthsLikeLearningService() {
        assertEquals(paidAt.plusYears(1), PurchaseCourseValidity.expiresAfterPayment(paidAt, 12));
    }

    @Test void legacyMinutesRowIsStillValidWithinPaidMonths() {
        assertTrue(PurchaseCourseValidity.isValid(paidAt.plusMinutes(12), paidAt, 12, paidAt.plusHours(1)));
        assertFalse(PurchaseCourseValidity.isValid(paidAt.plusMinutes(12), paidAt, 12, paidAt.plusYears(1)));
    }

    @Test void unrelatedExpiredRowAndUnknownPaymentFailClosed() {
        assertFalse(PurchaseCourseValidity.isValid(paidAt.plusMinutes(30), paidAt, 12, paidAt.plusHours(1)));
        assertFalse(PurchaseCourseValidity.isValid(paidAt.plusMinutes(12), null, 12, paidAt.plusHours(1)));
        assertFalse(PurchaseCourseValidity.isValid(null, paidAt, 12, paidAt.plusHours(1)));
    }

    @Test void currentValidStoredExpiryDoesNotRequirePaymentReconstruction() {
        assertTrue(PurchaseCourseValidity.isValid(paidAt.plusMonths(12), null, 12, paidAt.plusDays(2)));
    }
}
