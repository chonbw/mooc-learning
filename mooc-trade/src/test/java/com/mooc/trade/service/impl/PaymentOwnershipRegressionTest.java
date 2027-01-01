package com.mooc.trade.service.impl;

import com.mooc.api.client.user.UserClient;
import com.mooc.api.dto.user.UserDTO;
import com.mooc.common.autoconfigure.mq.RabbitMqHelper;
import com.mooc.common.enums.UserType;
import com.mooc.common.exceptions.BadRequestException;
import com.mooc.common.utils.UserContext;
import com.mooc.pay.sdk.client.PayClient;
import com.mooc.pay.sdk.dto.PayResultDTO;
import com.mooc.trade.config.TradeProperties;
import com.mooc.trade.constants.OrderStatus;
import com.mooc.trade.domain.dto.OrderDelayQueryDTO;
import com.mooc.trade.domain.dto.PayApplyFormDTO;
import com.mooc.trade.domain.dto.RefundCancelDTO;
import com.mooc.trade.domain.po.Order;
import com.mooc.trade.domain.po.RefundApply;
import com.mooc.trade.service.*;
import org.junit.jupiter.api.*;
import java.time.LocalDateTime;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PaymentOwnershipRegressionTest {
    IOrderService orders = mock(IOrderService.class);
    PayClient client = mock(PayClient.class);
    RabbitMqHelper mq = mock(RabbitMqHelper.class);
    IOrderDetailService details = mock(IOrderDetailService.class);
    PayServiceImpl pay = new PayServiceImpl(client, orders, details, new TradeProperties(), mq);
    OrderServiceImpl orderService = spy(new OrderServiceImpl(null, null, details, null, new TradeProperties(), mq));
    Order order = new Order();

    @BeforeEach void init() {
        UserContext.setUser(10L);
        order.setId(1L); order.setUserId(20L); order.setStatus(OrderStatus.NO_PAY.getValue());
        order.setCreateTime(LocalDateTime.now());
        when(orders.getById(1L)).thenReturn(order);
        doReturn(order).when(orderService).getById(1L);
    }
    @AfterEach void cleanup(){ UserContext.removeUser(); }
    @Test void pendingPaymentNeverGrantsCourse(){
        when(client.queryPayResult(1L)).thenReturn(PayResultDTO.builder().bizOrderId(1L).status(PayResultDTO.PAYING).build());
        pay.queryPayResult(OrderDelayQueryDTO.init(1L));
        verify(mq).sendDelayMessage(anyString(),anyString(),any(),any());
        verify(orders,never()).handlePaySuccess(any());
    }
    @Test void failedAndUnknownPaymentNeverGrantCourse(){
        when(client.queryPayResult(1L)).thenReturn(PayResultDTO.builder().bizOrderId(1L).status(PayResultDTO.FAILED).build(),null);
        pay.queryPayResult(OrderDelayQueryDTO.init(1L));
        pay.queryPayResult(OrderDelayQueryDTO.init(1L));
        verify(orders,never()).handlePaySuccess(any());
    }
    @Test void successForDifferentOrderDoesNotGrantCourse(){
        when(client.queryPayResult(1L)).thenReturn(PayResultDTO.builder().bizOrderId(2L).status(PayResultDTO.SUCCESS).build());
        pay.queryPayResult(OrderDelayQueryDTO.init(1L));
        verify(orders,never()).handlePaySuccess(any());
    }
    @Test void successfulPaymentCallsHandler(){
        PayResultDTO success = PayResultDTO.builder().bizOrderId(1L).status(PayResultDTO.SUCCESS).successTime(LocalDateTime.now()).build();
        when(client.queryPayResult(1L)).thenReturn(success);
        pay.queryPayResult(OrderDelayQueryDTO.init(1L));
        verify(orders).handlePaySuccess(success);
    }
    @Test void callbackRejectsNonSuccess(){
        orderService.handlePaySuccess(PayResultDTO.builder().bizOrderId(1L).status(PayResultDTO.PAYING).build());
        verifyNoInteractions(details,mq);
    }
    @Test void anotherUsersOrderCannotBeReadOrPaid(){
        assertThrows(BadRequestException.class,()->orderService.queryOrderById(1L));
        assertThrows(com.mooc.common.exceptions.BizIllegalException.class,()->orderService.queryOrderStatus(1L));
        PayApplyFormDTO form = new PayApplyFormDTO(); form.setOrderId(1L);
        assertThrows(BadRequestException.class,()->pay.applyPayOrder(form));
        verifyNoInteractions(client);
    }
    @Test void refundDetailsRejectAnotherStudent(){
        UserClient users=mock(UserClient.class);
        UserDTO student=new UserDTO();student.setType(UserType.STUDENT.getValue());
        when(users.queryUserById(10L)).thenReturn(student);
        RefundApplyServiceImpl refunds=mock(RefundApplyServiceImpl.class, CALLS_REAL_METHODS);
        org.springframework.test.util.ReflectionTestUtils.setField(refunds, "userClient", users);
        RefundApply row=new RefundApply();row.setId(3L);row.setUserId(20L);
        doReturn(row).when(refunds).getById(3L);
        doReturn(java.util.List.of(row)).when(refunds).queryByDetailId(2L);
        assertThrows(BadRequestException.class,()->refunds.queryRefundDetailById(3L));
        assertThrows(BadRequestException.class,()->refunds.queryRefundDetailByDetailId(2L));
        assertThrows(BadRequestException.class,()->refunds.cancelRefundApply(new RefundCancelDTO()));
    }
}
