package com.mooc.api.client.remark.fallback;

import com.mooc.api.client.remark.RemarkClient;
import com.mooc.api.dto.remark.NoteLikeStateDTO;
import com.mooc.common.utils.CollUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;

import java.util.Set;
import java.util.List;
import java.util.Collections;

@Slf4j
public class RemarkClientFallback implements FallbackFactory<RemarkClient> {

    @Override
    public RemarkClient create(Throwable cause) {
        log.error("查询remark-service服务异常", cause);
        return new RemarkClient() {
            @Override
            public List<NoteLikeStateDTO> queryNoteLikeStates(Iterable<Long> bizIds) {
                return Collections.emptyList();
            }
            @Override
            public Set<Long> isNoteLiked(Iterable<Long> bizIds) {
                return CollUtils.emptySet();
            }

            @Override
            public Set<Long> isBizLiked(Iterable<Long> bizIds) {
                return CollUtils.emptySet();
            }
        };
    }
}
