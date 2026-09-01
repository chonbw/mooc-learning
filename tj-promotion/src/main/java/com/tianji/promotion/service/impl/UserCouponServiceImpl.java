package com.tianji.promotion.service.impl;


import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tianji.common.autoconfigure.mq.RabbitMqHelper;
import com.tianji.common.autoconfigure.redisson.annotations.Lock;
import com.tianji.common.constants.MqConstants;
import com.tianji.common.exceptions.BadRequestException;
import com.tianji.common.exceptions.BizIllegalException;
import com.tianji.common.utils.UserContext;
import com.tianji.promotion.domain.dto.UserCouponDTO;
import com.tianji.promotion.domain.po.Coupon;
import com.tianji.promotion.domain.po.ExchangeCode;
import com.tianji.promotion.domain.po.UserCoupon;
import com.tianji.promotion.enums.ExchangeCodeStatus;
import com.tianji.promotion.mapper.CouponMapper;
import com.tianji.promotion.mapper.UserCouponMapper;
import com.tianji.promotion.service.IExchangeCodeService;
import com.tianji.promotion.service.IUserCouponService;
import com.tianji.promotion.utils.CodeUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;

import static com.tianji.promotion.constants.PromotionConstants.COUPON_CACHE_KEY_PREFIX;
import static com.tianji.promotion.constants.PromotionConstants.USER_COUPON_CACHE_KEY_PREFIX;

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
    private final RabbitMqHelper mqHelper;

    @Override
    @Lock(name = "lock:coupon:#{couponId}")
    public void receiveCoupon(Long couponId) {
        // 1.查询优惠券缓存
        Coupon coupon = queryCouponByCache(couponId);
        if (coupon == null) {
            throw new BadRequestException("活动未开始");
        }
        // 2.校验发放时间
        if (LocalDateTime.now().isAfter(coupon.getIssueEndTime())) {
            throw new BadRequestException("活动已经结束");
        }
        // 3.校验库存
        if (coupon.getTotalNum() <= 0) {
            throw new BadRequestException("库存不足");
        }
        Long userId = UserContext.getUser();
        String key = USER_COUPON_CACHE_KEY_PREFIX + couponId;
        // 4.领取数量 + 1（原子），判断是否超过每人限领数量
        Long count = redisTemplate.opsForHash().increment(key, userId.toString(), 1);
        if (count > coupon.getUserLimit()) {
            // 超出限领数量，回滚领取数量
            redisTemplate.opsForHash().increment(key, userId.toString(), -1);
            throw new BadRequestException("领取次数过多");
        }
        try {
            // 5.扣减缓存库存（原子）
            redisTemplate.opsForHash().increment(COUPON_CACHE_KEY_PREFIX + couponId, "totalNum", -1);
            // 6.发送MQ消息，异步落库
            UserCouponDTO uc = UserCouponDTO.builder()
                    .userId(userId)
                    .couponId(couponId)
                    .build();
            mqHelper.send(MqConstants.Exchange.PROMOTION_EXCHANGE, MqConstants.Key.COUPON_RECEIVE, uc);
        } catch (Exception e) {
            // 发送失败，回滚领取数量和库存，保证用户可以重试
            redisTemplate.opsForHash().increment(key, userId.toString(), -1);
            redisTemplate.opsForHash().increment(COUPON_CACHE_KEY_PREFIX + couponId, "totalNum", 1);
            throw e;
        }
    }

    @Override
    @Transactional
    public void checkAndCreateUserCoupon(UserCouponDTO uc) {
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
            codeService.lambdaUpdate()
                    .set(ExchangeCode::getUserId, uc.getUserId())
                    .set(ExchangeCode::getStatus, ExchangeCodeStatus.USED)
                    .eq(ExchangeCode::getId, uc.getSerialNum())
                    .update();
        }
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
            // 7.发送MQ消息，异步落库
            UserCouponDTO uc = UserCouponDTO.builder()
                    .userId(userId)
                    .couponId(couponId)
                    .serialNum((int) serialNum)
                    .build();
            mqHelper.send(MqConstants.Exchange.PROMOTION_EXCHANGE, MqConstants.Key.COUPON_RECEIVE, uc);
        } catch (Exception e) {
            // 8.失败回滚兑换标记；若已增加领取数量，一并回滚
            codeService.updateExchangeMark(serialNum, false);
            if (countIncremented && couponId != null) {
                redisTemplate.opsForHash().increment(USER_COUPON_CACHE_KEY_PREFIX + couponId, userId.toString(), -1);
            }
            throw e;
        }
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
        save(uc);
    }

}
