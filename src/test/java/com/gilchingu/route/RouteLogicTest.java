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
        SlopeAnalyzer.Result result = SlopeAnalyzer.analyze(points, elevations, classifier);
        assertEquals(4, result.maxLevel());
        assertEquals(3, result.sections().size());
        assertEquals(4, result.sections().get(1).level());
        assertEquals(100, result.sections().get(1).distanceM(), 1);
        assertTrue(result.sections().get(0).estimated());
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
