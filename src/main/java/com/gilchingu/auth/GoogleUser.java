package com.gilchingu.auth;

/** 구글 ID 토큰에서 꺼낸 사용자 정보 */
public record GoogleUser(String sub, String email, String name) {
}
