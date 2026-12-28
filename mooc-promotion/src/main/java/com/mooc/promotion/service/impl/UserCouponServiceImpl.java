package com.mooc.promotion.service.impl;


import com.baomidou.mybatisplus.core.metadata.OrderItem;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.mooc.common.autoconfigure.redisson.annotations.Lock;
import com.mooc.common.domain.dto.PageDTO;
import com.mooc.common.exceptions.BadRequestException;
import com.mooc.common.exceptions.BizIllegalException;
import com.mooc.common.exceptions.DbException;
import com.mooc.common.utils.BeanUtils;
import com.mooc.common.utils.CollUtils;
import com.mooc.common.utils.UserContext;
import com.mooc.promotion.domain.dto.UserCouponDTO;
import com.mooc.promotion.domain.po.Coupon;
import com.mooc.promotion.domain.po.ExchangeCode;
import com.mooc.promotion.domain.po.UserCoupon;
import com.mooc.promotion.domain.vo.CouponVO;
import com.mooc.promotion.enums.ExchangeCodeStatus;
import com.mooc.promotion.enums.UserCouponStatus;
import com.mooc.promotion.mapper.CouponMapper;
import com.mooc.promotion.mapper.UserCouponMapper;
import com.mooc.promotion.query.UserCouponQuery;
import com.mooc.promotion.service.IExchangeCodeService;
import com.mooc.promotion.service.IUserCouponService;
import com.mooc.promotion.strategy.discount.DiscountStrategy;
import com.mooc.promotion.utils.CodeUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static com.mooc.promotion.constants.PromotionConstants.COUPON_CACHE_KEY_PREFIX;
import static com.mooc.promotion.constants.PromotionConstants.USER_COUPON_CACHE_KEY_PREFIX;

/**
 * <p>
 * 用户领取优惠券的记录，是真正使用的优惠券信息 服务实现类
 * </p>
 *
 * @author author
 * @since 2026-08-03
 */
@Service
@RequiredArgsConstructor
public class UserCouponServiceImpl extends ServiceImpl<UserCouponMapper, UserCoupon> implements IUserCouponService {

    private final CouponMapper couponMapper;
    private final IExchangeCodeService codeService;
    private final StringRedisTemplate redisTemplate;
    private final CouponOutboxService couponOutboxService;

