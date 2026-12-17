package com.gilchingu.route;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gilchingu.barrier.BarrierType;
import com.gilchingu.barrier.Footbridge;
import com.gilchingu.route.RouteBarrierAnalyzer.BarrierPoint;
import com.gilchingu.route.RouteBarrierAnalyzer.Condition;
import com.gilchingu.route.RouteSearchResponse.Route;
import com.gilchingu.route.tmap.TmapPedestrianClient;
import com.gilchingu.route.tmap.TmapRoute;
import com.gilchingu.slope.SlopeClassifier.Classifier;
import com.gilchingu.slope.SlopeRange;

/** 이동장벽·확인된 경사를 경로 판단에 반영하는 규칙 */
class RouteBarrierTest {

    private static final double M = 1 / 111_195.0; // 위도 1m

    private final LatLng start = new LatLng(37.39, 126.95);
    private final LatLng end = new LatLng(37.39 + 400 * M, 126.95); // 북쪽으로 400m
    private final Condition strict = new Condition(true, true, true);
    private final Condition relaxed = new Condition(false, false, false);

    private TmapRoute straight(int stairs, List<TmapRoute.Facility> facilities) {
        return new TmapRoute("0", List.of(start, end), 400, 300, stairs, List.of(), facilities);
    }

    private LatLng north(double meters, double eastMeters) {
        return new LatLng(start.lat() + meters * M,
                start.lng() + eastMeters / (111_195.0 * Math.cos(Math.toRadians(start.lat()))));
    }

    private BarrierPoint barrier(long id, BarrierType type, LatLng p, boolean available) {
        return new BarrierPoint(id, type, "장벽" + id, p, available, null, "PUBLIC_DATA");
    }

    @Test
    void 점에서_경로까지_거리를_잰다() {
        assertEquals(10, GeoUtils.distanceToPathM(north(200, 10), List.of(start, end)), 0.2);
        assertEquals(50, GeoUtils.distanceToPathM(north(450, 0), List.of(start, end)), 0.2); // 끝점 너머
    }

    private BarrierPoint stairsLine(long id, LatLng from, LatLng to) {
        LatLng mid = new LatLng((from.lat() + to.lat()) / 2, (from.lng() + to.lng()) / 2);
        return new BarrierPoint(id, BarrierType.STAIRS, "계단" + id, mid, true, null, "OSM", from, to);
    }

    @Test
    void 경로와_나란한_계단만_경로_위_계단으로_센다() {
        List<BarrierPoint> barriers = List.of(
                stairsLine(1, north(100, 2), north(115, 2)),  // 경로를 따라 올라가는 계단 (나란함)
                stairsLine(2, north(200, 1), north(201, 12)), // 경로에서 옆으로 내려가는 계단 (수직)
                stairsLine(3, north(300, 3), north(310, 40)));// 한쪽 끝이 멀리 (40m)
        RouteBarrierAnalyzer.Result r = RouteBarrierAnalyzer.analyze(straight(0, List.of()), barriers, strict, 15, 40);
        assertEquals(1, r.stairsCount());
        assertEquals(1, r.barriers().size());
        assertEquals(1L, r.barriers().get(0).id());
    }

    @Test
    void 짧은_계단은_점처럼_본다() {
        // 2m 짜리는 방향을 믿기 어려워서 가운데 점이 경로에서 15m 안이면 센다
        BarrierPoint shortStairs = stairsLine(1, north(100, 5), north(100, 7));
        RouteBarrierAnalyzer.Result r = RouteBarrierAnalyzer.analyze(straight(0, List.of()), List.of(shortStairs),
                strict, 15, 40);
        assertEquals(1, r.stairsCount());
    }

    @Test
    void 단차_피함이면_경로_위_단차는_조건_위반() {
        List<BarrierPoint> barriers = List.of(
                barrier(1, BarrierType.CURB, north(100, 5), true),   // 경로 위 (5m)
                barrier(2, BarrierType.CURB, north(200, 80), true)); // 멀리 (80m)
        RouteBarrierAnalyzer.Result r = RouteBarrierAnalyzer.analyze(straight(0, List.of()), barriers, strict, 15, 40);
        assertEquals(1, r.curbCount());
        assertTrue(r.violatesCondition());
        assertTrue(r.warnings().contains("단차(턱) 1곳 포함"));
        assertEquals(1, r.barriers().size());

        RouteBarrierAnalyzer.Result ok = RouteBarrierAnalyzer.analyze(straight(0, List.of()), barriers, relaxed, 15, 40);
        assertFalse(ok.violatesCondition());
    }

