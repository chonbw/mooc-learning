package com.mooc.learning.service.impl;

import com.baomidou.mybatisplus.core.metadata.OrderItem;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.mooc.api.client.remark.RemarkClient;
import com.mooc.api.client.user.UserClient;
import com.mooc.api.dto.user.UserDTO;
import com.mooc.common.autoconfigure.mq.RabbitMqHelper;
import com.mooc.common.constants.MqConstants;
import com.mooc.common.domain.dto.PageDTO;
import com.mooc.common.exceptions.BadRequestException;
import com.mooc.common.exceptions.DbException;
import com.mooc.common.enums.UserType;
import com.mooc.learning.service.ILearningLessonService;
import com.mooc.learning.domain.po.LearningLesson;
import com.mooc.learning.enums.LessonStatus;
import java.time.LocalDateTime;
import com.mooc.common.utils.BeanUtils;
import com.mooc.common.utils.CollUtils;
import com.mooc.common.utils.UserContext;
import com.mooc.learning.domain.dto.ReplyDTO;
import com.mooc.learning.domain.po.InteractionQuestion;
import com.mooc.learning.domain.po.InteractionReply;
import com.mooc.learning.domain.query.ReplyPageQuery;
import com.mooc.learning.domain.vo.ReplyVO;
import com.mooc.learning.enums.QuestionStatus;
import com.mooc.learning.mapper.InteractionReplyMapper;
import com.mooc.learning.service.IInteractionQuestionService;
import com.mooc.learning.service.IInteractionReplyService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static com.mooc.common.constants.Constant.DATA_FIELD_NAME_CREATE_TIME;
import static com.mooc.common.constants.Constant.DATA_FIELD_NAME_LIKED_TIME;

/**
 * <p>
 * 互动问题的回答或评论 服务实现类
 * </p>
 *
 * @author author
 * @since 2026-07-17
 */
@Service
@RequiredArgsConstructor
public class InteractionReplyServiceImpl extends ServiceImpl<InteractionReplyMapper, InteractionReply> implements IInteractionReplyService {

    private final IInteractionQuestionService questionService;
    private final UserClient userClient;
    private final RemarkClient remarkClient;
    private final RabbitMqHelper mqHelper;
    private final ILearningLessonService lessonService;

    // ==================== 用户端 ====================

    @Override
    @Transactional
    public void saveReply(ReplyDTO replyDTO) {
        // 1.回复者和身份只由服务端确定，忽略客户端的 userId/isStudent/targetUserId。
        Long userId = UserContext.getUser();
        if (userId == null || replyDTO.getContent() == null || replyDTO.getContent().isBlank()
                || replyDTO.getContent().length() > 500) throw new BadRequestException("回复内容或登录状态无效");
        UserDTO actor = userClient.queryUserById(userId);
        if (actor == null || actor.getType() == null) throw new BadRequestException("用户不存在");
        boolean student = UserType.STUDENT.equalsValue(actor.getType());
        Long questionId = replyDTO.getQuestionId();
        if (questionId == null || questionId <= 0) throw new BadRequestException("问题不存在");
        InteractionQuestion question = questionService.getById(questionId);
        if (question == null || Boolean.TRUE.equals(question.getHidden())) throw new BadRequestException("问题不存在或已隐藏");
        if (student) {
            LearningLesson lesson = lessonService.queryByUserAndCourseId(userId, question.getCourseId());
            if (lesson == null || lesson.getStatus() == LessonStatus.EXPIRED
                    || lesson.getExpireTime() != null && !LocalDateTime.now().isBefore(lesson.getExpireTime())) {
                throw new BadRequestException("请报名有效课程后参与讨论");
            }
        }
        // 2.检查根回答和目标回复属于同一问题、同一楼。
        Long answerId = normalizeId(replyDTO.getAnswerId());
        Long targetId = normalizeId(replyDTO.getTargetReplyId());
        InteractionReply root = answerId == 0 ? null : getById(answerId);
        InteractionReply target = targetId == 0 ? root : getById(targetId);
        validateReplyRelation(questionId, answerId, targetId, root, target);
        boolean isAnswer = answerId == 0;
        InteractionReply reply = new InteractionReply()
                .setUserId(userId).setQuestionId(questionId).setAnswerId(answerId)
                .setContent(replyDTO.getContent().strip()).setAnonymity(Boolean.TRUE.equals(replyDTO.getAnonymity()))
                .setTargetReplyId(isAnswer ? 0L : target.getId())
                .setTargetUserId(isAnswer ? question.getUserId() : target.getUserId());
        if (!save(reply)) throw new DbException("保存回复失败");
        // 3.原子更新回答或评论计数；最新回答必须是真实新增回答的 ID。
        if (!isAnswer && !lambdaUpdate().setSql("reply_times = reply_times + 1")
                .eq(InteractionReply::getId, answerId).eq(InteractionReply::getQuestionId, questionId).update()) {
            throw new DbException("更新评论数量失败");
        }
        if ((isAnswer || student) && !questionService.lambdaUpdate()
                .set(isAnswer, InteractionQuestion::getLatestAnswerId, reply.getId())
                .setSql(isAnswer, "answer_times = answer_times + 1")
                .set(student, InteractionQuestion::getStatus, QuestionStatus.UN_CHECK.getValue())
                .eq(InteractionQuestion::getId, questionId).eq(InteractionQuestion::getHidden, false).update()) {
            throw new DbException("更新问题失败");
        }
        // 4.学员积分使用可信身份，实际消息可靠性后续单独改造。
        if (student) mqHelper.send(MqConstants.Exchange.LEARNING_EXCHANGE, MqConstants.Key.WRITE_REPLY, userId);
    }

