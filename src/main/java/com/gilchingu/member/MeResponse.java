package com.gilchingu.member;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonProperty;

/** 내 정보 (회원 + 이동 조건 + 설정) */
public record MeResponse(
        Long id,
        String name,
        String email,
        String role,
        String mobility,
        Settings settings,
        ConditionDto condition,
        LocalDateTime createdAt
) {
    public record Settings(String fontSize, @JsonProperty("notify") boolean notifyOn) {
    }

    public static MeResponse of(Member m, MoveCondition c) {
        return new MeResponse(m.getId(), m.getName(), m.getEmail(), m.getRole(), m.getMobility(),
                new Settings(m.getFontSize(), Boolean.TRUE.equals(m.getNotify())),
                ConditionDto.from(c), m.getCreatedAt());
    }
}