    @Test
    void T맵이_아는_계단은_한_번만_센다() {
        TmapRoute route = straight(1, List.of(new TmapRoute.Facility("17", north(100, 0))));
        List<BarrierPoint> barriers = List.of(
                barrier(1, BarrierType.STAIRS, north(105, 3), true),  // T맵 계단과 같은 계단
                barrier(2, BarrierType.STAIRS, north(300, 3), true)); // T맵이 모르는 계단
        RouteBarrierAnalyzer.Result r = RouteBarrierAnalyzer.analyze(route, barriers, strict, 15, 40);
        assertEquals(2, r.stairsCount());
        assertTrue(r.violatesCondition());
    }

    @Test
    void 막힌_공사는_누구에게나_조건_위반() {
        List<BarrierPoint> barriers = List.of(barrier(1, BarrierType.CONSTRUCTION, north(50, 0), false));
        RouteBarrierAnalyzer.Result r = RouteBarrierAnalyzer.analyze(straight(0, List.of()), barriers, relaxed, 15, 40);
        assertTrue(r.violatesCondition());

        List<BarrierPoint> passable = List.of(barrier(1, BarrierType.CONSTRUCTION, north(50, 0), true));
        assertFalse(RouteBarrierAnalyzer.analyze(straight(0, List.of()), passable, strict, 15, 40).violatesCondition());
    }

    @Test
    void 엘리베이터_우선이면_엘리베이터_없는_육교에_벌점() {
        TmapRoute route = straight(0, List.of(new TmapRoute.Facility("12", north(200, 0))));
        RouteBarrierAnalyzer.Result none = RouteBarrierAnalyzer.analyze(route, List.of(), strict, 15, 40);
        assertEquals(RouteBarrierAnalyzer.NO_ELEVATOR_PENALTY_M, none.penaltyM());
        assertTrue(none.warnings().contains("육교·지하보도 1곳에 엘리베이터 정보 없음"));

        List<BarrierPoint> working = List.of(barrier(9, BarrierType.ELEVATOR, north(210, 20), true));
        RouteBarrierAnalyzer.Result ok = RouteBarrierAnalyzer.analyze(route, working, strict, 15, 40);
        assertEquals(0, ok.penaltyM());
        assertEquals(1, ok.barriers().size()); // 쓸 엘리베이터를 지도에 보여준다

        List<BarrierPoint> broken = List.of(barrier(9, BarrierType.ELEVATOR, north(210, 20), false));
        RouteBarrierAnalyzer.Result b = RouteBarrierAnalyzer.analyze(route, broken, strict, 15, 40);
        assertEquals(RouteBarrierAnalyzer.NO_ELEVATOR_PENALTY_M, b.penaltyM());
        assertTrue(b.warnings().contains("엘리베이터 고장·점검 1곳"));

        assertEquals(0, RouteBarrierAnalyzer.analyze(route, List.of(), relaxed, 15, 40).penaltyM());
    }

    private RouteBarrierAnalyzer.Result crossFootbridge(Footbridge.Access access, List<BarrierPoint> barriers, Condition c) {
        // T맵은 육교 하나를 여러 구간으로 준다
        TmapRoute route = straight(0, List.of(new TmapRoute.Facility("12", north(180, 0)),
                new TmapRoute.Facility("12", north(200, 0)), new TmapRoute.Facility("12", north(220, 0))));
        return RouteBarrierAnalyzer.analyze(route, barriers, c, 15, 40,
                List.of(new Footbridge("시험 육교", access, north(200, 30))));
    }

    @Test
    void 육교정보에_승강기가_있으면_벌점이_없다() {
        RouteBarrierAnalyzer.Result r = crossFootbridge(Footbridge.Access.ELEVATOR, List.of(), strict);
        assertEquals(0, r.penaltyM());
        assertEquals(List.of(), r.warnings());
        // 고장 제보가 있으면 그쪽을 믿는다
        RouteBarrierAnalyzer.Result broken = crossFootbridge(Footbridge.Access.ELEVATOR,
                List.of(barrier(9, BarrierType.ELEVATOR, north(210, 20), false)), strict);
        assertEquals(RouteBarrierAnalyzer.NO_ELEVATOR_PENALTY_M, broken.penaltyM());
        assertEquals(List.of("엘리베이터 고장·점검 1곳"), broken.warnings());
    }

