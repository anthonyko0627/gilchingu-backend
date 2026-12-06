package com.gilchingu.auth;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * 개발용 로그인: 구글 없이 이메일만으로 로그인 (약관 동의한 것으로 본다).
 * DEV_LOGIN=true 일 때만 생긴다. 운영 서버에서는 절대 켜지 않는다.
 */
@RestController
@RequestMapping("/api/auth")
@ConditionalOnProperty(prefix = "gilchingu.auth", name = "dev-login", havingValue = "true")
public class DevAuthController {

    private final AuthService authService;

    public DevAuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/dev-login")
    public AuthResponse devLogin(@Valid @RequestBody DevLoginRequest request) {
        return authService.login(new GoogleUser("dev:" + request.email(), request.email(),
                request.name() == null ? request.email() : request.name()), true);
    }

    public record DevLoginRequest(@NotBlank @Email String email, String name) {
    }
}
