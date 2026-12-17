package com.gilchingu.route;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gilchingu.route.tmap.TmapPedestrianClient;
import com.gilchingu.route.tmap.TmapRoute;
import com.gilchingu.route.tmap.TmapRoute.Structure;

class StructureLevelerTest {

    @Test
    void 다리_위는_강바닥_대신_앞뒤_높이를_곧게_잇는다() {
        // 25m 간격, 0~300m. 100~200m 가 다리(강바닥이 10m 낮음)
        List<Double> dem = List.of(30.0, 30.0, 30.0, 30.0, 25.0, 20.0, 20.0, 20.0, 25.0, 32.0, 32.0, 32.0, 32.0);
        List<Double> out = StructureLeveler.level(dem, GeoUtils.resampledDistances(dem.size(), 25, 300), List.of(new Structure("1", 100, 200)));
        // 다리는 앞뒤로 45m 넓혀서: 55m 앞(50m 지점, 30) ~ 245m 뒤(250m 지점, 32)
        assertEquals(30.0, out.get(2), 1e-9);
        assertEquals(31.0, out.get(6), 1e-9); // 150m: 가운데
        assertEquals(32.0, out.get(10), 1e-9);
        assertEquals(32.0, out.get(12), 1e-9);
        for (int i = 3; i < 10; i++) {
            assertEquals(30.0 + 2.0 * (i * 25 - 50) / 200, out.get(i), 1e-9, i + "번째 점");
        }
    }

    @Test
    void 지하보도는_넓히지_않고_그_구간만_잇는다() {
        List<Double> dem = List.of(10.0, 10.0, 14.0, 10.0, 10.0);
        List<Double> out = StructureLeveler.level(dem, GeoUtils.resampledDistances(dem.size(), 25, 100), List.of(new Structure("14", 30, 70)));
        assertEquals(List.of(10.0, 10.0, 10.0, 10.0, 10.0), out);
    }

    @Test
    void 경로_시작이_다리_위면_반대쪽_높이로_평평하게() {
        List<Double> dem = List.of(5.0, 5.0, 5.0, 20.0, 20.0);
        List<Double> out = StructureLeveler.level(dem, GeoUtils.resampledDistances(dem.size(), 25, 100), List.of(new Structure("1", 0, 10)));
        assertEquals(List.of(20.0, 20.0, 20.0, 20.0, 20.0), out);
    }

    @Test
    void T맵_응답에서_교량_구간의_위치를_잰다() throws Exception {
        String json = """
                {"type":"FeatureCollection","features":[
                 {"type":"Feature","geometry":{"type":"LineString","coordinates":[[126.95,37.39],[126.95,37.391]]},
                  "properties":{"description":"보행자도로","distance":111,"facilityType":"11"}},
                 {"type":"Feature","geometry":{"type":"LineString","coordinates":[[126.95,37.391],[126.95,37.392]]},
                  "properties":{"description":"교량","distance":111,"facilityType":"1"}},
                 {"type":"Feature","geometry":{"type":"LineString","coordinates":[[126.95,37.392],[126.95,37.393]]},
                  "properties":{"description":"보행자도로","distance":111,"facilityType":"11"}}]}
                """;
        TmapRoute route = TmapPedestrianClient.parse(new ObjectMapper().readTree(json), "0");
        assertEquals(1, route.structures().size());
        Structure bridge = route.structures().get(0);
        assertEquals(111.2, bridge.startM(), 0.5);
        assertEquals(222.4, bridge.endM(), 0.5);
        assertEquals(true, bridge.spansOver());
    }
}
