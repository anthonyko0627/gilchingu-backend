package com.gilchingu.member;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** 이동 조건 (요청·응답 같은 모양, 프론트 DEFAULT_CONDITION 과 같다) */
public record ConditionDto(
        @NotNull @Min(1) @Max(5) Integer maxSlopeLevel,
        @NotNull Boolean avoidStairs,
        @NotNull Boolean avoidCurb,
        @NotNull Boolean preferElevator
) {
    public static ConditionDto from(MoveCondition c) {
        return new ConditionDto(c.getMaxSlopeLevel(), c.getAvoidStairs(), c.getAvoidCurb(), c.getPreferElevator());
    }
}
