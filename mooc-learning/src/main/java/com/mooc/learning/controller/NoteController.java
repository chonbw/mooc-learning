package com.mooc.learning.controller;

import com.mooc.common.domain.dto.PageDTO;
import com.mooc.learning.domain.dto.NoteFormDTO;
import com.mooc.learning.domain.query.NotePageQuery;
import com.mooc.learning.domain.vo.NoteVO;
import com.mooc.learning.service.INoteService;
import com.mooc.learning.domain.po.InteractionReply;
import com.mooc.learning.domain.po.Note;
import com.mooc.learning.service.IInteractionReplyService;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;

/**
 * <p>
 *  控制器
 * </p>
 *
 * @author 虎哥
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/notes")
public class NoteController {

    private final INoteService noteService;
    private final IInteractionReplyService replyService;
    private final com.mooc.learning.service.IInteractionQuestionService questionService;

    @GetMapping("/{id}/likeable")
    public boolean isLikeable(@PathVariable("id") Long id, @RequestParam("bizType") String bizType) {
        if ("NOTE".equals(bizType)) {
            Note note = noteService.getById(id);
            return note != null && note.getGatheredNoteId() == null
                    && !Boolean.TRUE.equals(note.getIsPrivate()) && !Boolean.TRUE.equals(note.getHidden());
        }
        if ("QA".equals(bizType)) {
            InteractionReply reply = replyService.getById(id);
            if (reply == null || Boolean.TRUE.equals(reply.getHidden())) return false;
            com.mooc.learning.domain.po.InteractionQuestion question = questionService.getById(reply.getQuestionId());
            if (question == null || Boolean.TRUE.equals(question.getHidden())) return false;
            if (reply.getAnswerId() == null || reply.getAnswerId() == 0) return true;
            InteractionReply root = replyService.getById(reply.getAnswerId());
            return root != null && !Boolean.TRUE.equals(root.getHidden())
                    && java.util.Objects.equals(root.getQuestionId(), reply.getQuestionId());
        }
        return false;
    }

    @ApiOperation("新增笔记")
    @PostMapping
    public void saveNote(@Valid @RequestBody NoteFormDTO noteDTO) {
        noteService.saveNote(noteDTO);
    }

    @ApiOperation("采集笔记")
    @PostMapping("/gathers/{id}")
    public void gatherNote(
            @ApiParam(value = "笔记id", example = "1") @PathVariable("id") Long id) {
        noteService.gatherNote(id);
    }

    @ApiOperation("取消采集笔记")
    @DeleteMapping("/gathers/{id}")
    public void removeGatherNote(
            @ApiParam(value = "笔记id", example = "1") @PathVariable("id") Long id) {
        noteService.removeGatherNote(id);
    }

    @ApiOperation("更新笔记")
    @PutMapping("/{id}")
    public void updateNote(
            @ApiParam(value = "笔记id", example = "1") @PathVariable("id") Long id,
            @RequestBody NoteFormDTO noteDTO) {
        noteDTO.setId(id);
        noteService.updateNote(noteDTO);
    }

    @ApiOperation("删除我的笔记")
    @DeleteMapping("/{id}")
    public void removeMyNote(@ApiParam(value = "笔记id", example = "1") @PathVariable("id") Long id) {
        noteService.removeMyNote(id);
    }

    @ApiOperation("用户端分页查询笔记")
    @GetMapping("/page")
    public PageDTO<NoteVO> queryNotePage(@Valid NotePageQuery query) {
        return noteService.queryNotePage(query);
    }
}
