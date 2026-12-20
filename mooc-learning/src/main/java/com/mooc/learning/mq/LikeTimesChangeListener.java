package com.mooc.learning.mq;

import com.mooc.api.dto.remark.LikedTimesDTO;
import com.mooc.learning.domain.po.InteractionReply;
import com.mooc.learning.domain.po.Note;
import com.mooc.learning.service.INoteService;
import com.mooc.learning.service.IInteractionReplyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.ExchangeTypes;
import org.springframework.amqp.rabbit.annotation.Exchange;
import org.springframework.amqp.rabbit.annotation.Queue;
import org.springframework.amqp.rabbit.annotation.QueueBinding;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

import static com.mooc.common.constants.MqConstants.Exchange.LIKE_RECORD_EXCHANGE;
import static com.mooc.common.constants.MqConstants.Key.QA_LIKED_TIMES_KEY;
import static com.mooc.common.constants.MqConstants.Key.NOTE_LIKED_TIMES_KEY;

@Slf4j
@Component
@RequiredArgsConstructor
public class LikeTimesChangeListener {
    private final INoteService noteService;

    @RabbitListener(bindings = @QueueBinding(
            value = @Queue(name = "note.liked.times.queue", durable = "true"),
            exchange = @Exchange(name = LIKE_RECORD_EXCHANGE, type = ExchangeTypes.TOPIC),
            key = NOTE_LIKED_TIMES_KEY))
    public void listenNoteLikedTimesChange(List<LikedTimesDTO> counts) {
        if (counts == null || counts.isEmpty()) return;
        List<Note> notes = new ArrayList<>(counts.size());
        for (LikedTimesDTO count : counts) {
            Note note = new Note();
            note.setId(count.getBizId());
            note.setLikedTimes(count.getLikedTimes());
            notes.add(note);
        }
        noteService.updateBatchById(notes);
    }

    private final IInteractionReplyService replyService;

    @RabbitListener(bindings = @QueueBinding(
            value = @Queue(name = "qa.liked.times.queue", durable = "true"),
            exchange = @Exchange(name = LIKE_RECORD_EXCHANGE, type = ExchangeTypes.TOPIC),
            key = QA_LIKED_TIMES_KEY
    ))
    public void listenReplyLikedTimesChange(List<LikedTimesDTO> likedTimesDTOs){
        log.debug("监听到回答或评论的点赞数变更");

        List<InteractionReply> list = new ArrayList<>(likedTimesDTOs.size());
        for (LikedTimesDTO dto : likedTimesDTOs) {
            InteractionReply r = new InteractionReply();
            r.setId(dto.getBizId());
            r.setLikedTimes(dto.getLikedTimes());
            list.add(r);
        }
        replyService.updateBatchById(list);
    }
}
