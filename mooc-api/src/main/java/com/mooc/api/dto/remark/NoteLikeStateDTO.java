package com.mooc.api.dto.remark;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class NoteLikeStateDTO {
    private Long bizId;
    private boolean liked;
    private int likedTimes;
}
