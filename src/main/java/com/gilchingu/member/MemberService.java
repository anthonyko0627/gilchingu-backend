package com.gilchingu.member;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gilchingu.common.ApiException;

@Service
public class MemberService {

    private final MemberRepository memberRepository;
    private final MoveConditionRepository conditionRepository;

    public MemberService(MemberRepository memberRepository, MoveConditionRepository conditionRepository) {
        this.memberRepository = memberRepository;
        this.conditionRepository = conditionRepository;
    }

    /** 토큰은 있는데 회원이 없으면(탈퇴 등) 다시 로그인하게 한다. */
    public Member get(Long memberId) {
        return memberRepository.findById(memberId).orElseThrow(() ->
                new ApiException(HttpStatus.UNAUTHORIZED, "LOGIN_REQUIRED", "회원 정보를 찾지 못했어요. 다시 로그인해 주세요."));
    }

    /** 탈퇴한 회원의 토큰으로 새 데이터를 만들지 않게, 저장하기 전에 부른다. */
    public void requireMember(Long memberId) {
        if (!memberRepository.existsById(memberId)) {
            get(memberId);
        }
    }

    @Transactional
    public MoveCondition condition(Long memberId) {
        requireMember(memberId);
        return conditionRepository.findByMemberId(memberId)
                .orElseGet(() -> conditionRepository.save(MoveCondition.defaults(memberId)));
    }

    @Transactional
    public MeResponse me(Long memberId) {
        return MeResponse.of(get(memberId), condition(memberId));
    }

    @Transactional
    public MeResponse changeSettings(Long memberId, SettingsRequest request) {
        Member member = get(memberId);
        member.changeSettings(request.fontSize(), request.notifyOn(), request.mobility());
        return MeResponse.of(member, condition(memberId));
    }

    @Transactional
    public ConditionDto saveCondition(Long memberId, ConditionDto dto) {
        get(memberId);
        MoveCondition c = condition(memberId);
        c.change(dto.maxSlopeLevel(), dto.avoidStairs(), dto.avoidCurb(), dto.preferElevator());
        return ConditionDto.from(c);
    }
}
