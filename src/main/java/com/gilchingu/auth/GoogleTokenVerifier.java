package com.gilchingu.auth;

/** 프론트엔드가 구글 로그인으로 받은 ID 토큰이 진짜인지 확인한다. */
public interface GoogleTokenVerifier {

    GoogleUser verify(String idToken);
}
