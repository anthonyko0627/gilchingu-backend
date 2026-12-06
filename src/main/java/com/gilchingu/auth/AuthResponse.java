package com.gilchingu.auth;

import com.gilchingu.member.MeResponse;

/**
 * 로그인 결과.
 * signupRequired 가 true 면 처음 온 사람이라 약관 동의가 필요하다 → 화면에서 동의를 받고 agreeTerms=true 로 다시 보낸다.
 * 이때 accessToken·member 는 null 이고 profile 에 구글 이름·이메일이 들어 있다.
 */
public record AuthResponse(
        boolean signupRequired,
        String accessToken,
        Long expiresIn,
        MeResponse member,
        Profile profile
) {
    public record Profile(String name, String email) {
    }

    public static AuthResponse signupRequired(GoogleUser user) {
        return new AuthResponse(true, null, null, null, new Profile(user.name(), user.email()));
    }

    public static AuthResponse loggedIn(TokenService.IssuedToken token, MeResponse member) {
        return new AuthResponse(false, token.accessToken(), token.expiresIn(), member, null);
    }
}
