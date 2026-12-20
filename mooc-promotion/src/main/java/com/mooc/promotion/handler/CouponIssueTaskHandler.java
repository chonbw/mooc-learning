package com.mooc.promotion.handler;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.mooc.promotion.domain.po.Coupon;
import com.mooc.promotion.enums.CouponStatus;
import com.mooc.promotion.service.ICouponService;
import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
@RequiredArgsConstructor
public class CouponIssueTaskHandler {
    private final ICouponService couponService;

    @XxlJob("couponIssueJobHandler")
    public void handleCouponIssueJob() {
        String param = XxlJobHelper.getJobParam();
        int size = param == null || param.isBlank() ? 20 : Integer.parseInt(param.trim());
        if (size < 1 || size > 1000) {
            throw new IllegalArgumentException("每批发券数量须在 1 到 1000 之间");
        }
        LocalDateTime now = LocalDateTime.now();
        int shards = Math.max(1, XxlJobHelper.getShardTotal());
        Page<Coupon> page = couponService.lambdaQuery()
                .eq(Coupon::getStatus, CouponStatus.UN_ISSUE)
                .le(Coupon::getIssueBeginTime, now)
                .gt(Coupon::getIssueEndTime, now)
                .apply(shards > 1, "MOD(id, {0}) = {1}", shards, XxlJobHelper.getShardIndex())
                .orderByAsc(Coupon::getId)
                .page(new Page<>(1, size, false));
        couponService.beginIssueBatch(page.getRecords());
    }
}
