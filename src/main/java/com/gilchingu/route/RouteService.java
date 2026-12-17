package com.gilchingu.route;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.gilchingu.barrier.BarrierService;
import com.gilchingu.barrier.Footbridges;
import com.gilchingu.common.ApiException;
import com.gilchingu.config.GilchinguProperties;
import com.gilchingu.member.ConditionDto;
import com.gilchingu.member.MemberService;
import com.gilchingu.route.RouteBarrierAnalyzer.BarrierPoint;
import com.gilchingu.route.RouteSearchResponse.Route;
import com.gilchingu.route.SlopeAnalyzer.VerifiedPoint;
import com.gilchingu.route.elevation.ElevationService;
import com.gilchingu.route.tmap.TmapPedestrianClient;
import com.gilchingu.route.tmap.TmapRoute;
import com.gilchingu.slope.SlopeClassifier;
import com.gilchingu.slope.SlopeClassifier.Classifier;
import com.gilchingu.slope.VerifiedSlopeRepository;
import com.gilchingu.common.Decimals;

/**
 * 경로 검색 흐름
 * 1. 지원 지역(안양시) 안인지 확인
 * 2. T맵에서 후보 경로를 받는다 (추천 / 계단 제외 / 최단)
 * 3. 경로 위 고도를 재서 구간별 경사 단계를 계산한다 (확인된 경사 지점은 그 값을 쓴다)
 * 4. 경로 위 이동장벽(계단·단차·공사·엘리베이터)을 찾는다
 * 5. 이동 조건에 맞는지 판단하고, 조건에 맞는 길 중 (거리 + 벌점)이 가장 작은 길을 추천한다
 */
@Service
public class RouteService {

    /** 경로 주변 장벽·확인된 경사를 DB에서 꺼낼 때 경로 사각형을 넓히는 여유(m) */
    private static final double LOOKUP_MARGIN_M = 60;
    /**
     * 직선거리가 이보다 가까우면 길을 찾지 않는다(m).
     * T맵은 몇 m 안이면 거절하고, 10~20m 면 건물을 빙 도는 170m 짜리 길을 준다.
     */
    private static final double TOO_CLOSE_M = 20;

    private final GilchinguProperties properties;
    private final TmapPedestrianClient tmapClient;
    private final ElevationService elevationClient;
    private final SlopeClassifier slopeClassifier;
    private final BarrierService barrierService;
    private final VerifiedSlopeRepository verifiedSlopeRepository;
    private final MemberService memberService;
    private final com.gilchingu.area.ServiceRegion region;
    private final Footbridges footbridges;

    public RouteService(GilchinguProperties properties, TmapPedestrianClient tmapClient,
                        ElevationService elevationClient, SlopeClassifier slopeClassifier,
                        BarrierService barrierService, VerifiedSlopeRepository verifiedSlopeRepository,
                        MemberService memberService, com.gilchingu.area.ServiceRegion region,
                        Footbridges footbridges) {
        this.footbridges = footbridges;
        this.region = region;
        this.properties = properties;
        this.tmapClient = tmapClient;
        this.elevationClient = elevationClient;
        this.slopeClassifier = slopeClassifier;
        this.barrierService = barrierService;
        this.verifiedSlopeRepository = verifiedSlopeRepository;
        this.memberService = memberService;
    }

