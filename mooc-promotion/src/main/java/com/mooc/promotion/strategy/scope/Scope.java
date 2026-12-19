package com.mooc.promotion.strategy.scope;

import com.mooc.api.dto.promotion.OrderCourseDTO;
import com.mooc.promotion.constants.ScopeType;

import java.util.List;

public interface Scope {

    boolean canUse(OrderCourseDTO course);

    ScopeType getType();

    List<Long> getScopeIds();
}
