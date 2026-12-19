package com.mooc.trade.service;

import com.mooc.trade.domain.dto.OrderDelayQueryDTO;
import com.mooc.trade.domain.dto.PayApplyFormDTO;
import com.mooc.trade.domain.vo.PayChannelVO;

import java.util.List;

public interface IPayService {
    List<PayChannelVO> queryPayChannels();

    String applyPayOrder(PayApplyFormDTO payApply);

    void queryPayResult(OrderDelayQueryDTO message);
}
