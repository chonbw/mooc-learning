package com.mooc.trade.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.mooc.common.domain.dto.PageDTO;
import com.mooc.pay.sdk.dto.RefundResultDTO;
import com.mooc.trade.domain.dto.ApproveFormDTO;
import com.mooc.trade.domain.dto.RefundCancelDTO;
import com.mooc.trade.domain.dto.RefundFormDTO;
import com.mooc.trade.domain.po.RefundApply;
import com.mooc.trade.domain.query.RefundApplyPageQuery;
import com.mooc.trade.domain.vo.RefundApplyPageVO;
import com.mooc.trade.domain.vo.RefundApplyVO;

import java.util.List;

/**
 * <p>
 * 退款申请 服务类
 * </p>
 *
 * @author 虎哥
 * @since 2022-08-29
 */
public interface IRefundApplyService extends IService<RefundApply> {

    List<RefundApply> queryByDetailId(Long id);

    void applyRefund(RefundFormDTO refundFormDTO);

    PageDTO<RefundApplyPageVO> queryRefundApplyByPage(RefundApplyPageQuery pageQuery);

    RefundApplyVO queryRefundDetailById(Long id);

    RefundApplyVO nextRefundApplyToApprove();

    void approveRefundApply(ApproveFormDTO approveDTO);

    void cancelRefundApply(RefundCancelDTO cancelDTO);

    RefundApplyVO queryRefundDetailByDetailId(Long id);

    void handleRefundResult(RefundResultDTO refundResult);

    List<RefundApply> queryApplyToSend(int page, int size);

    void sendRefundRequest(RefundApply refundApply);

    boolean checkRefundStatus(RefundApply refundApply);
}
