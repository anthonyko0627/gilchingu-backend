package com.gilchingu.saved;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.gilchingu.auth.LoginMember;
import com.gilchingu.saved.SavedDtos.AddRecentRequest;
import com.gilchingu.saved.SavedDtos.PlaceResponse;
import com.gilchingu.saved.SavedDtos.RecentResponse;
import com.gilchingu.saved.SavedDtos.RenamePlaceRequest;
import com.gilchingu.saved.SavedDtos.RenameRouteRequest;
import com.gilchingu.saved.SavedDtos.RouteResponse;
import com.gilchingu.saved.SavedDtos.SavePlaceRequest;
import com.gilchingu.saved.SavedDtos.SaveRouteRequest;

import jakarta.validation.Valid;

/** 내 저장 장소 · 저장 경로 · 최근 경로 (로그인 필요) */
@RestController
@RequestMapping("/api/me")
public class SavedController {

    private final SavedService savedService;

    public SavedController(SavedService savedService) {
        this.savedService = savedService;
    }

    @GetMapping("/places")
    public List<PlaceResponse> places(@AuthenticationPrincipal Jwt jwt) {
        return savedService.places(LoginMember.id(jwt));
    }

    @PostMapping("/places")
    @ResponseStatus(HttpStatus.CREATED)
    public PlaceResponse savePlace(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SavePlaceRequest request) {
        return savedService.savePlace(LoginMember.id(jwt), request);
    }

    @PatchMapping("/places/{id}")
    public PlaceResponse renamePlace(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                     @Valid @RequestBody RenamePlaceRequest request) {
        return savedService.renamePlace(LoginMember.id(jwt), id, request.alias());
    }

    @DeleteMapping("/places/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePlace(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        savedService.deletePlace(LoginMember.id(jwt), id);
    }

    @GetMapping("/routes")
    public List<RouteResponse> routes(@AuthenticationPrincipal Jwt jwt) {
        return savedService.routes(LoginMember.id(jwt));
    }

    @PostMapping("/routes")
    @ResponseStatus(HttpStatus.CREATED)
    public RouteResponse saveRoute(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SaveRouteRequest request) {
        return savedService.saveRoute(LoginMember.id(jwt), request);
    }

    @PatchMapping("/routes/{id}")
    public RouteResponse renameRoute(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                     @Valid @RequestBody RenameRouteRequest request) {
        return savedService.renameRoute(LoginMember.id(jwt), id, request.name());
    }

    @DeleteMapping("/routes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteRoute(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        savedService.deleteRoute(LoginMember.id(jwt), id);
    }

    @GetMapping("/recent-routes")
    public List<RecentResponse> recentRoutes(@AuthenticationPrincipal Jwt jwt) {
        return savedService.recentRoutes(LoginMember.id(jwt));
    }

    @PostMapping("/recent-routes")
    public RecentResponse addRecent(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AddRecentRequest request) {
        return savedService.addRecent(LoginMember.id(jwt), request);
    }

    @DeleteMapping("/recent-routes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteRecent(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        savedService.deleteRecent(LoginMember.id(jwt), id);
    }

    @DeleteMapping("/recent-routes")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clearRecent(@AuthenticationPrincipal Jwt jwt) {
        savedService.clearRecent(LoginMember.id(jwt));
    }
}
