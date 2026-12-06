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
    void 좌표가_없는_요소는_건너뛴다() throws Exception {
        assertEquals(0, parse("{\"type\":\"way\",\"id\":1,\"tags\":{\"highway\":\"steps\"}}").size());
    }
}
