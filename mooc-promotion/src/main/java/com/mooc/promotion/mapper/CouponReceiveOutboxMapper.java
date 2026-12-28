package com.mooc.promotion.mapper;

import com.mooc.promotion.domain.dto.UserCouponDTO;
import com.mooc.promotion.domain.po.CouponReceiveOutbox;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 优惠券待发消息 Mapper 接口
 */
public interface CouponReceiveOutboxMapper {

    @Insert("INSERT INTO coupon_receive_outbox(request_id,user_id,coupon_id,serial_num) " +
            "VALUES(#{requestId},#{userId},#{couponId},#{serialNum})")
    int insert(UserCouponDTO message);

    @Select("SELECT request_id AS requestId,user_id AS userId,coupon_id AS couponId,serial_num AS serialNum,attempt_count AS attemptCount,sent,consumed " +
            "FROM coupon_receive_outbox WHERE request_id=#{requestId}")
    CouponReceiveOutbox find(@Param("requestId") String requestId);

    @Select("SELECT request_id AS requestId,user_id AS userId,coupon_id AS couponId,serial_num AS serialNum,attempt_count AS attemptCount,sent,consumed " +
            "FROM coupon_receive_outbox WHERE sent=0 AND next_retry_time<=NOW(3) " +
            "ORDER BY next_retry_time,request_id LIMIT 20")
    List<CouponReceiveOutbox> findPending();

    // 多个服务实例同时扫描时，只允许一个实例领取本次发送任务
    @Update("UPDATE coupon_receive_outbox SET attempt_count=attempt_count+1, " +
            "next_retry_time=DATE_ADD(NOW(3), INTERVAL 60 SECOND) " +
            "WHERE request_id=#{requestId} AND sent=0 AND attempt_count=#{attemptCount} " +
            "AND next_retry_time<=NOW(3)")
    int claim(@Param("requestId") String requestId, @Param("attemptCount") int attemptCount);

    @Update("UPDATE coupon_receive_outbox SET sent=1,last_error=NULL " +
            "WHERE request_id=#{requestId} AND sent=0 AND attempt_count=#{attemptCount}")
    int markSent(@Param("requestId") String requestId, @Param("attemptCount") int attemptCount);

    @Update("UPDATE coupon_receive_outbox SET next_retry_time=DATE_ADD(NOW(3), INTERVAL #{delaySeconds} SECOND), " +
            "last_error=#{error} WHERE request_id=#{requestId} AND sent=0 AND attempt_count=#{attemptCount}")
    int retry(@Param("requestId") String requestId, @Param("attemptCount") int attemptCount,
              @Param("delaySeconds") int delaySeconds, @Param("error") String error);

    // 消费标记与库存更新、用户券新增在同一个本地事务中提交
    @Update("UPDATE coupon_receive_outbox SET consumed=1,sent=1,last_error=NULL " +
            "WHERE request_id=#{requestId} AND user_id=#{userId} AND coupon_id=#{couponId} " +
            "AND serial_num <=> #{serialNum} AND consumed=0")
    int markConsumed(UserCouponDTO message);
}
