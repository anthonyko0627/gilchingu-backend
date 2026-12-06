package com.gilchingu.auth;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import com.gilchingu.common.ApiException;

/** 토큰에서 회원번호를 꺼낸다. */
public final class LoginMember {

    private LoginMember() {
    }

    public static Long id(Jwt jwt) {
        if (jwt == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "LOGIN_REQUIRED", "로그인이 필요해요.");
        }
        return Long.valueOf(jwt.getSubject());
    }

    /** 로그인하지 않아도 되는 주소에서: 로그인했으면 회원번호, 아니면 null */
    public static Long idOrNull(Authentication authentication) {
        if (authentication instanceof JwtAuthenticationToken token) {
            return Long.valueOf(token.getToken().getSubject());
        }
        return null;
    }
}
