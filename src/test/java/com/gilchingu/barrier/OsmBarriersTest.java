package com.gilchingu.barrier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

class OsmBarriersTest {

    private static List<OsmBarriers.Item> parse(String elements) throws Exception {
        return OsmBarriers.parse(new ObjectMapper().readTree("{\"elements\":[" + elements + "]}"));
    }

    @Test
    void 계단은_가운데_점과_경사로_손잡이_정보를_담는다() throws Exception {
        List<OsmBarriers.Item> items = parse("""
                {"type":"way","id":10,"geometry":[{"lat":37.40,"lon":126.92},{"lat":37.4002,"lon":126.92}],
                 "tags":{"highway":"steps","ramp:wheelchair":"yes","handrail:left":"yes","name":"역 앞 계단"}}
                """);
        assertEquals(1, items.size());
        OsmBarriers.Item s = items.get(0);
        assertEquals(BarrierType.STAIRS, s.type());
        assertEquals("역 앞 계단", s.placeName());
        assertEquals(37.4001, s.lat(), 1e-9); // 선의 가운데
        assertEquals(37.40, s.line()[0], 1e-9);
        assertEquals(37.4002, s.line()[2], 1e-9);
        assertEquals("휠체어 경사로 있음 · 손잡이 있음 · OSM way/10", s.detail());
    }

    @Test
    void 휠체어_불가나_고장인_엘리베이터는_이용할_수_없음() throws Exception {
        List<OsmBarriers.Item> items = parse("""
                {"type":"node","id":1,"lat":37.4,"lon":126.9,"tags":{"highway":"elevator"}},
                {"type":"node","id":2,"lat":37.4,"lon":126.9,"tags":{"highway":"elevator","wheelchair":"no"}},
                {"type":"node","id":3,"lat":37.4,"lon":126.9,"tags":{"highway":"elevator","operational_status":"out_of_order"}}
                """);
        assertEquals("이름 없는 엘리베이터", items.get(0).placeName());
        assertTrue(items.get(0).available());
        assertFalse(items.get(1).available());
        assertFalse(items.get(2).available());
    }

    @Test
    void 낮춘_턱은_장벽이_아니고_높은_턱만_가져온다() throws Exception {
        List<OsmBarriers.Item> items = parse("""
                {"type":"node","id":1,"lat":37.4,"lon":126.9,"tags":{"kerb":"lowered"}},
                {"type":"node","id":2,"lat":37.4,"lon":126.9,"tags":{"kerb":"flush"}},
                {"type":"node","id":3,"lat":37.4,"lon":126.9,"tags":{"kerb":"raised","kerb:height":"0.15"}},
                {"type":"node","id":4,"lat":37.4,"lon":126.9,"tags":{"barrier":"kerb"}}
                """);
        assertEquals(2, items.size());
        assertEquals(BarrierType.CURB, items.get(0).type());
        assertEquals("턱 높이: raised (0.15) · OSM node/3", items.get(0).detail());
    }

    @Test
    void 이름_없는_엘리베이터는_육교_역_주변_시설로_이름을_붙인다() throws Exception {
        var json = new ObjectMapper().readTree("""
                {"elements":[
                {"type":"node","id":1,"lat":37.4000,"lon":126.9,"tags":{"highway":"elevator"}},
                {"type":"node","id":2,"lat":37.4100,"lon":126.9,"tags":{"highway":"elevator"}},
                {"type":"node","id":3,"lat":37.4200,"lon":126.9,"tags":{"highway":"elevator"}},
                {"type":"node","id":4,"lat":37.4300,"lon":126.9,"tags":{"highway":"elevator","operator":"일번가지하쇼핑몰"}},
                {"type":"node","id":5,"lat":37.4400,"lon":126.9,"tags":{"highway":"elevator"}},
                {"type":"node","id":6,"lat":37.4110,"lon":126.9,"tags":{"railway":"station","name":"석수"}},
                {"type":"node","id":7,"lat":37.4101,"lon":126.9,"tags":{"highway":"bus_stop","name":"정류장"}},
                {"type":"way","id":8,"center":{"lat":37.4201,"lon":126.9},"tags":{"building":"yes","name":"906동"}},
                {"type":"way","id":9,"center":{"lat":37.4205,"lon":126.9},"tags":{"building":"yes","name":"봉성빌딩"}}
                ]}""");
        List<Footbridge> footbridges = List.of(
                new Footbridge("진흥 육교", Footbridge.Access.ELEVATOR, new com.gilchingu.route.LatLng(37.4003, 126.9)));
        List<String> names = ElevatorNames.fill(OsmBarriers.parse(json), json, footbridges).stream()
                .map(OsmBarriers.Item::placeName).toList();
        assertEquals(List.of("진흥 육교 엘리베이터", "석수역 근처 엘리베이터", "봉성빌딩 근처 엘리베이터",
                "일번가지하쇼핑몰 엘리베이터", "이름 없는 엘리베이터"), names);
    }