    @Override
    @Lock(name = "lock:coupon:#{couponId}")
    public void receiveCoupon(Long couponId) {
        // 1.查询优惠券缓存
        // Reconcile the active campaign under the existing coupon lock.
        Coupon campaign = couponMapper.selectById(couponId);
        LocalDateTime now = LocalDateTime.now();
        if (campaign == null || campaign.getStatus() != com.mooc.promotion.enums.CouponStatus.ISSUING
                || campaign.getObtainWay() != com.mooc.promotion.enums.ObtainType.PUBLIC
                || campaign.getIssueBeginTime() == null || now.isBefore(campaign.getIssueBeginTime())) {
            throw new BadRequestException("活动未开始或不支持公开领取");
        }
        if (campaign.getIssueEndTime() == null || !now.isBefore(campaign.getIssueEndTime())
                || (campaign.getTermEndTime() != null && !now.isBefore(campaign.getTermEndTime()))) {
            throw new BadRequestException("活动已经结束");
        }
        Coupon coupon = queryCouponByCache(couponId);
        int remaining = Math.max(0, campaign.getTotalNum() - campaign.getIssueNum());
        // Never replenish a reservation that is still waiting for the MQ consumer.
        if (coupon != null) remaining = Math.min(remaining, coupon.getTotalNum());
        String cacheKey = COUPON_CACHE_KEY_PREFIX + couponId;
        if (coupon == null || !campaign.getIssueEndTime().equals(coupon.getIssueEndTime())
                || !campaign.getIssueBeginTime().equals(coupon.getIssueBeginTime())
                || !campaign.getUserLimit().equals(coupon.getUserLimit()) || remaining != coupon.getTotalNum()) {
            Map<String, String> fields = new java.util.HashMap<>();
            fields.put("issueBeginTime", String.valueOf(campaign.getIssueBeginTime().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()));
            fields.put("issueEndTime", String.valueOf(campaign.getIssueEndTime().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()));
            fields.put("userLimit", campaign.getUserLimit().toString());
            fields.put("totalNum", String.valueOf(remaining));
            redisTemplate.opsForHash().putAll(cacheKey, fields);
            redisTemplate.expire(cacheKey, java.time.Duration.between(now, campaign.getIssueEndTime()));
        }
        coupon = campaign;
        coupon.setTotalNum(remaining);
        if (coupon.getTotalNum() <= 0) {
            throw new BadRequestException("库存不足");
        }
        Long userId = UserContext.getUser();
        String key = USER_COUPON_CACHE_KEY_PREFIX + couponId;
        long issued = lambdaQuery().eq(UserCoupon::getUserId, userId)
                .eq(UserCoupon::getCouponId, couponId).count();
        if (issued >= coupon.getUserLimit()) throw new BadRequestException("领取次数过多");
        // 4.领取数量 + 1（原子），判断是否超过每人限领数量
        Long count = redisTemplate.opsForHash().increment(key, userId.toString(), 1);
        if (count > coupon.getUserLimit()) {
            // 超出限领数量，回滚领取数量
            redisTemplate.opsForHash().increment(key, userId.toString(), -1);
            throw new BadRequestException("领取次数过多");
        }
        boolean stockDeducted = false;
        try {
            // 5.扣减缓存库存（原子）
            redisTemplate.opsForHash().increment(COUPON_CACHE_KEY_PREFIX + couponId, "totalNum", -1);
            stockDeducted = true;
            // 6.保存待发消息，异步投递并落库
            UserCouponDTO uc = UserCouponDTO.builder()
                    .userId(userId)
                    .couponId(couponId)
                    .build();
            couponOutboxService.enqueue(uc);
        } catch (CouponOutboxService.EnqueueUncertainException e) {
            // 待发记录可能已提交，不直接回滚库存
            throw e;
        } catch (Exception e) {
            // 待发记录保存失败，回滚领取数量和库存
            redisTemplate.opsForHash().increment(key, userId.toString(), -1);
            if (stockDeducted) {
                redisTemplate.opsForHash().increment(COUPON_CACHE_KEY_PREFIX + couponId, "totalNum", 1);
            }
            throw e;
        }
    }

    @Override
    @Transactional
    public void checkAndCreateUserCoupon(UserCouponDTO uc) {
        // 0.重复消息直接结束，消费标记与业务数据在同一事务内提交
        if (!couponOutboxService.claimConsumption(uc)) {
            return;
        }
        // 1.查询优惠券
        Coupon coupon = couponMapper.selectById(uc.getCouponId());
        if (coupon == null) {
            throw new BizIllegalException("优惠券不存在！");
        }
        // 2.更新优惠券的已经发放的数量 + 1（数据库原子判断，防止超发）
        int r = couponMapper.incrIssueNum(coupon.getId());
        if (r == 0) {
            throw new BizIllegalException("优惠券库存不足！");
        }
        // 3.新增一个用户券
        saveUserCoupon(coupon, uc.getUserId());
        // 4.更新兑换码状态
        if (uc.getSerialNum() != null) {
            boolean updated = codeService.lambdaUpdate()
                    .set(ExchangeCode::getUserId, uc.getUserId())
                    .set(ExchangeCode::getStatus, ExchangeCodeStatus.USED)
                    .eq(ExchangeCode::getId, uc.getSerialNum())
                    .update();
            if (!updated) {
                throw new DbException("更新兑换码状态失败");
            }
        }
    }

