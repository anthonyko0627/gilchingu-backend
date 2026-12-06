package com.gilchingu.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import com.gilchingu.config.GilchinguProperties;
import com.gilchingu.member.Member;

/** 로그인한 회원에게 우리 서버 토큰을 준다. 토큰 sub = 회원번호, roles = [MEMBER] 또는 [MEMBER, ADMIN] */
@Service
public class TokenService {

    public static final String ISSUER = "gilchingu";

    private final JwtEncoder encoder;
    private final Duration validity;

    public TokenService(JwtEncoder encoder, GilchinguProperties properties) {
        this.encoder = encoder;
        this.validity = Duration.ofDays(Math.max(1, properties.auth().tokenValidDays()));
    }

    public IssuedToken issue(Member member) {
        Instant now = Instant.now();
        List<String> roles = member.isAdmin() ? List.of(Member.ROLE_MEMBER, Member.ROLE_ADMIN) : List.of(Member.ROLE_MEMBER);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(String.valueOf(member.getId()))
                .issuedAt(now)
                .expiresAt(now.plus(validity))
                .claim("roles", roles)
                .build();
        String token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
        return new IssuedToken(token, validity.toSeconds());
    }

    public record IssuedToken(String accessToken, long expiresIn) {
    }
}
