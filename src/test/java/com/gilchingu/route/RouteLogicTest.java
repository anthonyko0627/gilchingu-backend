package com.gilchingu.route;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gilchingu.route.RouteSearchResponse.Route;
import com.gilchingu.route.tmap.TmapPedestrianClient;
import com.gilchingu.route.tmap.TmapRoute;
import com.gilchingu.slope.SlopeClassifier.Classifier;
import com.gilchingu.slope.SlopeRange;

/** 외부 API·DB 없이 경로 계산 규칙만 확인하는 테스트 */
class RouteLogicTest {

    private final Classifier classifier = new Classifier(List.of(
            new SlopeRange(1, 0, 2.0), new SlopeRange(2, 2, 5.0), new SlopeRange(3, 5, 8.33),
            new SlopeRange(4, 8.33, 12.0), new SlopeRange(5, 12, null)));

    private final LatLng start = new LatLng(37.39, 126.95);
    private final LatLng end = new LatLng(37.39 + 1000 / 111195.0, 126.95); // 북쪽으로 약 1km

    @Test
    void 경로를_25m_간격으로_다시_찍는다() {
        List<LatLng> points = GeoUtils.resample(List.of(start, end), 25);
        assertEquals(41, points.size());
        assertEquals(25, GeoUtils.distanceM(points.get(1), points.get(2)), 0.1);
    }

    @Test
    void 경사도를_단계로_나눈다() {
        assertEquals(1, classifier.classify(1.9));
        assertEquals(2, classifier.classify(-3)); // 내리막도 같은 기준
        assertEquals(4, classifier.classify(8.33));
        assertEquals(5, classifier.classify(30));
    }

    @Test
    void 같은_단계끼리_구간을_묶는다() {
        List<LatLng> points = GeoUtils.resample(List.of(start, end), 25);
        List<Double> elevations = new ArrayList<>();
        double h = 10;
        elevations.add(h);
        for (int i = 1; i < points.size(); i++) {
            if (i > 10 && i <= 14) {
                h += 2.5; // 25m 가는 동안 2.5m 오르막 = 10%
            }
            elevations.add(h);
        }
        SlopeAnalyzer.Result result = analyze(points, 1000, elevations, 25, 3);
        assertEquals(4, result.maxLevel());
        assertEquals(3, result.sections().size());
        assertEquals(4, result.sections().get(1).level());
        assertEquals(100, result.sections().get(1).distanceM(), 1);
        assertTrue(result.sections().get(0).estimated());
    }

    private SlopeAnalyzer.Result analyze(List<LatLng> points, double totalM, List<Double> elevations, double windowM,
                                         int maxSlopeLevel) {
        return SlopeAnalyzer.analyze(points, GeoUtils.resampledDistances(points.size(), 25, totalM), elevations, windowM,
                classifier, maxSlopeLevel, List.of(), 0);
    }

    @Test
    void 평지에_고도가_잠깐_튀면_단계는_낮게_두고_주의로_알린다() {
        // 비산사거리에서 실제로 나온 모양: 평지인데 옆 언덕 높이가 섞여 25m 에 3.4m 가 튄다 (13.6%)
        List<Double> bump = List.of(27.0, 27.0, 27.4, 28.0, 28.5, 28.1, 30.8, 34.2, 32.8, 30.5, 30.3, 30.0, 30.0);
        List<LatLng> points = GeoUtils.resample(List.of(start, new LatLng(37.39 + 300 / 111195.0, 126.95)), 25);
        assertEquals(5, analyze(points, 300, bump, 25, 3).maxLevel()); // 짧게 재면 5단계
        SlopeAnalyzer.Result r = analyze(points, 300, bump, 90, 3);
        assertEquals(3, r.maxLevel());
        assertTrue(r.sections().stream().anyMatch(RouteSearchResponse.Section::caution));
        assertEquals(300, r.sections().stream().mapToInt(RouteSearchResponse.Section::distanceM).sum(), 2);
        // 모든 경사를 허용하면 주의할 것이 없다
        assertTrue(analyze(points, 300, bump, 90, 5).sections().stream().noneMatch(RouteSearchResponse.Section::caution));
    }

