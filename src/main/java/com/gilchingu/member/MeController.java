package com.gilchingu.member;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.gilchingu.auth.LoginMember;

import jakarta.validation.Valid;

/** 내 정보·설정·이동 조건 (로그인 필요) */
@RestController
@RequestMapping("/api/me")
public class MeController {

    private final MemberService memberService;

    public MeController(MemberService memberService) {
        this.memberService = memberService;
    }

    @GetMapping
    public MeResponse me(@AuthenticationPrincipal Jwt jwt) {
        return memberService.me(LoginMember.id(jwt));
    }

    /** 글자 크기·알림·이동 방식 */
    @PatchMapping("/settings")
    public MeResponse changeSettings(@AuthenticationPrincipal Jwt jwt, @RequestBody SettingsRequest request) {
        return memberService.changeSettings(LoginMember.id(jwt), request);
    }

    @GetMapping("/condition")
    public ConditionDto condition(@AuthenticationPrincipal Jwt jwt) {
        return ConditionDto.from(memberService.condition(LoginMember.id(jwt)));
    }

    @PutMapping("/condition")
    public ConditionDto saveCondition(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ConditionDto request) {
        return memberService.saveCondition(LoginMember.id(jwt), request);
    }
}
