-- 优惠券待发消息及消费去重记录，重复执行不会删除原有数据
CREATE TABLE IF NOT EXISTS coupon_receive_outbox (
    request_id VARCHAR(36) NOT NULL COMMENT '本次领券的唯一标识',
    user_id BIGINT NOT NULL COMMENT '用户id',
    coupon_id BIGINT NOT NULL COMMENT '优惠券id',
    serial_num INT NULL COMMENT '兑换码序列号',
    attempt_count INT NOT NULL DEFAULT 0 COMMENT '发送尝试次数',
    sent TINYINT(1) NOT NULL DEFAULT 0 COMMENT '已确认投递',
    consumed TINYINT(1) NOT NULL DEFAULT 0 COMMENT '已成功消费',
    next_retry_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '下次发送时间',
    last_error VARCHAR(500) NULL COMMENT '最近一次发送异常',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (request_id),
    KEY idx_coupon_outbox_pending (sent, next_retry_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