    @Test
    void 길게_이어진_급경사는_평균을_내도_그대로다() {
        List<LatLng> points = GeoUtils.resample(List.of(start, end), 25);
        List<Double> hill = new ArrayList<>();
        for (int i = 0; i < points.size(); i++) {
            hill.add(10 + Math.max(0, Math.min(i, 30) - 10) * 3.5); // 250~750m 가 14% 오르막
        }
        SlopeAnalyzer.Result r = analyze(points, 1000, hill, 90, 3);
        assertEquals(5, r.maxLevel());
        assertEquals(500, r.sections().stream().filter(s -> s.level() == 5).mapToInt(RouteSearchResponse.Section::distanceM).sum(), 50);
    }

    @Test
    void 모퉁이에서도_걸은_거리로_나눈다() {
        // 동쪽 12.5m, 북쪽 12.5m 로 꺾는 길: 25m 를 걷지만 직선은 17.7m
        LatLng corner = new LatLng(37.39, 126.95 + 12.5 / (111195 * Math.cos(Math.toRadians(37.39))));
        List<LatLng> path = List.of(start, corner, new LatLng(37.39 + 12.5 / 111195.0, corner.lng()));
        List<LatLng> points = GeoUtils.resample(path, 25);
        // 2m 오르막: 걸은 거리로는 8.0% (3단계), 직선으로 나누면 11.3% (4단계)
        SlopeAnalyzer.Result r = analyze(points, GeoUtils.length(path), List.of(10.0, 12.0), 90, 3);
        assertEquals(3, r.maxLevel());
        assertEquals(25, r.sections().get(0).distanceM());
        assertFalse(r.sections().get(0).caution());
    }

    @Test
    void T맵_응답에서_계단을_센다() throws Exception {
        String json = """
                {"type":"FeatureCollection","features":[
                 {"type":"Feature","geometry":{"type":"Point","coordinates":[126.95,37.39]},
                  "properties":{"totalDistance":530,"totalTime":420}},
                 {"type":"Feature","geometry":{"type":"LineString","coordinates":[[126.95,37.39],[126.951,37.39]]},
                  "properties":{"description":"보행자도로, 88m","distance":88,"facilityType":"11"}},
                 {"type":"Feature","geometry":{"type":"LineString","coordinates":[[126.951,37.39],[126.951,37.391]]},
                  "properties":{"description":"계단, 20m","distance":20,"facilityType":"17"}}]}
                """;
        TmapRoute route = TmapPedestrianClient.parse(new ObjectMapper().readTree(json), "0");
        assertEquals(3, route.path().size());
        assertEquals(1, route.stairsCount());
        assertEquals(530, route.totalDistanceM());
    }

    @Test
    void 조건에_맞는_가장_짧은_길을_추천한다() {
        RouteSearchResponse res = RouteService.pickRecommended(List.of(
                route("a", false, 800), route("b", true, 1300), route("c", true, 1500)));
        assertFalse(res.noMatchingRoute());
        assertEquals("b", res.routes().get(0).id());
        assertTrue(res.routes().get(0).recommended());
        assertEquals("a", res.routes().get(1).id()); // 가장 짧은 길도 함께 보여준다
    }

    @Test
    void 조건에_맞는_길이_없으면_알려준다() {
        RouteSearchResponse res = RouteService.pickRecommended(List.of(route("a", false, 800)));
        assertTrue(res.noMatchingRoute());
        assertEquals("가장 짧은 길", res.routes().get(0).label());
    }

    private Route route(String id, boolean meets, int distance) {
        return new Route(id, "", false, meets, distance, 10, 3, 0, 0, List.of(), List.of(), List.of(), List.of(), List.of(), 0);
    }
}