    @Test
    void 이름_없는_계단은_주변_시설의_실제_모양까지_거리로_이름을_붙인다() throws Exception {
        var json = new ObjectMapper().readTree("""
                {"elements":[
                {"type":"way","id":1,"geometry":[{"lat":37.4000,"lon":126.9},{"lat":37.4000,"lon":126.9}],"tags":{"highway":"steps"}},
                {"type":"way","id":2,"geometry":[{"lat":37.4100,"lon":126.9},{"lat":37.4100,"lon":126.9}],"tags":{"highway":"steps"}},
                {"type":"way","id":3,"geometry":[{"lat":37.4200,"lon":126.9},{"lat":37.4200,"lon":126.9}],"tags":{"highway":"steps"}},
                {"type":"way","id":4,"geometry":[{"lat":37.4300,"lon":126.9},{"lat":37.4300,"lon":126.9}],"tags":{"highway":"steps"}},
                {"type":"way","id":5,"geometry":[{"lat":37.4400,"lon":126.9},{"lat":37.4400,"lon":126.9}],"tags":{"highway":"steps"}},
                {"type":"way","id":6,"geometry":[{"lat":37.4600,"lon":126.9},{"lat":37.4600,"lon":126.9}],"tags":{"highway":"steps"}},
                {"type":"way","id":7,"geometry":[{"lat":37.4600,"lon":126.9},{"lat":37.4600,"lon":126.9}],"tags":{"highway":"steps","name":"역 앞 계단"}},
                {"type":"way","id":9,"geometry":[{"lat":37.4600,"lon":126.9},{"lat":37.4600,"lon":126.9}],"tags":{"highway":"steps","name":"한남정맥"}},
                {"type":"way","id":8,"geometry":[{"lat":37.5000,"lon":126.9},{"lat":37.5000,"lon":126.9}],"tags":{"highway":"steps"}},
                {"type":"relation","id":20,"tags":{"leisure":"park","name":"자유공원"},"members":[
                  {"type":"way","geometry":[{"lat":37.4090,"lon":126.89},{"lat":37.4090,"lon":126.95},{"lat":37.4190,"lon":126.95}]},
                  {"type":"way","geometry":[{"lat":37.4190,"lon":126.95},{"lat":37.4190,"lon":126.89},{"lat":37.4090,"lon":126.89}]}]},
                {"type":"way","id":21,"geometry":[{"lat":37.4101,"lon":126.9},{"lat":37.4102,"lon":126.9}],"tags":{"building":"yes","name":"906동"}},
                {"type":"way","id":22,"tags":{"amenity":"college","name":"대림대학교"},
                  "geometry":[{"lat":37.4195,"lon":126.89},{"lat":37.4195,"lon":126.91},{"lat":37.4205,"lon":126.91},{"lat":37.4205,"lon":126.89},{"lat":37.4195,"lon":126.89}]},
                {"type":"way","id":23,"geometry":[{"lat":37.4201,"lon":126.9},{"lat":37.4202,"lon":126.9}],"tags":{"building":"yes","name":"홍지관"}},
                {"type":"node","id":24,"lat":37.4304,"lon":126.9,"tags":{"highway":"bus_stop","name":"농수산물시장"}},
                {"type":"way","id":25,"geometry":[{"lat":37.4301,"lon":126.9},{"lat":37.4302,"lon":126.9}],"tags":{"highway":"residential","name":"명학로"}},
                {"type":"way","id":26,"geometry":[{"lat":37.4401,"lon":126.9},{"lat":37.4402,"lon":126.9}],"tags":{"highway":"cycleway","name":"안양천 자전거길"}},
                {"type":"way","id":27,"geometry":[{"lat":37.4403,"lon":126.89},{"lat":37.4403,"lon":126.91}],"tags":{"highway":"residential","name":"관양로"}},
                {"type":"node","id":28,"lat":37.4680,"lon":126.9,"tags":{"natural":"peak","name":"관악산"}}
                ]}""");
        List<Footbridge> footbridges = List.of(
                new Footbridge("진흥 육교", Footbridge.Access.ELEVATOR, new com.gilchingu.route.LatLng(37.4003, 126.9)));
        List<String> names = StairNames.fill(OsmBarriers.parse(json), json, footbridges).stream()
                .map(OsmBarriers.Item::placeName).toList();
        assertEquals(List.of("진흥 육교 근처 계단", "자유공원 계단", "대림대학교 홍지관 근처 계단", "농수산물시장 정류장 근처 계단",
                "관양로 근처 계단", "관악산 산길 계단", "역 앞 계단", "관악산 산길 계단", "이름 없는 계단"), names);
    }

    @Test
    void 안양_육교_파일을_읽는다() {
        List<Footbridge> all = new Footbridges().all();
        assertEquals(27, all.size());
        assertEquals(3, all.stream().filter(f -> f.access() == Footbridge.Access.NONE).count());
        assertTrue(all.stream().allMatch(f -> f.name().endsWith("육교")));
    }

    @Test
    void 좌표가_없는_요소는_건너뛴다() throws Exception {
        assertEquals(0, parse("{\"type\":\"way\",\"id\":1,\"tags\":{\"highway\":\"steps\"}}").size());
    }
}
