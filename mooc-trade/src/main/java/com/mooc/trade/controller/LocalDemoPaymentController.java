package com.mooc.trade.controller;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.mooc.common.exceptions.BadRequestException;
import com.mooc.common.utils.UserContext;
import com.mooc.pay.sdk.dto.PayResultDTO;
import com.mooc.trade.constants.OrderStatus;
import com.mooc.trade.domain.po.Order;
import com.mooc.trade.config.TradeProperties;
import com.mooc.trade.service.IOrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

@RequiredArgsConstructor
@RestController
@Profile("local")
@ConditionalOnProperty(name = "mooc.demo.payment.enabled", havingValue = "true")
public class LocalDemoPaymentController {
    private final IOrderService orders;
    private final TradeProperties tradeProperties;

    @PostMapping("/orders/{id}/demo-payment")
    public void simulate(@PathVariable("id") Long id) {
        Long userId = UserContext.getUser();
        Order order = orders.getById(id);
        if (userId == null || order == null || !userId.equals(order.getUserId())) {
            throw new BadRequestException("订单不存在或无权操作");
        }
        if (OrderStatus.PAYED.equalsValue(order.getStatus()) && "local-demo".equals(order.getPayChannel())) return;
        if (!OrderStatus.NO_PAY.equalsValue(order.getStatus())) throw new BadRequestException("订单不在待支付状态");
        if (!LocalDateTime.now().isBefore(order.getCreateTime().plusMinutes(tradeProperties.getPayOrderTTLMinutes()))) {
            throw new BadRequestException("订单已超时，请重新下单");
        }
        orders.handlePaySuccess(PayResultDTO.builder().bizOrderId(id).payOrderNo(IdWorker.getId())
                .status(PayResultDTO.SUCCESS).payChannel("local-demo").successTime(LocalDateTime.now()).build());
        if (!"local-demo".equals(orders.getById(id).getPayChannel())) {
            throw new BadRequestException("订单状态已变化");
        }
    }
}
