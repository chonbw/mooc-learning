package com.mooc.trade.service.impl;

import java.time.LocalDateTime;

final class PurchaseCourseValidity {
    private PurchaseCourseValidity() {}

    static LocalDateTime expiresAfterPayment(LocalDateTime paidAt, int months) {
        return paidAt.plusMonths(months);
    }

    static boolean isValid(LocalDateTime storedExpiry, LocalDateTime paidAt, Integer months, LocalDateTime now) {
        if (storedExpiry == null) return false;
        if (storedExpiry.isAfter(now)) return true;
        // Only reconstruct rows that have the exact signature of the old minutes calculation.
        return paidAt != null && months != null && months > 0
                && storedExpiry.equals(paidAt.plusMinutes(months))
                && expiresAfterPayment(paidAt, months).isAfter(now);
    }
}