    static long normalizeId(Long id) {
        if (id == null || id == 0) return 0;
        if (id < 0) throw new BadRequestException("回复编号无效");
        return id;
    }

    static void validateReplyRelation(Long questionId, long answerId, long targetId,
                                      InteractionReply root, InteractionReply target) {
        if (answerId == 0) {
            if (targetId != 0) throw new BadRequestException("一级回答不能引用其他回复");
            return;
        }
        if (root == null || !Objects.equals(root.getId(), answerId)
                || !Objects.equals(root.getQuestionId(), questionId) || normalizeId(root.getAnswerId()) != 0
                || Boolean.TRUE.equals(root.getHidden())) throw new BadRequestException("上级回答不存在或不可回复");
        if (target == null || !Objects.equals(target.getQuestionId(), questionId)
                || !Objects.equals(target.getId(), targetId == 0 ? answerId : targetId)
                || Boolean.TRUE.equals(target.getHidden())
                || (!Objects.equals(target.getId(), answerId) && normalizeId(target.getAnswerId()) != answerId)) {
            throw new BadRequestException("目标回复不属于该回答或不可回复");
        }
    }

    @Override
    public PageDTO<ReplyVO> queryReplyPage(ReplyPageQuery query, boolean isAdmin) {
            // 1.明确查询根回答或某一楼的评论，拒绝混合参数和过大的分页。
            Long questionId = query.getQuestionId();
            Long answerId = query.getAnswerId();
            if ((questionId == null) == (answerId == null) || query.getPageNo() == null
                    || query.getPageNo() < 1 || query.getPageSize() == null
                    || query.getPageSize() < 1 || query.getPageSize() > 100) {
                throw new BadRequestException("回复查询参数无效");
            }
            boolean isQueryAnswer = questionId != null;
            if (!isQueryAnswer) {
                InteractionReply root = getById(answerId);
                if (root == null || normalizeId(root.getAnswerId()) != 0 || !isAdmin && Boolean.TRUE.equals(root.getHidden()))
                    return PageDTO.empty(0L, 0L);
                questionId = root.getQuestionId();
            }
            InteractionQuestion question = questionService.getById(questionId);
            if (question == null || !isAdmin && Boolean.TRUE.equals(question.getHidden())) return PageDTO.empty(0L, 0L);
            Page<InteractionReply> page = lambdaQuery()
                    .eq(InteractionReply::getQuestionId, questionId)
                    .eq(InteractionReply::getAnswerId, isQueryAnswer ? 0L : answerId)
                    .eq(!isAdmin, InteractionReply::getHidden, false)
                    .page(query.toMpPage(OrderItem.desc(DATA_FIELD_NAME_LIKED_TIME),
                            OrderItem.asc(DATA_FIELD_NAME_CREATE_TIME), OrderItem.asc("id")));
            List<InteractionReply> records = page.getRecords();
            if (CollUtils.isEmpty(records)) return PageDTO.empty(page);
            // 3.数据处理，需要查询：提问者信息、回复目标信息、当前用户是否点赞
            Set<Long> userIds = new HashSet<>();
            Set<Long> answerIds = new HashSet<>();
            Set<Long> targetReplyIds = new HashSet<>();
            // 3.1.获取提问者id 、回复的目标id、当前回答或评论id（统计点赞信息）
            for (InteractionReply r : records) {
                if (!r.getAnonymity() || isAdmin) {
                    // 非匿名
                    userIds.add(r.getUserId());
                }
                targetReplyIds.add(r.getTargetReplyId());
                answerIds.add(r.getId());
            }
            // 3.2.查询目标回复，如果目标回复不是匿名，则需要查询出目标回复的用户信息
            targetReplyIds.remove(0L);
            targetReplyIds.remove(null);
            Map<Long, InteractionReply> targets = new HashMap<>();
            if (targetReplyIds.size() > 0) {
                List<InteractionReply> targetReplies = listByIds(targetReplyIds);
                for (InteractionReply targetReply : targetReplies) targets.put(targetReply.getId(), targetReply);
                Set<Long> targetUserIds = targetReplies.stream()
                        .filter(Predicate.not(InteractionReply::getAnonymity).or(r -> isAdmin))
                        .map(InteractionReply::getUserId)
                        .collect(Collectors.toSet());
                userIds.addAll(targetUserIds);
            }
            // 3.3.查询用户
            Map<Long, UserDTO> userMap = new HashMap<>(userIds.size());
            if (userIds.size() > 0) {
                List<UserDTO> users = userClient.queryUserByIds(userIds);
                userMap = users.stream().collect(Collectors.toMap(UserDTO::getId, u -> u));
            }
            // 3.4.查询用户点赞状态
            Set<Long> bizLiked = remarkClient.isBizLiked(answerIds);
            // 4.处理VO
            List<ReplyVO> list = new ArrayList<>(records.size());
            for (InteractionReply r : records) {
                // 4.1.拷贝基础属性
                ReplyVO v = BeanUtils.toBean(r, ReplyVO.class);
                list.add(v);
                if (!isAdmin && Boolean.TRUE.equals(r.getAnonymity())) v.setUserId(null);
                // 4.2.回复人信息
                if (!r.getAnonymity() || isAdmin) {
                    UserDTO userDTO = userMap.get(r.getUserId());
                    if (userDTO != null) {
                        v.setUserIcon(userDTO.getIcon());
                        v.setUserName(userDTO.getName());
                        v.setUserType(userDTO.getType());
                    }
                }
                // 4.3.如果存在评论的目标，则需要设置目标用户信息
                // 目标昵称根据真实目标回复决定；匿名或隐藏的目标不得泄露身份。
                InteractionReply actualTarget = targets.get(r.getTargetReplyId());
                if (actualTarget != null && Objects.equals(actualTarget.getQuestionId(), question.getId())
                        && (isAdmin || !Boolean.TRUE.equals(actualTarget.getAnonymity()) && !Boolean.TRUE.equals(actualTarget.getHidden()))) {
                    UserDTO targetUser = userMap.get(actualTarget.getUserId());
                    if (targetUser != null) v.setTargetUserName(targetUser.getName());
                }
                v.setLiked(bizLiked != null && bizLiked.contains(r.getId()));
            }
            return new PageDTO<>(page.getTotal(), page.getPages(), list);
        }

