package com.mooc.promotion.service;

import com.mooc.common.domain.dto.PageDTO;
import com.mooc.promotion.domain.po.Coupon;
import com.mooc.promotion.domain.po.ExchangeCode;
import com.baomidou.mybatisplus.extension.service.IService;
import com.mooc.promotion.domain.vo.ExchangeCodeVO;
import com.mooc.promotion.query.CodeQuery;

import javax.validation.Valid;

/**
 * <p>
 * 兑换码 服务类
 * </p>
 *
 * @author author
 * @since 2026-08-01
 */
public interface IExchangeCodeService extends IService<ExchangeCode> {

    void asyncGenerateCode(Coupon coupon);

    boolean updateExchangeMark(long serialNum, boolean mark);

    Long exchangeTargetId(long serialNum);

    PageDTO<ExchangeCodeVO> queryCodePage(@Valid CodeQuery query);
}
