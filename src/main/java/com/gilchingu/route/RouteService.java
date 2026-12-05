package com.gilchingu.route;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.gilchingu.common.ApiException;
import com.gilchingu.config.GilchinguProperties;
import com.gilchingu.route.RouteSearchResponse.Route;
import com.gilchingu.route.elevation.OpenMeteoElevationClient;
import com.gilchingu.route.tmap.TmapPedestrianClient;
import com.gilchingu.route.tmap.TmapRoute;
import com.gilchingu.slope.SlopeClassifier;
import com.gilchingu.slope.SlopeClassifier.Classifier;

/**
 * 경로 검색 흐름
 * 1. 지원 지역(안양시) 안인지 확인
 * 2. T맵에서 후보 경로를 받는다 (추천 / 계단 제외 / 최단)
 * 3. 경로 위 고도를 재서 구간별 경사 단계를 계산한다
 * 4. 이동 조건에 맞는지 판단하고, 조건에 맞는 가장 짧은 길을 추천한다
 */
@Service
public class RouteService {

    private final GilchinguProperties properties;
    private final TmapPedestrianClient tmapClient;
    private final OpenMeteoElevationClient elevationClient;
    private final SlopeClassifier slopeClassifier;

    public RouteService(GilchinguProperties properties, TmapPedestrianClient tmapClient,
                        OpenMeteoElevationClient elevationClient, SlopeClassifier slopeClassifier) {
        this.properties = properties;
        this.tmapClient = tmapClient;
        this.elevationClient = elevationClient;
        this.slopeClassifier = slopeClassifier;
    }

    public RouteSearchResponse search(RouteRequest request) {
        LatLng origin = request.origin().toLatLng();
        LatLng destination = request.destination().toLatLng();
        GilchinguProperties.ServiceArea area = properties.serviceArea();
        if (!area.contains(origin.lat(), origin.lng()) || !area.contains(destination.lat(), destination.lng())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "OUT_OF_SERVICE_AREA",
                    "지금은 경기도 안양시 안에서만 길을 찾을 수 있어요.");
        }

        RouteRequest.Condition condition = request.conditionOrDefault();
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

        Classifier classifier = slopeClassifier.load();
        int interval = properties.elevation().sampleIntervalM();
        List<Route> routes = new ArrayList<>();
        int index = 0;
        for (TmapRoute r : unique.values()) {
            routes.add(toRoute("r" + (++index), r, classifier, interval, condition));
        }
        return pickRecommended(routes);
    }

    private Route toRoute(String id, TmapRoute r, Classifier classifier, int interval, RouteRequest.Condition c) {
        List<LatLng> samples = GeoUtils.resample(r.path(), interval);
        List<Double> elevations = elevationClient.elevations(samples);
        SlopeAnalyzer.Result slope = SlopeAnalyzer.analyze(samples, elevations, classifier);

        List<String> warnings = new ArrayList<>();
        boolean slopeOk = slope.maxLevel() <= c.maxSlopeLevelOrDefault();
        boolean stairsOk = !c.avoidStairsOrDefault() || r.stairsCount() == 0;
        if (!slopeOk) {
            warnings.add(slope.maxLevel() + "단계 경사 포함 · 내 조건(" + c.maxSlopeLevelOrDefault() + "단계) 초과");
        }
        if (r.stairsCount() > 0) {
            warnings.add("계단 " + r.stairsCount() + "곳 포함");
        }
        List<double[]> path = r.path().stream().map(p -> new double[] {p.lat(), p.lng()}).toList();
        return new Route(id, "", false, slopeOk && stairsOk, r.totalDistanceM(),
                (int) Math.ceil(r.totalTimeSec() / 60.0), slope.maxLevel(), r.stairsCount(),
                warnings, slope.sections(), path, r.steps());
    }

    /** 조건에 맞는 길 중 가장 짧은 길을 추천하고, 전체에서 가장 짧은 길도 따로 표시한다. */
    static RouteSearchResponse pickRecommended(List<Route> routes) {
        Route best = routes.stream().filter(Route::meetsCondition)
                .min(Comparator.comparingInt(Route::distanceM)).orElse(null);
        Route shortest = routes.stream().min(Comparator.comparingInt(Route::distanceM)).orElseThrow();

        List<Route> result = new ArrayList<>();
        if (best != null) {
            result.add(withLabel(best, "조건에 맞는 길", true));
        }
        if (best == null || !shortest.id().equals(best.id())) {
            result.add(withLabel(shortest, "가장 짧은 길", false));
        }
        for (Route r : routes) {
            boolean added = result.stream().anyMatch(x -> x.id().equals(r.id()));
            if (!added) {
                result.add(withLabel(r, r.meetsCondition() ? "다른 길" : "다른 길 (조건 초과)", false));
            }
        }
        return new RouteSearchResponse(best == null, result);
    }

    private static Route withLabel(Route r, String label, boolean recommended) {
        return new Route(r.id(), label, recommended, r.meetsCondition(), r.distanceM(), r.durationMin(),
                r.maxSlopeLevel(), r.stairsCount(), r.warnings(), r.sections(), r.path(), r.steps());
    }
}
