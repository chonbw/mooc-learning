package com.mooc.promotion.service.impl;

import com.mooc.common.autoconfigure.mq.RabbitMqHelper;
import com.mooc.common.constants.MqConstants;
import com.mooc.common.exceptions.DbException;
import com.mooc.promotion.domain.dto.UserCouponDTO;
import com.mooc.promotion.domain.po.CouponReceiveOutbox;
import com.mooc.promotion.mapper.CouponReceiveOutboxMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.UUID;

/**
 * 优惠券消息可靠投递
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CouponOutboxService {

    private final CouponReceiveOutboxMapper outboxMapper;
    private final RabbitMqHelper mqHelper;

    public void enqueue(UserCouponDTO message) {
        // 1.为本次领券生成唯一标识，后续重试使用同一个标识
        if (message.getRequestId() == null) {
            message.setRequestId(UUID.randomUUID().toString());
        }
        // 2.先保存待发记录，再由定时任务投递消息
        try {
            if (outboxMapper.insert(message) != 1) {
                throw new DbException("保存优惠券待发消息失败");
            }
        } catch (DuplicateKeyException e) {
            // 重复保存同一个请求时，核对业务数据后复用原记录，不能重复补偿库存
            try {
                if (matches(outboxMapper.find(message.getRequestId()), message)) {
                    return;
                }
            } catch (RuntimeException queryError) {
                e.addSuppressed(queryError);
                throw new EnqueueUncertainException(e);
            }
            throw e;
        } catch (BadSqlGrammarException | DataIntegrityViolationException e) {
            // 数据库明确拒绝写入，交给调用者补偿预扣库存
            throw e;
        } catch (RuntimeException e) {
            // 数据库连接异常时，不能确定待发记录是否已提交
            try {
                CouponReceiveOutbox saved = outboxMapper.find(message.getRequestId());
                if (matches(saved, message)) {
                    return;
                }
            } catch (RuntimeException queryError) {
                e.addSuppressed(queryError);
            }
            log.error("待发记录写入结果未知，需核对领券记录，requestId：{}", message.getRequestId(), e);
            throw new EnqueueUncertainException(e);
        }
    }

    @Scheduled(fixedDelay = 2000L, initialDelay = 2000L)
    public void dispatchPending() {
        for (CouponReceiveOutbox record : outboxMapper.findPending()) {
            try {
                dispatch(record);
            } catch (RuntimeException e) {
                // 本次处理异常，记录仍保留，领取超时后可以重新处理
                log.error("处理优惠券待发消息失败，requestId：{}", record.getRequestId(), e);
            }
        }
    }

    private void dispatch(CouponReceiveOutbox record) {
        String requestId = record.getRequestId();
        int previousAttempt = record.getAttemptCount();
        // 1.领取待发任务，避免多个实例同时投递
        if (outboxMapper.claim(requestId, previousAttempt) != 1) {
            return;
        }
        int attempt = previousAttempt + 1;
        UserCouponDTO message = UserCouponDTO.builder()
                .requestId(requestId)
                .userId(record.getUserId())
                .couponId(record.getCouponId())
                .serialNum(record.getSerialNum())
                .build();
        // 2.发送并等待生产者确认，同时检查消息是否成功路由
        try {
            mqHelper.sendConfirmed(MqConstants.Exchange.PROMOTION_EXCHANGE,
                    MqConstants.Key.COUPON_RECEIVE, message, requestId);
        } catch (RuntimeException e) {
            // 3.发送失败或结果未知，保留待发记录，下次使用相同标识重试
            int delay = Math.min(300, 1 << Math.min(attempt, 9));
            String error = e.getMessage();
            if (error == null) {
                error = e.getClass().getSimpleName();
            }
            outboxMapper.retry(requestId, attempt, delay, error.substring(0, Math.min(error.length(), 500)));
            log.warn("优惠券消息投递失败，{}秒后重试，requestId：{}，次数：{}", delay, requestId, attempt, e);
            return;
        }
        // 4.只有收到 ACK 且没有 Return 才标记发送成功
        outboxMapper.markSent(requestId, attempt);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public boolean claimConsumption(UserCouponDTO message) {
        // 兼容升级之前已经进入队列的历史消息
        if (message.getRequestId() == null) {
            return true;
        }
        // 1.通过唯一消息记录进行消费去重，标记跟随业务事务提交或回滚
        if (outboxMapper.markConsumed(message) == 1) {
            return true;
        }
        // 2.相同消息已经成功处理，直接结束消费
        CouponReceiveOutbox saved = outboxMapper.find(message.getRequestId());
        if (matches(saved, message) && Boolean.TRUE.equals(saved.getConsumed())) {
            return false;
        }
        throw new DbException("优惠券消息记录不存在或数据不一致");
    }

    private boolean matches(CouponReceiveOutbox record, UserCouponDTO message) {
        return record != null
                && Objects.equals(record.getRequestId(), message.getRequestId())
                && Objects.equals(record.getUserId(), message.getUserId())
                && Objects.equals(record.getCouponId(), message.getCouponId())
                && Objects.equals(record.getSerialNum(), message.getSerialNum());
    }

    /**
     * 待发记录写入结果未知，不能直接恢复 Redis 库存
     */
    public static class EnqueueUncertainException extends RuntimeException {
        public EnqueueUncertainException(Throwable cause) {
            super("领券结果确认中，请稍后查看", cause);
        }
    }
}
