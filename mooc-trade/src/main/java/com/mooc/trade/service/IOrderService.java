package com.mooc.trade.service;

import com.mooc.common.domain.dto.PageDTO;
import com.mooc.pay.sdk.dto.PayResultDTO;
import com.mooc.trade.domain.dto.PlaceOrderDTO;
import com.mooc.trade.domain.po.Order;
import com.baomidou.mybatisplus.extension.service.IService;
import com.mooc.trade.domain.po.OrderDetail;
import com.mooc.trade.domain.query.OrderPageQuery;
import com.mooc.trade.domain.vo.OrderConfirmVO;
import com.mooc.trade.domain.vo.OrderPageVO;
import com.mooc.trade.domain.vo.OrderVO;
import com.mooc.trade.domain.vo.PlaceOrderResultVO;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * <p>
 * 订单 服务类
 * </p>
 *
 * @author 虎哥
 * @since 2022-08-29
 */
public interface IOrderService extends IService<Order> {

    PlaceOrderResultVO placeOrder(PlaceOrderDTO placeOrderDTO);

    @Transactional
    void saveOrderAndDetails(Order order, List<OrderDetail> orderDetails);

    void cancelOrder(Long orderId);

    void deleteOrder(Long id);

    PageDTO<OrderPageVO> queryMyOrderPage(OrderPageQuery pageQuery);

    OrderVO queryOrderById(Long id);

    PlaceOrderResultVO queryOrderStatus(Long orderId);

    void handlePaySuccess(PayResultDTO payResult);

    PlaceOrderResultVO enrolledFreeCourse(Long courseId);

    OrderConfirmVO prePlaceOrder(List<Long> courseIds);

}
