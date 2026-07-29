package com.tianji.learning.controller;


import com.tianji.learning.domain.vo.SignResultVO;
import com.tianji.learning.service.ISignRecordService;
import io.swagger.annotations.Api;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import org.springframework.web.bind.annotation.RestController;

/**
 * <p>
 * 签到记录表 前端控制器
 * </p>
 *
 * @author author
 * @since 2026-07-30
 */
@RestController
@RequestMapping("/sign-records")
@Api(tags = "签到相关接口")
@RequiredArgsConstructor
public class SignRecordController {

    private final ISignRecordService recordService;

    @Operation(summary = "签到功能接口")
    @PostMapping
    public SignResultVO addSignRecords() {
        return recordService.addSignRecords();
    }

    @Operation(summary = "查询签到记录")
    @GetMapping
    public Byte[] querySignRecords() {
        return recordService.querySignRecords();
    }
}
