package com.mooc.message.thirdparty;

import com.mooc.api.dto.sms.SmsInfoDTO;
import com.mooc.message.domain.po.MessageTemplate;

/**
 * 第三方接口对接平台
 */
public interface ISmsHandler {

    /**
     * 发送短信
     */
    void send(SmsInfoDTO platformSmsInfoDTO, MessageTemplate template);


}
