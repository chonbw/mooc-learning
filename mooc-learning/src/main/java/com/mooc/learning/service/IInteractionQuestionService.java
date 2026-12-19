package com.mooc.learning.service;

import com.mooc.common.domain.dto.PageDTO;
import com.mooc.learning.domain.dto.QuestionFormDTO;
import com.mooc.learning.domain.po.InteractionQuestion;
import com.baomidou.mybatisplus.extension.service.IService;
import com.mooc.learning.domain.query.QuestionAdminPageQuery;
import com.mooc.learning.domain.query.QuestionPageQuery;
import com.mooc.learning.domain.vo.QuestionAdminVO;
import com.mooc.learning.domain.vo.QuestionVO;

import javax.validation.Valid;

/**
 * <p>
 * 互动提问的问题表 服务类
 * </p>
 *
 * @author author
 * @since 2026-07-17
 */
public interface IInteractionQuestionService extends IService<InteractionQuestion> {

    // ==================== 用户端 ====================

    void saveQuestion(@Valid QuestionFormDTO questionDTO);

    void updateQuestion(Long id, QuestionFormDTO questionDTO);

    void deleteById(Long id);

    PageDTO<QuestionVO> queryQuestionPage(QuestionPageQuery query);

    QuestionVO queryQuestionById(Long id);

    // ==================== 管理端 ====================

    PageDTO<QuestionAdminVO> queryQuestionPageAdmin(QuestionAdminPageQuery query);

    QuestionAdminVO queryQuestionByIdAdmin(Long id);

    void hiddenQuestion(Long id, Boolean hidden);
}
