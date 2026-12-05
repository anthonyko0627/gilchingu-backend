package com.gilchingu.route;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/routes")
public class RouteController {

    private final RouteService routeService;

    public RouteController(RouteService routeService) {
        this.routeService = routeService;
    }

    /** 이동 조건에 맞는 경로 검색 */
    @PostMapping
    public RouteSearchResponse search(@Valid @RequestBody RouteRequest request) {
        return routeService.search(request);
    }
}
