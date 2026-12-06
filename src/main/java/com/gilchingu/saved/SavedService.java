package com.gilchingu.saved;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gilchingu.address.AddressService;
import com.gilchingu.address.NormalizedAddress;
import com.gilchingu.common.ApiException;
import com.gilchingu.member.MemberService;
import com.gilchingu.saved.SavedDtos.AddRecentRequest;
import com.gilchingu.saved.SavedDtos.EndpointDto;
import com.gilchingu.saved.SavedDtos.PlaceResponse;
import com.gilchingu.saved.SavedDtos.RecentResponse;
import com.gilchingu.saved.SavedDtos.RouteResponse;
import com.gilchingu.saved.SavedDtos.SavePlaceRequest;
import com.gilchingu.saved.SavedDtos.SaveRouteRequest;

/** 저장 장소 · 저장 경로 · 최근 경로 */
@Service
public class SavedService {

    /** 최근 경로는 회원별 20개까지 (명세) */
    public static final int RECENT_MAX = 20;

    private final SavedPlaceRepository placeRepository;
    private final SavedRouteRepository routeRepository;
    private final RecentRouteRepository recentRepository;
    private final AddressService addressService;
    private final MemberService memberService;

    public SavedService(SavedPlaceRepository placeRepository, SavedRouteRepository routeRepository,
                        RecentRouteRepository recentRepository, AddressService addressService,
                        MemberService memberService) {
        this.placeRepository = placeRepository;
        this.routeRepository = routeRepository;
        this.recentRepository = recentRepository;
        this.addressService = addressService;
        this.memberService = memberService;
    }

    // ---------- 저장 장소 ----------

    public List<PlaceResponse> places(Long memberId) {
        return placeRepository.findByMemberIdOrderByCreatedAtDesc(memberId).stream().map(PlaceResponse::from).toList();
    }

