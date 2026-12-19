package com.mooc.learning.service;

import com.mooc.common.domain.dto.PageDTO;
import com.mooc.learning.domain.dto.ReplyDTO;
import com.mooc.learning.domain.po.InteractionReply;
import com.baomidou.mybatisplus.extension.service.IService;
import com.mooc.learning.domain.query.ReplyPageQuery;
import com.mooc.learning.domain.vo.ReplyVO;

/**
 * <p>
 * 互动问题的回答或评论 服务类
 * </p>
 *
 * @author author
 * @since 2026-07-17
 */
public interface IInteractionReplyService extends IService<InteractionReply> {

    // ==================== 用户端 ====================

    void saveReply(ReplyDTO replyDTO);

    PageDTO<ReplyVO> queryReplyPage(ReplyPageQuery pageQuery, boolean isAdmin);

    // ==================== 管理端 ====================

    void hiddenReply(Long id, Boolean hidden);

    ReplyVO queryReplyById(Long id);
}

