package com.mooc.api.client.remark;

import com.mooc.api.client.remark.fallback.RemarkClientFallback;
import com.mooc.api.dto.remark.NoteLikeStateDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Set;
import java.util.List;

@FeignClient(value = "remark-service", fallbackFactory = RemarkClientFallback.class)
public interface RemarkClient {
    @GetMapping("/likes/list")
    Set<Long> isBizLiked(@RequestParam("bizIds") Iterable<Long> bizIds);

    @GetMapping("/likes/notes/list")
    Set<Long> isNoteLiked(@RequestParam("bizIds") Iterable<Long> bizIds);

    @GetMapping("/likes/notes/states")
    List<NoteLikeStateDTO> queryNoteLikeStates(@RequestParam("bizIds") Iterable<Long> bizIds);
}