    @Override
    public PageDTO<CouponVO> queryMyCouponPage(UserCouponQuery query) {
        // 1.获取当前用户
        Long userId = UserContext.getUser();
        // 2.分页查询用户券
        Page<UserCoupon> page = lambdaQuery()
                .eq(UserCoupon::getUserId, userId)
                .eq(UserCoupon::getStatus, query.getStatus())
                .page(query.toMpPage(OrderItem.asc("term_end_time")));
        List<UserCoupon> records = page.getRecords();
        if (CollUtils.isEmpty(records)) {
            return PageDTO.empty(page);
        }

        // 3.获取优惠券详细信息
        // 3.1.获取用户券关联的优惠券id
        Set<Long> couponIds = records.stream().map(UserCoupon::getCouponId).collect(Collectors.toSet());
        // 3.2.查询
        List<Coupon> coupons = couponMapper.selectBatchIds(couponIds);

        // 4.封装VO
        return PageDTO.of(page, BeanUtils.copyList(coupons, CouponVO.class));
    }


    @Override
    public void exchangeCoupon(String code) {
        // 1.校验并解析兑换码
        long serialNum = CodeUtil.parseCode(code);
        Long userId = UserContext.getUser();
        // 2.标记兑换码已被兑换（SETBIT原子操作，返回旧值，旧值为true说明已兑换）
        boolean alreadyUsed = codeService.updateExchangeMark(serialNum, true);
        if (alreadyUsed) {
            throw new BizIllegalException("兑换码已经被兑换过了");
        }
        Long couponId = null;
        boolean countIncremented = false;
        try {
            // 3.查询兑换码对应的优惠券id
            couponId = codeService.exchangeTargetId(serialNum);
            if (couponId == null) {
                throw new BizIllegalException("兑换码不存在！");
            }
            // 4.查询优惠券缓存
            Coupon coupon = queryCouponByCache(couponId);
            if (coupon == null) {
                throw new BizIllegalException("活动未开始");
            }
            // 5.校验发放时间
            if (LocalDateTime.now().isAfter(coupon.getIssueEndTime())) {
                throw new BizIllegalException("活动已经结束");
            }
            // 6.领取数量 + 1（原子），判断是否超过每人限领数量
            String key = USER_COUPON_CACHE_KEY_PREFIX + couponId;
            Long count = redisTemplate.opsForHash().increment(key, userId.toString(), 1);
            countIncremented = true;
            if (count > coupon.getUserLimit()) {
                // 超出限领数量，回滚领取数量
                redisTemplate.opsForHash().increment(key, userId.toString(), -1);
                countIncremented = false;
                throw new BizIllegalException("领取次数过多");
            }
            // 7.保存待发消息，异步投递并落库
            UserCouponDTO uc = UserCouponDTO.builder()
                    .userId(userId)
                    .couponId(couponId)
                    .serialNum((int) serialNum)
                    .build();
            couponOutboxService.enqueue(uc);
        } catch (CouponOutboxService.EnqueueUncertainException e) {
            // 待发记录可能已提交，不直接回滚兑换标记
            throw e;
        } catch (Exception e) {
            // 8.失败回滚兑换标记；若已增加领取数量，一并回滚
            codeService.updateExchangeMark(serialNum, false);
            if (countIncremented && couponId != null) {
                redisTemplate.opsForHash().increment(USER_COUPON_CACHE_KEY_PREFIX + couponId, userId.toString(), -1);
            }
            throw e;
        }
    }

    @Override
    @Transactional
    public void writeOffCoupon(List<Long> userCouponIds) {
        // 1.查询优惠券
        changeUsage(userCouponIds, true);
    }

    @Override
    @Transactional
    public void refundCoupon(List<Long> userCouponIds) {
        changeUsage(userCouponIds, false);
    }

