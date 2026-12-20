package com.mooc.learning.controller;

import com.mooc.common.domain.dto.PageDTO;
import com.mooc.api.client.user.UserClient;
import com.mooc.common.exceptions.ForbiddenException;
import com.mooc.common.utils.UserContext;
import com.mooc.learning.domain.query.NoteAdminPageQuery;
import com.mooc.learning.domain.vo.NoteAdminDetailVO;
import com.mooc.learning.domain.vo.NoteAdminVO;
import com.mooc.learning.service.INoteService;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * <p>
 *  控制器
 * </p>
 *
 * @author 虎哥
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/admin/notes")
public class NoteAdminController {

    private final INoteService noteService;
    private final UserClient userClient;

    private void requireStaff() {
        Long id = UserContext.getUser();
        if (id == null || !Integer.valueOf(1).equals(userClient.queryUserType(id))) {
            throw new ForbiddenException("仅限管理端员工访问");
        }
    }

    @ApiOperation("管理端分页查询笔记")
    @GetMapping("/page")
    public PageDTO<NoteAdminVO> queryNotePageForAdmin(NoteAdminPageQuery query) {
        requireStaff();
        return noteService.queryNotePageForAdmin(query);
    }

    @ApiOperation("管理端查询笔记详情")
    @GetMapping("/{id}")
    public NoteAdminDetailVO queryNoteDetailForAdmin(
            @ApiParam(value = "笔记id", example = "1") @PathVariable("id") Long id) {
        requireStaff();
        return noteService.queryNoteDetailForAdmin(id);
    }

    @ApiOperation("隐藏指定笔记")
    @PutMapping("/{id}/hidden/{hidden}")
    public void hiddenNote(
            @ApiParam(value = "笔记id", example = "1") @PathVariable("id") Long id,
            @ApiParam(value = "是否隐藏", example = "false") @PathVariable("hidden") Boolean hidden) {
        requireStaff();
        noteService.hiddenNote(id, hidden);
    }
}
