package com.mooc.api.client.promotion;

import com.mooc.api.dto.promotion.CouponDiscountDTO;
import com.mooc.api.dto.promotion.OrderCourseDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@FeignClient(contextId = "orderCoupons", value = "promotion-service", path = "/user-coupons")
public interface PromotionClient {
    @PostMapping("/available")
    List<CouponDiscountDTO> available(@RequestBody List<OrderCourseDTO> courses);

    @PutMapping("/use")
    void use(@RequestParam("couponIds") List<Long> ids);

    @PutMapping("/refund")
    void refund(@RequestParam("couponIds") List<Long> ids);
}
