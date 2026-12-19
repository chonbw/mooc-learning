package com.mooc.exam.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.mooc.api.dto.exam.QuestionDTO;
import com.mooc.common.domain.dto.PageDTO;
import com.mooc.exam.domain.dto.QuestionFormDTO;
import com.mooc.exam.domain.po.Question;
import com.mooc.exam.domain.query.QuestionPageQuery;
import com.mooc.exam.domain.vo.QuestionDetailVO;
import com.mooc.exam.domain.vo.QuestionPageVO;

import java.util.List;
import java.util.Map;

/**
 * <p>
 * 题目 服务类
 * </p>
 *
 * @author 虎哥
 * @since 2022-09-02
 */
public interface IQuestionService extends IService<Question> {

    void addQuestion(QuestionFormDTO questionFormDTO);

    void updateQuestion(QuestionFormDTO questionDTO);

    void deleteQuestionById(Long id);

    PageDTO<QuestionPageVO> queryQuestionByPage(QuestionPageQuery query);

    QuestionDetailVO queryQuestionDetailById(Long id);

    List<QuestionDTO> queryQuestionByIds(List<Long> ids);

    Map<Long, Integer> countQuestionNumOfCreater(List<Long> createrIds);

    List<QuestionDTO> queryQuestionByBizId(Long bizId);

    Boolean checkNameValid(String name);

    Map<Long, Integer> queryQuestionScores(List<Long> ids);
}
