package com.mooc.remark.service;

import com.mooc.remark.domain.dto.LikeRecordFormDTO;
import com.mooc.api.dto.remark.NoteLikeStateDTO;
import com.mooc.remark.domain.po.LikedRecord;
import com.baomidou.mybatisplus.extension.service.IService;

import javax.validation.Valid;
import java.util.List;
import java.util.Set;

/**
 * <p>
 * 点赞记录表 服务类
 * </p>
 *
 * @author author
 * @since 2026-07-28
 */
public interface ILikedRecordService extends IService<LikedRecord> {

    void addLikeRecord(@Valid LikeRecordFormDTO recordDTO);

    Set<Long> isBizLiked(List<Long> bizIds);
    Set<Long> isNoteLiked(List<Long> bizIds);
    List<NoteLikeStateDTO> queryNoteLikeStates(List<Long> bizIds);

    void readLikedTimesAndSendMessage(String bizType, int maxBizSize);
}
