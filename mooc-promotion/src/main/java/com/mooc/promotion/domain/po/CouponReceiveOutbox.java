package com.mooc.promotion.domain.po;

import lombok.Data;

/**
 * 优惠券待发消息
 */
@Data
public class CouponReceiveOutbox {
    private String requestId;
    private Long userId;
    private Long couponId;
    private Integer serialNum;
    private Integer attemptCount;
    private Boolean sent;
    private Boolean consumed;
}
