package com.mooc.remark.controller;


import com.mooc.remark.domain.dto.LikeRecordFormDTO;
import com.mooc.api.dto.remark.NoteLikeStateDTO;
import com.mooc.remark.service.ILikedRecordService;
import io.swagger.annotations.Api;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;
import java.util.Set;

/**
 * <p>
 * 点赞记录表 前端控制器
 * </p>
 *
 * @author author
 * @since 2026-07-28
 */
@RestController
@RequestMapping("/likes")
@Api(tags = "点赞业务相关接口")
@RequiredArgsConstructor
public class LikedRecordController {

    private final ILikedRecordService likedRecordService;

    @GetMapping("/notes/states")
    public List<NoteLikeStateDTO> queryNoteLikeStates(@RequestParam("bizIds") List<Long> bizIds) {
        return likedRecordService.queryNoteLikeStates(bizIds);
    }

    @GetMapping("/notes/list")
    public Set<Long> isNoteLiked(@RequestParam("bizIds") List<Long> bizIds) {
        return likedRecordService.isNoteLiked(bizIds);
    }

    @PostMapping
    @Operation(summary = "点赞或取消点赞")
    public void addLikeRecord(@Valid @RequestBody LikeRecordFormDTO recordDTO) {
        likedRecordService.addLikeRecord(recordDTO);
    }

    @GetMapping("list")
    @Operation(summary = "查询指定业务id的点赞状态")
    public Set<Long> isBizLiked(@RequestParam("bizIds") List<Long> bizIds){
        return likedRecordService.isBizLiked(bizIds);
    }


}
