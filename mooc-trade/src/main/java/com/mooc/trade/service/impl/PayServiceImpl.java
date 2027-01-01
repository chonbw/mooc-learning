package com.mooc.trade.service.impl;

import com.mooc.common.autoconfigure.mq.RabbitMqHelper;
import com.mooc.common.exceptions.BadRequestException;
import com.mooc.common.exceptions.BizIllegalException;
import com.mooc.common.utils.AssertUtils;
import com.mooc.common.utils.BeanUtils;
import com.mooc.common.utils.CollUtils;
import com.mooc.common.utils.UserContext;
import java.util.Objects;
import com.mooc.pay.sdk.client.PayClient;
import com.mooc.pay.sdk.constants.PayType;
import com.mooc.pay.sdk.dto.PayApplyDTO;
import com.mooc.pay.sdk.dto.PayChannelDTO;
import com.mooc.pay.sdk.dto.PayResultDTO;
import com.mooc.trade.config.TradeProperties;
import com.mooc.trade.constants.OrderStatus;
import com.mooc.trade.constants.TradeErrorInfo;
import com.mooc.trade.domain.dto.OrderDelayQueryDTO;
import com.mooc.trade.domain.dto.PayApplyFormDTO;
import com.mooc.trade.domain.po.Order;
import com.mooc.trade.domain.po.OrderDetail;
import com.mooc.trade.domain.vo.PayChannelVO;
import com.mooc.trade.service.IOrderDetailService;
import com.mooc.trade.service.IOrderService;
import com.mooc.trade.service.IPayService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import static com.mooc.common.constants.MqConstants.Exchange.TRADE_DELAY_EXCHANGE;
import static com.mooc.common.constants.MqConstants.Key.ORDER_DELAY_KEY;
import static com.mooc.trade.constants.TradeErrorInfo.ORDER_NOT_EXISTS;

@Slf4j
@Service
@RequiredArgsConstructor
public class PayServiceImpl implements IPayService {

    private final PayClient payClient;
    private final IOrderService orderService;
    private final IOrderDetailService detailService;
    private final TradeProperties tradeProperties;
    private final RabbitMqHelper mqHelper;

    @Override
    public List<PayChannelVO> queryPayChannels() {
        List<PayChannelDTO> list = payClient.listAllPayChannels();
        if (list == null) {
            return CollUtils.emptyList();
        }
        return list.stream()
                .filter(p -> p.getStatus() == 1)
                .map(p -> BeanUtils.copyBean(p, PayChannelVO.class))
                .collect(Collectors.toList());
    }

    @Override
    public String applyPayOrder(PayApplyFormDTO payApply) {
        Long orderId = payApply.getOrderId();
        // 1.查询订单信息
        Order order = orderService.getById(orderId);
        if (order == null || UserContext.getUser() == null || !Objects.equals(order.getUserId(), UserContext.getUser())) {
            throw new BadRequestException(ORDER_NOT_EXISTS);
        }
        // 2.判断订单状态
        if (!OrderStatus.NO_PAY.equalsValue(order.getStatus())) {
            // 订单已经支付或关闭
            throw new BizIllegalException(TradeErrorInfo.ORDER_ALREADY_FINISH);
        }
        // 3.判断订单是否已经超时
        if (order.getCreateTime().plusMinutes(tradeProperties.getPayOrderTTLMinutes()).isBefore(LocalDateTime.now())) {
            // 订单已经超时，无法支付
            throw new BizIllegalException(TradeErrorInfo.ORDER_OVER_TIME);
        }
        // 4.查询订单详情
        List<OrderDetail> details = detailService.queryByOrderId(orderId);
        AssertUtils.isNotEmpty(details, ORDER_NOT_EXISTS);

        // 5.封装下单参数
        PayApplyDTO payApplyDTO = PayApplyDTO.builder()
                .bizOrderNo(orderId)
                .amount(order.getRealAmount())
                .orderInfo(details.get(0).getName())
                .bizUserId(order.getUserId())
                .payType(PayType.NATIVE.getValue())
                .payChannelCode(payApply.getPayChannelCode())
                .build();
        String url = payClient.applyPayOrder(payApplyDTO);
        // 6.通过延迟队列，异步查询支付结果
        sendDelayQueryMessage(OrderDelayQueryDTO.init(orderId));
        return url;
    }

    private void sendDelayQueryMessage(OrderDelayQueryDTO message) {
        mqHelper.sendDelayMessage(
                TRADE_DELAY_EXCHANGE,
                ORDER_DELAY_KEY,
                message, Duration.ofMillis(message.removeFirst()));
    }

    @Override
    public void queryPayResult(OrderDelayQueryDTO message) {
        // 1.获取订单信息
        Long orderId = message.getOrderId();
        Order order = orderService.getById(orderId);
        if (order == null) {
            log.error("要查询状态的订单：{}不存在", orderId);
            return;
        }
        // 2.判断订单状态
        if (!OrderStatus.NO_PAY.equalsValue(order.getStatus())) {
            // 订单已经支付或关闭，任务结束
            return;
        }
        // 3.查询支付状态
        PayResultDTO payResult = payClient.queryPayResult(orderId);
        if (payResult == null || payResult.getStatus() != PayResultDTO.SUCCESS
                || !Objects.equals(orderId, payResult.getBizOrderId())) {
            // 支付中、失败和查询结果未知均不得进入支付成功流程。
            if (message.getDelayMillis() != null && !message.getDelayMillis().isEmpty()) {
                sendDelayQueryMessage(message);
            }
            return;
        }
        // 3.2.支付成功
        orderService.handlePaySuccess(payResult);
    }
}
