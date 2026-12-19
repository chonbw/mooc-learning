package com.mooc.learning.service;

import com.mooc.learning.domain.po.SignRecord;
import com.baomidou.mybatisplus.extension.service.IService;
import com.mooc.learning.domain.vo.SignResultVO;

/**
 * <p>
 * 签到记录表 服务类
 * </p>
 *
 * @author author
 * @since 2026-07-30
 */
public interface ISignRecordService extends IService<SignRecord> {

    SignResultVO addSignRecords();

    Byte[] querySignRecords();
}