        // ==================== 管理端 ====================

        @Override
        @Transactional
        public void hiddenReply(Long id, Boolean hidden) {
            // 1.查询
            InteractionReply old = getById(id);
            if (old == null) {
                return;
            }

            // 2.隐藏回答
            InteractionReply reply = new InteractionReply();
            reply.setId(id);
            reply.setHidden(hidden);
            updateById(reply);

            // 根回答隐藏时，用户查询整楼已被拦截；不覆盖每条子回复自己的隐藏状态。
        }

        @Override
        public ReplyVO queryReplyById(Long id) {
            // 1.根据id查询
            InteractionReply r = getById(id);
            if (r == null) throw new BadRequestException("回复不存在");
            // 2.数据处理，需要查询用户信息、评论目标信息、当前用户是否点赞
            Set<Long> userIds = new HashSet<>();
            // 2.1.获取用户 id
            userIds.add(r.getUserId());
            // 2.2.查询评论目标，如果评论目标不是匿名，则需要查询出目标回复的用户id
            if (r.getTargetReplyId() != null && r.getTargetReplyId() != 0) {
                InteractionReply target = getById(r.getTargetReplyId());
                if (target != null && !Boolean.TRUE.equals(target.getAnonymity())) {
                    userIds.add(target.getUserId());
                }
            }
            // 2.3.查询用户详细
            Map<Long, UserDTO> userMap = new HashMap<>(userIds.size());
            if (userIds.size() > 0) {
                List<UserDTO> users = userClient.queryUserByIds(userIds);
                userMap = users.stream().collect(Collectors.toMap(UserDTO::getId, u -> u));
            }
            // 2.4.查询用户点赞状态
            Set<Long> bizLiked = remarkClient.isBizLiked(CollUtils.singletonList(id));
            // 4.处理VO
            // 4.1.拷贝基础属性
            ReplyVO v = BeanUtils.toBean(r, ReplyVO.class);
            // 4.2.回复人信息
            UserDTO userDTO = userMap.get(r.getUserId());
            if (userDTO != null) {
                v.setUserIcon(userDTO.getIcon());
                v.setUserName(userDTO.getName());
                v.setUserType(userDTO.getType());
            }
            // 4.3.目标用户
            UserDTO targetUser = userMap.get(r.getTargetUserId());
            if (targetUser != null) {
                v.setTargetUserName(targetUser.getName());
            }
            // 4.4.点赞状态
            v.setLiked(bizLiked != null && bizLiked.contains(id));
            return v;
        }

    }
