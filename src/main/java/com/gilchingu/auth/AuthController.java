package com.gilchingu.auth;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /**
     * 구글 로그인. 프론트엔드가 구글 로그인 버튼(Google Identity Services)으로 받은 ID 토큰(credential)을 보낸다.
     * 처음 온 사람은 signupRequired=true 를 받고, 약관 동의 후 agreeTerms=true 로 다시 보낸다.
     */
    @PostMapping("/google")
    public AuthResponse google(@Valid @RequestBody GoogleLoginRequest request) {
        return authService.loginWithGoogle(request.idToken(), Boolean.TRUE.equals(request.agreeTerms()));
    }

    public record GoogleLoginRequest(@NotBlank String idToken, Boolean agreeTerms) {
    }
}
