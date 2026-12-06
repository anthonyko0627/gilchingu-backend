package com.gilchingu.route;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.gilchingu.auth.LoginMember;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/routes")
public class RouteController {

    private final RouteService routeService;

    public RouteController(RouteService routeService) {
        this.routeService = routeService;
    }

    /**
     * 이동 조건에 맞는 경로 검색 (로그인 없이 쓸 수 있다).
     * 로그인한 회원이 condition 을 안 보내면 저장해 둔 이동 조건을 쓴다.
     */
    @PostMapping
    public RouteSearchResponse search(@Valid @RequestBody RouteRequest request, Authentication authentication) {
        return routeService.search(request, LoginMember.idOrNull(authentication));
    }
}
