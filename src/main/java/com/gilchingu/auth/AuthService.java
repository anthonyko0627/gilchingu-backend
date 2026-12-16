package com.gilchingu.auth;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gilchingu.common.ApiException;
import com.gilchingu.config.GilchinguProperties;
import com.gilchingu.member.MeResponse;
import com.gilchingu.member.Member;
import com.gilchingu.member.MemberRepository;
import com.gilchingu.member.MemberService;
import com.gilchingu.member.MoveCondition;
import com.gilchingu.member.MoveConditionRepository;

/**
 * 구글 로그인.
 * 1. 구글 ID 토큰 확인
 * 2. 이미 가입한 회원이면 바로 토큰 발급
 * 3. 처음이면 약관 동의(agreeTerms=true)가 있어야 회원을 만들고 기본 이동 조건도 만든다
 */
@Service
public class AuthService {

    private final GoogleTokenVerifier googleTokenVerifier;
    private final MemberRepository memberRepository;
    private final MoveConditionRepository conditionRepository;
    private final MemberService memberService;
    private final TokenService tokenService;
    private final GilchinguProperties properties;

    public AuthService(GoogleTokenVerifier googleTokenVerifier, MemberRepository memberRepository,
                       MoveConditionRepository conditionRepository, MemberService memberService,
                       TokenService tokenService, GilchinguProperties properties) {
        this.googleTokenVerifier = googleTokenVerifier;
        this.memberRepository = memberRepository;
        this.conditionRepository = conditionRepository;
        this.memberService = memberService;
        this.tokenService = tokenService;
        this.properties = properties;
    }

    @Transactional
    public AuthResponse loginWithGoogle(String idToken, boolean agreeTerms, Boolean notify) {
        return login(googleTokenVerifier.verify(idToken), agreeTerms, notify);
    }

    @Transactional
    public AuthResponse login(GoogleUser user, boolean agreeTerms) {
        return login(user, agreeTerms, null);
    }

    /** notify: 가입할 때 고른 알림 수신 동의. null 이면 켠 채로 가입한다 */
    @Transactional
    public AuthResponse login(GoogleUser user, boolean agreeTerms, Boolean notify) {
        if (user.email() == null || user.email().isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "EMAIL_NOT_VERIFIED", "이메일이 있는 구글 계정으로 로그인해 주세요.");
        }
        boolean admin = properties.auth().isAdminEmail(user.email());
        Member member = memberRepository.findByGoogleSub(user.sub()).orElse(null);
        if (member == null) {
            if (!agreeTerms) {
                return AuthResponse.signupRequired(user);
            }
            if (memberRepository.findByEmail(user.email()).isPresent()) {
                throw new ApiException(HttpStatus.CONFLICT, "EMAIL_IN_USE", "이미 다른 계정으로 가입한 이메일이에요.");
            }
            member = memberRepository.save(Member.join(user.sub(), user.name(), user.email(), admin, notify == null || notify));
            conditionRepository.save(MoveCondition.defaults(member.getId()));
        } else {
            member.refreshProfile(user.name(), user.email(), admin);
        }
        MeResponse me = MeResponse.of(member, memberService.condition(member.getId()));
        return AuthResponse.loggedIn(tokenService.issue(member), me);
    }
}
