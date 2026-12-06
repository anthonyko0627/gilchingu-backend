package com.gilchingu.saved;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gilchingu.address.AddressService;
import com.gilchingu.address.NormalizedAddress;
import com.gilchingu.common.ApiException;
import com.gilchingu.member.ConditionDto;
import com.gilchingu.member.FontSize;
import com.gilchingu.member.MemberService;
import com.gilchingu.member.Mobility;
import com.gilchingu.member.SettingsRequest;
import com.gilchingu.saved.SavedDtos.AddRecentRequest;
import com.gilchingu.saved.SavedDtos.SavePlaceRequest;
import com.gilchingu.saved.SavedDtos.SaveRouteRequest;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

/**
 * 로그인하기 전에 이 기기(localStorage)에 쌓은 데이터를 계정으로 옮긴다.
 * 이미 있는 장소(같은 도로명주소)와 주소를 못 찾은 장소는 건너뛰고, 건너뛴 수를 알려준다.
 */
@Service
public class ImportService {

    private final SavedPlaceRepository placeRepository;
    private final SavedRouteRepository routeRepository;
    private final RecentRouteRepository recentRepository;
    private final AddressService addressService;
    private final SavedService savedService;
    private final MemberService memberService;

    public ImportService(SavedPlaceRepository placeRepository, SavedRouteRepository routeRepository,
                         RecentRouteRepository recentRepository, AddressService addressService,
                         SavedService savedService, MemberService memberService) {
        this.placeRepository = placeRepository;
        this.routeRepository = routeRepository;
        this.recentRepository = recentRepository;
        this.addressService = addressService;
        this.savedService = savedService;
        this.memberService = memberService;
    }

    @Transactional
    public ImportResult importDeviceData(Long memberId, ImportRequest req) {
        memberService.get(memberId);
        if (req.condition() != null) {
            memberService.saveCondition(memberId, req.condition());
        }
        if (req.mobility() != null || req.settings() != null) {
            memberService.changeSettings(memberId, new SettingsRequest(
                    req.settings() == null ? null : req.settings().fontSize(),
                    req.settings() == null ? null : req.settings().notifyOn(),
                    req.mobility()));
        }

        int placesAdded = 0;
        int placesSkipped = 0;
        for (SavePlaceRequest p : nullSafe(req.savedPlaces())) {
            NormalizedAddress addr;
            try {
                addr = addressService.normalize(p.name(), SavedService.firstNonBlank(p.roadAddress(), p.address()),
                        p.lat(), p.lng());
            } catch (ApiException e) {
                placesSkipped++;
                continue;
            }
            String road = cut(addr.roadAddress(), 200);
            if (placeRepository.existsByMemberIdAndRoadAddress(memberId, road)) {
                placesSkipped++;
                continue;
            }
            String alias = cut(SavedService.firstNonBlank(p.alias(), p.name(), road), 30);
            placeRepository.save(SavedPlace.of(memberId, alias, cut(p.name(), 100), road, addr.lat(), addr.lng()));
            placesAdded++;
        }

        // 기기 목록은 최신이 앞에 있다 → 오래된 것부터 넣어야 순서가 유지된다
        List<SaveRouteRequest> routes = new ArrayList<>(nullSafe(req.savedRoutes()));
        Collections.reverse(routes);
        for (SaveRouteRequest r : routes) {
            savedService.saveRoute(memberId, r);
        }

        List<AddRecentRequest> recents = new ArrayList<>(nullSafe(req.recentRoutes()));
        Collections.reverse(recents);
        for (AddRecentRequest r : recents) {
            savedService.addRecent(memberId, r);
        }
        recentRepository.flush();
        routeRepository.flush();
        return new ImportResult(placesAdded, placesSkipped, routes.size(), recents.size());
    }

    private static <T> List<T> nullSafe(List<T> list) {
        return list == null ? List.of() : list;
    }

    private static String cut(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() > max ? value.substring(0, max) : value;
    }

    public record ImportRequest(
            @Valid ConditionDto condition,
            Mobility mobility,
            Settings settings,
            @Size(max = 200) List<@Valid SavePlaceRequest> savedPlaces,
            @Size(max = 200) List<@Valid SaveRouteRequest> savedRoutes,
            @Size(max = 20) List<@Valid AddRecentRequest> recentRoutes
    ) {
        public record Settings(FontSize fontSize, @JsonProperty("notify") Boolean notifyOn) {
        }
    }

    public record ImportResult(int placesAdded, int placesSkipped, int routesAdded, int recentRoutesAdded) {
    }
}