    private void changeUsage(List<Long> ids, boolean use) {
        Long user = UserContext.getUser();
        if (user == null || ids == null || ids.isEmpty() || ids.contains(null)
                || ids.stream().distinct().count() != ids.size()) {
            throw new BadRequestException("无效的优惠券");
        }
        LocalDateTime now = LocalDateTime.now();
        List<UserCoupon> coupons = lambdaQuery().eq(UserCoupon::getUserId, user)
                .in(UserCoupon::getId, ids).orderByAsc(UserCoupon::getId).list();
        if (coupons.size() != ids.size()) throw new BizIllegalException("优惠券不存在");
        for (UserCoupon uc : coupons) {
            if (use && (now.isBefore(uc.getTermBeginTime()) || !now.isBefore(uc.getTermEndTime()))) {
                throw new BizIllegalException("优惠券不在有效期内");
            }
            UserCouponStatus target = use ? UserCouponStatus.USED :
                    (now.isBefore(uc.getTermEndTime()) ? UserCouponStatus.UNUSED : UserCouponStatus.EXPIRED);
            boolean changed = lambdaUpdate().eq(UserCoupon::getId, uc.getId())
                    .eq(UserCoupon::getUserId, user)
                    .eq(UserCoupon::getStatus, use ? UserCouponStatus.UNUSED : UserCouponStatus.USED)
                    .set(UserCoupon::getStatus, target).set(UserCoupon::getUsedTime, use ? now : null).update();
            if (!changed || couponMapper.incrUsedNum(List.of(uc.getCouponId()), use ? 1 : -1) != 1) {
                throw new BizIllegalException("优惠券状态已变化，请刷新后重试");
            }
        }
    }

    @Override
    public List<String> queryDiscountRules(List<Long> userCouponIds) {
        // 1.查询优惠券信息
        List<Coupon> coupons = baseMapper.queryCouponByUserCouponIds(userCouponIds, UserCouponStatus.USED, UserContext.getUser());
        if (CollUtils.isEmpty(coupons)) {
            return CollUtils.emptyList();
        }
        // 2.转换规则
        return coupons.stream()
                .map(c -> DiscountStrategy.getDiscount(c.getDiscountType()).getRule(c))
                .collect(Collectors.toList());
    }

    private Coupon queryCouponByCache(Long couponId) {
        // 1.准备KEY
        String key = COUPON_CACHE_KEY_PREFIX + couponId;
        // 2.查询
        Map<Object, Object> objMap = redisTemplate.opsForHash().entries(key);
        if (objMap == null || objMap.isEmpty()) {
            return null;
        }
        // 3.数据反序列化
        Coupon coupon = new Coupon();
        coupon.setId(couponId);
        coupon.setIssueBeginTime(toLocalDateTime(objMap.get("issueBeginTime")));
        coupon.setIssueEndTime(toLocalDateTime(objMap.get("issueEndTime")));
        coupon.setTotalNum(Integer.parseInt(objMap.get("totalNum").toString()));
        coupon.setUserLimit(Integer.parseInt(objMap.get("userLimit").toString()));
        return coupon;
    }

    private LocalDateTime toLocalDateTime(Object value) {
        if (value == null) {
            return null;
        }
        long epochMilli = Long.parseLong(value.toString());
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMilli), ZoneId.systemDefault());
    }

    private void saveUserCoupon(Coupon coupon, Long userId) {
        UserCoupon uc = new UserCoupon();
        uc.setUserId(userId);
        uc.setCouponId(coupon.getId());
        LocalDateTime termBeginTime = coupon.getTermBeginTime();
        LocalDateTime termEndTime = coupon.getTermEndTime();
        if (termBeginTime == null) {
            termBeginTime = LocalDateTime.now();
            termEndTime = termBeginTime.plusDays(coupon.getTermDays());
        }
        uc.setTermBeginTime(termBeginTime);
        uc.setTermEndTime(termEndTime);
        if (!save(uc)) {
            throw new DbException("新增用户优惠券失败");
        }
    }

}
