package com.gilchingu.area;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gilchingu.config.GilchinguProperties;

class ServiceRegionTest {

    private static final GilchinguProperties.ServiceArea RECT =
            new GilchinguProperties.ServiceArea(37.356, 37.451, 126.869, 126.984, null, 50);

    private static ServiceRegion anyang() throws Exception {
        try (InputStream in = ServiceRegionTest.class.getResourceAsStream("/geo/anyang-boundary.geojson")) {
            return new ServiceRegion(ServiceRegion.parse(new ObjectMapper().readTree(in)), RECT);
        }
    }

    @Test
    void 안양시_경계_안팎을_가린다() throws Exception {
        ServiceRegion r = anyang();
        assertTrue(r.hasBoundary());
        // 안양 안
        assertTrue(r.contains(37.4016, 126.9227)); // 안양역
        assertTrue(r.contains(37.3943, 126.9636)); // 평촌역
        assertTrue(r.contains(37.4350, 126.9020)); // 석수역 (예전 사각형에서는 빠졌던 쪽)
        assertTrue(r.contains(37.4013, 126.9767)); // 인덕원역
        // 안양 밖 (사각형 안이지만 다른 시)
        assertFalse(r.contains(37.3536, 126.9485)); // 군포역
        assertFalse(r.contains(37.3722, 126.9434)); // 금정역 (군포)
        assertFalse(r.contains(37.4296, 126.9876)); // 과천 정부청사
        assertFalse(r.contains(37.4166, 126.8848)); // 광명역
        assertFalse(r.contains(37.5665, 126.9780)); // 서울시청
    }

    @Test
    void 경계_바로_바깥_50m는_안으로_본다() {
        // 0.001도 × 0.001도 정사각형 (약 111m × 88m)
        List<double[]> square = List.of(new double[] {127.0, 37.0}, new double[] {127.001, 37.0},
                new double[] {127.001, 37.001}, new double[] {127.0, 37.001}, new double[] {127.0, 37.0});
        ServiceRegion r = new ServiceRegion(List.of(new ServiceRegion.Polygon(square, List.of())), RECT);
        assertTrue(r.contains(37.0005, 127.0005));
        assertTrue(r.contains(37.0005, 127.001 + 30 / 88_800.0));  // 동쪽으로 30m 바깥
        assertFalse(r.contains(37.0005, 127.001 + 80 / 88_800.0)); // 80m 바깥
    }

    @Test
    void 경계가_없으면_사각형으로_판단한다() {
        ServiceRegion r = new ServiceRegion(List.of(), RECT);
        assertFalse(r.hasBoundary());
        assertTrue(r.contains(37.36, 126.95));
        assertFalse(r.contains(37.30, 126.95));
        assertEquals(37.356, r.box()[0], 1e-9);
    }
}
