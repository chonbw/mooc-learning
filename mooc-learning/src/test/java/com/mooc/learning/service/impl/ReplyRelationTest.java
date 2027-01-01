package com.mooc.learning.service.impl;

import com.mooc.common.exceptions.BadRequestException;
import com.mooc.learning.domain.po.InteractionReply;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ReplyRelationTest {
    private InteractionReply reply(long id,long q,long root){
        return new InteractionReply().setId(id).setQuestionId(q).setAnswerId(root).setHidden(false);
    }
    @Test void rootAnswerCannotTargetAnotherReply(){
        assertThrows(BadRequestException.class,()->InteractionReplyServiceImpl.validateReplyRelation(1L,0,9,null,null));
        assertDoesNotThrow(()->InteractionReplyServiceImpl.validateReplyRelation(1L,0,0,null,null));
    }
    @Test void commentCannotCrossQuestionOrRoot(){
        InteractionReply root=reply(10,1,0);
        assertThrows(BadRequestException.class,()->InteractionReplyServiceImpl.validateReplyRelation(2L,10,10,root,root));
        assertThrows(BadRequestException.class,()->InteractionReplyServiceImpl.validateReplyRelation(1L,10,11,root,reply(11,1,20)));
        assertThrows(BadRequestException.class,()->InteractionReplyServiceImpl.validateReplyRelation(1L,10,12,root,reply(12,2,10)));
    }
    @Test void hiddenAndMissingParentsRejected(){
        InteractionReply root=reply(10,1,0);
        assertThrows(BadRequestException.class,()->InteractionReplyServiceImpl.validateReplyRelation(1L,10,11,root,null));
        root.setHidden(true);
        assertThrows(BadRequestException.class,()->InteractionReplyServiceImpl.validateReplyRelation(1L,10,10,root,root));
    }
    @Test void nestedAndDirectCommentsRetainRoot(){
        InteractionReply root=reply(10,1,0);
        assertDoesNotThrow(()->InteractionReplyServiceImpl.validateReplyRelation(1L,10,0,root,root));
        assertDoesNotThrow(()->InteractionReplyServiceImpl.validateReplyRelation(1L,10,11,root,reply(11,1,10)));
    }
}