    @Test
    void 경사로_육교는_벌점_없이_경사도를_모른다고_알린다() {
        RouteBarrierAnalyzer.Result r = crossFootbridge(Footbridge.Access.RAMP, List.of(), strict);
        assertEquals(0, r.penaltyM());
        assertFalse(r.violatesCondition());
        assertEquals(List.of("경사로로 건너는 육교 1곳 (경사도 확인 안 됨)"), r.warnings());
    }

    @Test
    void 승강기도_경사로도_없는_육교는_계단_한_곳으로_센다() {
        RouteBarrierAnalyzer.Result r = crossFootbridge(Footbridge.Access.NONE, List.of(), strict);
        assertEquals(1, r.stairsCount());
        assertTrue(r.violatesCondition());
        assertEquals(RouteBarrierAnalyzer.NO_ELEVATOR_PENALTY_M, r.penaltyM()); // 구간이 셋이어도 육교는 하나
        assertEquals(List.of("계단 1곳 포함", "엘리베이터·경사로 없는 육교 1곳"), r.warnings());
        // 그 육교의 계단을 이미 셌으면 더하지 않는다
        assertEquals(1, crossFootbridge(Footbridge.Access.NONE,
                List.of(barrier(1, BarrierType.STAIRS, north(170, 3), true)), strict).stairsCount());
    }

    @Test
    void 벌점까지_더해서_추천한다() {
        Route shortButNoElevator = route("a", true, 800, 300);
        Route longer = route("b", true, 1000, 0);
        RouteSearchResponse res = RouteService.pickRecommended(List.of(shortButNoElevator, longer));
        assertEquals("b", res.routes().get(0).id());
        assertEquals("a", res.routes().get(1).id()); // 가장 짧은 길로 함께 보여준다
    }

    @Test
    void 확인된_경사가_있는_구간은_estimated_false() {
        Classifier classifier = new Classifier(List.of(new SlopeRange(1, 0, 2.0), new SlopeRange(2, 2, 5.0),
                new SlopeRange(3, 5, 8.33), new SlopeRange(4, 8.33, 12.0), new SlopeRange(5, 12, null)));
        List<LatLng> samples = GeoUtils.resample(List.of(start, end), 25);
        List<Double> flat = new ArrayList<>();
        samples.forEach(p -> flat.add(10.0));
        // 200m 지점을 실측해 보니 10% 경사
        List<SlopeAnalyzer.VerifiedPoint> verified = List.of(new SlopeAnalyzer.VerifiedPoint(north(212, 3), 10));
        SlopeAnalyzer.Result r = SlopeAnalyzer.analyze(samples,
                GeoUtils.resampledDistances(samples.size(), 25, GeoUtils.length(List.of(start, end))), flat, 90, classifier, 3,
                verified, 15);
        assertEquals(4, r.maxLevel());
        assertEquals(3, r.sections().size());
        assertTrue(r.sections().get(0).estimated());
        assertFalse(r.sections().get(1).estimated());
        assertEquals(4, r.sections().get(1).level());
    }

    @Test
    void T맵_응답에서_육교와_계단_위치를_꺼낸다() throws Exception {
        String json = """
                {"type":"FeatureCollection","features":[
                 {"type":"Feature","geometry":{"type":"LineString","coordinates":[[126.95,37.39],[126.951,37.39],[126.952,37.39]]},
                  "properties":{"description":"육교","distance":60,"facilityType":"12"}},
                 {"type":"Feature","geometry":{"type":"LineString","coordinates":[[126.952,37.39],[126.952,37.391]]},
                  "properties":{"description":"계단","distance":20,"facilityType":"17"}}]}
                """;
        TmapRoute route = TmapPedestrianClient.parse(new ObjectMapper().readTree(json), "0");
        assertEquals(2, route.facilities().size());
        assertTrue(route.facilities().get(0).isVerticalCrossing());
        assertEquals(126.951, route.facilities().get(0).point().lng(), 1e-9); // 가운데 점
        assertTrue(route.facilities().get(1).isStairs());
    }

    private Route route(String id, boolean meets, int distance, int penalty) {
        return new Route(id, "", false, meets, distance, 10, 2, 0, 0, List.of(), List.of(), List.of(), List.of(),
                List.of(), penalty);
    }
}
