package com.mooc.promotion.service;

import com.mooc.common.domain.dto.PageDTO;
import com.mooc.promotion.domain.dto.CouponFormDTO;
import com.mooc.promotion.domain.dto.CouponIssueFormDTO;
import com.mooc.promotion.domain.po.Coupon;
import com.baomidou.mybatisplus.extension.service.IService;
import com.mooc.promotion.domain.vo.CouponDetailVO;
import com.mooc.promotion.domain.vo.CouponPageVO;
import com.mooc.promotion.domain.vo.CouponVO;
import com.mooc.promotion.query.CouponQuery;

import javax.validation.Valid;
import java.util.List;

/**
 * <p>
 * 优惠券的规则信息 服务类
 * </p>
 *
 * @author author
 * @since 2026-08-01
 */
public interface ICouponService extends IService<Coupon> {

    void saveCoupon(@Valid CouponFormDTO dto);

    void updateCoupon(Long id, @Valid CouponFormDTO dto);

    PageDTO<CouponPageVO> queryCouponByPage(CouponQuery query);

    CouponDetailVO queryCouponById(Long id);

    void beginIssue(@Valid CouponIssueFormDTO dto);

    void pauseIssue(Long id);

    List<CouponVO> queryIssuingCoupons();

    void deleteById(Long id);

    void beginIssueBatch(List<Coupon> coupons);
}