    /** 주소·좌표는 행안부 API 값으로 바꿔서 저장한다. 같은 도로명주소는 한 번만. */
    @Transactional
    public PlaceResponse savePlace(Long memberId, SavePlaceRequest req) {
        memberService.requireMember(memberId);
        NormalizedAddress addr = addressService.normalize(req.name(), firstNonBlank(req.roadAddress(), req.address()),
                req.lat(), req.lng());
        String roadAddress = cut(addr.roadAddress(), 200);
        if (placeRepository.existsByMemberIdAndRoadAddress(memberId, roadAddress)) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_PLACE", "이미 저장한 장소예요.");
        }
        SavedPlace saved = placeRepository.save(toPlace(memberId, req, addr));
        return PlaceResponse.from(saved);
    }

    /**
     * 행안부 값이면 장소명은 행안부 건물명만 남긴다 (카카오 장소명은 저장 불가). 별칭은 사용자가 정한 값.
     */
    static SavedPlace toPlace(Long memberId, SavePlaceRequest req, NormalizedAddress addr) {
        String roadAddress = cut(addr.roadAddress(), 200);
        String placeName = addr.fromJuso() ? addr.buildingName() : req.name();
        String alias = cut(firstNonBlank(req.alias(), placeName, roadAddress), 30);
        return SavedPlace.of(memberId, alias, cut(placeName, 100), roadAddress, addr.lat(), addr.lng());
    }

    @Transactional
    public PlaceResponse renamePlace(Long memberId, Long placeId, String alias) {
        SavedPlace place = placeRepository.findByIdAndMemberId(placeId, memberId).orElseThrow(SavedService::notFound);
        place.rename(alias.trim());
        return PlaceResponse.from(place);
    }

    @Transactional
    public void deletePlace(Long memberId, Long placeId) {
        placeRepository.delete(placeRepository.findByIdAndMemberId(placeId, memberId).orElseThrow(SavedService::notFound));
    }

    // ---------- 저장 경로 ----------

    public List<RouteResponse> routes(Long memberId) {
        return routeRepository.findByMemberIdOrderByCreatedAtDesc(memberId).stream().map(RouteResponse::from).toList();
    }

    @Transactional
    public RouteResponse saveRoute(Long memberId, SaveRouteRequest req) {
        memberService.requireMember(memberId);
        Endpoint origin = endpoint(req.origin());
        Endpoint destination = endpoint(req.destination());
        String name = cut(firstNonBlank(req.name(), label(origin) + " → " + label(destination)), 30);
        SavedRoute saved = routeRepository.save(SavedRoute.of(memberId, name, origin, destination,
                req.maxSlopeLevel(), req.distanceM(), req.durationMin()));
        return RouteResponse.from(saved);
    }

    @Transactional
    public RouteResponse renameRoute(Long memberId, Long routeId, String name) {
        SavedRoute route = routeRepository.findByIdAndMemberId(routeId, memberId).orElseThrow(SavedService::notFound);
        route.rename(name.trim());
        return RouteResponse.from(route);
    }

    @Transactional
    public void deleteRoute(Long memberId, Long routeId) {
        routeRepository.delete(routeRepository.findByIdAndMemberId(routeId, memberId).orElseThrow(SavedService::notFound));
    }

    // ---------- 최근 경로 ----------

    public List<RecentResponse> recentRoutes(Long memberId) {
        return recentRepository.findByMemberIdOrderBySearchedAtDescIdDesc(memberId).stream()
                .limit(RECENT_MAX).map(RecentResponse::from).toList();
    }

    /** 같은 출발·도착이면 맨 위로 올리고, 20개를 넘으면 오래된 것부터 지운다. */
    @Transactional
    public RecentResponse addRecent(Long memberId, AddRecentRequest req) {
        memberService.requireMember(memberId);
        Endpoint origin = endpoint(req.origin());
        Endpoint destination = endpoint(req.destination());
        List<RecentRoute> existing = recentRepository.findByMemberIdOrderBySearchedAtDescIdDesc(memberId);
        RecentRoute same = existing.stream().filter(r -> r.sameAs(origin, destination)).findFirst().orElse(null);
        RecentRoute result;
        if (same != null) {
            same.searchedAgain(origin, destination);
            result = same;
        } else {
            result = recentRepository.save(RecentRoute.of(memberId, origin, destination));
            // 새로 넣었으니 기존 목록의 앞쪽 19개만 남긴다
            if (existing.size() >= RECENT_MAX) {
                recentRepository.deleteAll(existing.subList(RECENT_MAX - 1, existing.size()));
            }
        }
        return RecentResponse.from(result);
    }

    @Transactional
    public void deleteRecent(Long memberId, Long recentId) {
        recentRepository.delete(recentRepository.findByIdAndMemberId(recentId, memberId).orElseThrow(SavedService::notFound));
    }

    @Transactional
    public void clearRecent(Long memberId) {
        recentRepository.deleteAllByMemberId(memberId);
    }

    // ---------- 도우미 ----------

    /**
     * 출발지·도착지를 행안부 도로명주소·출입구 좌표·건물명으로 바꾼다 (카카오 검색 결과는 저장 불가).
     * 주소가 없는 곳(현재 위치 등 기기·사용자 값)은 그대로, 행안부에서 못 찾으면 좌표만 남긴다.
     * 행안부 키가 없으면(개발 중) 받은 값을 그대로 쓴다.
     */
    Endpoint endpoint(EndpointDto d) {
        if (!addressService.configured() || d.roadAddress() == null || d.roadAddress().isBlank()) {
            return d.toEntity();
        }
        return addressService.lookupEndpoint(d.roadAddress())
                .map(n -> new Endpoint(cut(n.buildingName(), 100), cut(n.roadAddress(), 200), n.lat(), n.lng()))
                .orElseGet(() -> new Endpoint(null, null, d.lat(), d.lng()));
    }

    private static String label(Endpoint e) {
        return e.getName() == null || e.getName().isBlank() ? e.getAddress() : e.getName();
    }

    static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v.trim();
            }
        }
        return null;
    }

    private static String cut(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() > max ? value.substring(0, max) : value;
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "찾는 항목이 없어요. 이미 지웠을 수 있어요.");
    }
}