    /**
     * @param memberId 로그인했으면 회원번호. 요청에 이동 조건이 없으면 저장해 둔 조건을 쓴다.
     */
    public RouteSearchResponse search(RouteRequest request, Long memberId) {
        LatLng origin = request.origin().toLatLng();
        LatLng destination = request.destination().toLatLng();
        if (!region.contains(origin) || !region.contains(destination)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "OUT_OF_SERVICE_AREA",
                    "지금은 경기도 안양시 안에서만 길을 찾을 수 있어요.");
        }
        if (GeoUtils.distanceM(origin, destination) < TOO_CLOSE_M) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "TOO_CLOSE",
                    "출발지와 도착지가 너무 가까워요. 바로 근처예요.");
        }

        RouteRequest.Condition condition = resolveCondition(request, memberId);
        List<String> options = new ArrayList<>();
        options.add(TmapPedestrianClient.OPTION_RECOMMEND);
        if (condition.avoidStairsOrDefault()) {
            options.add(TmapPedestrianClient.OPTION_NO_STAIRS);
        }
        options.add(TmapPedestrianClient.OPTION_SHORTEST);

        // 같은 경로가 여러 옵션에서 나오면 하나만 남긴다
        Map<String, TmapRoute> unique = new LinkedHashMap<>();
        for (String option : options) {
            TmapRoute r = tmapClient.route(origin, request.origin().name(), destination,
                    request.destination().name(), option);
            if (!r.path().isEmpty()) {
                unique.putIfAbsent(r.totalDistanceM() + ":" + r.path().size(), r);
            }
        }
        if (unique.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ROUTE_NOT_FOUND", "갈 수 있는 길을 찾지 못했어요.");
        }

        // 후보 경로 전체를 감싸는 범위의 장벽·확인된 경사를 한 번에 꺼낸다
        List<LatLng> allPoints = unique.values().stream().flatMap(r -> r.path().stream()).toList();
        double[] box = GeoUtils.boundingBox(allPoints, LOOKUP_MARGIN_M);
        List<BarrierPoint> barriers = barrierService.inBox(box[0], box[1], box[2], box[3]).stream()
                .map(b -> {
                    double[] line = b.line();
                    return new BarrierPoint(b.getId(), b.barrierType(), b.getPlaceName(), new LatLng(b.lat(), b.lng()),
                            Boolean.TRUE.equals(b.getAvailable()), b.getDetail(), b.getSource(),
                            line == null ? null : new LatLng(line[0], line[1]),
                            line == null ? null : new LatLng(line[2], line[3]));
                })
                .toList();
        List<VerifiedPoint> verified = verifiedSlopeRepository.findByLatitudeBetweenAndLongitudeBetween(
                        Decimals.coord(box[0]), Decimals.coord(box[1]), Decimals.coord(box[2]), Decimals.coord(box[3]))
                .stream().map(v -> new VerifiedPoint(new LatLng(v.lat(), v.lng()), v.getSlopePercent().doubleValue()))
                .toList();

        Classifier classifier = slopeClassifier.load();
        List<Route> routes = new ArrayList<>();
        int index = 0;
        for (TmapRoute r : unique.values()) {
            routes.add(toRoute("r" + (++index), r, classifier, condition, barriers, verified));
        }
        return pickRecommended(routes);
    }

    private RouteRequest.Condition resolveCondition(RouteRequest request, Long memberId) {
        if (request.condition() != null || memberId == null) {
            return request.conditionOrDefault();
        }
        ConditionDto saved = ConditionDto.from(memberService.condition(memberId));
        return new RouteRequest.Condition(saved.maxSlopeLevel(), saved.avoidStairs(), saved.avoidCurb(),
                saved.preferElevator());
    }

    private Route toRoute(String id, TmapRoute r, Classifier classifier, RouteRequest.Condition c,
                          List<BarrierPoint> barriers, List<VerifiedPoint> verified) {
        GilchinguProperties.Barrier barrierConfig = properties.barrier();
        int interval = properties.elevation().sampleIntervalM();
        List<LatLng> samples = GeoUtils.resample(r.path(), interval);
        // 다리·지하보도 위에서는 땅 높이 대신 앞뒤를 곧게 잇는다
        double[] along = GeoUtils.resampledDistances(samples.size(), interval, GeoUtils.length(r.path()));
        List<Double> elevations = StructureLeveler.level(elevationClient.elevations(samples), along, r.structures());
        SlopeAnalyzer.Result slope = SlopeAnalyzer.analyze(samples, along, elevations,
                properties.elevation().slopeWindowM(), classifier, c.maxSlopeLevelOrDefault(), verified,
                barrierConfig.nearRouteM());
        RouteBarrierAnalyzer.Result found = RouteBarrierAnalyzer.analyze(r, barriers,
                new RouteBarrierAnalyzer.Condition(c.avoidStairsOrDefault(), c.avoidCurbOrDefault(),
                        c.preferElevatorOrDefault()),
                barrierConfig.nearRouteM(), barrierConfig.elevatorSearchM(), footbridges.all());

        List<String> warnings = new ArrayList<>();
        boolean slopeOk = slope.maxLevel() <= c.maxSlopeLevelOrDefault();
        if (!slopeOk) {
            warnings.add(slope.maxLevel() + "단계 경사 포함 · 내 조건(" + c.maxSlopeLevelOrDefault() + "단계) 초과");
        }
        warnings.addAll(found.warnings());
        List<double[]> path = r.path().stream().map(p -> new double[] {p.lat(), p.lng()}).toList();
        return new Route(id, "", false, slopeOk && !found.violatesCondition(), r.totalDistanceM(),
                (int) Math.ceil(r.totalTimeSec() / 60.0), slope.maxLevel(), found.stairsCount(), found.curbCount(),
                warnings, slope.sections(), path, r.steps(), found.barriers(), found.penaltyM());
    }

    /**
     * 조건에 맞는 길 중 (거리 + 벌점)이 가장 작은 길을 추천하고, 전체에서 가장 짧은 길도 따로 표시한다.
     * 벌점: "엘리베이터 우선"일 때 쓸 수 있는 엘리베이터가 없는 육교·지하보도
     */
    static RouteSearchResponse pickRecommended(List<Route> routes) {
        Route best = routes.stream().filter(Route::meetsCondition)
                .min(Comparator.comparingInt((Route r) -> r.distanceM() + r.penaltyM())
                        .thenComparingInt(Route::distanceM))
                .orElse(null);
        Route shortest = routes.stream().min(Comparator.comparingInt(Route::distanceM)).orElseThrow();

        List<Route> result = new ArrayList<>();
        if (best != null) {
            result.add(best.withLabel("조건에 맞는 길", true));
        }
        if (best == null || !shortest.id().equals(best.id())) {
            result.add(shortest.withLabel("가장 짧은 길", false));
        }
        for (Route r : routes) {
            boolean added = result.stream().anyMatch(x -> x.id().equals(r.id()));
            if (!added) {
                result.add(r.withLabel(r.meetsCondition() ? "다른 길" : "다른 길 (조건 초과)", false));
            }
        }
        return new RouteSearchResponse(best == null, result);
    }
}
