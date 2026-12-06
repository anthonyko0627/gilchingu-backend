package com.gilchingu.route.elevation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import com.gilchingu.address.UtmK;
import com.gilchingu.common.ApiException;
import com.gilchingu.route.LatLng;

class ElevationServiceTest {

    /** 안양역 근처를 왼쪽 위 칸 중심으로 하는 3x3 격자 (100m 칸) */
    private static final LatLng ORIGIN = new LatLng(37.4016, 126.9227);

    private static DemGrid grid(float... values) {
        double[] o = UtmK.fromWgs84(ORIGIN);
        return new DemGrid("test", 3, 3, o[0], o[1], 100, values);
    }

    @Test
    void 격자_사이는_둘레_4칸으로_보간한다() {
        DemGrid g = grid(10, 20, 30,
                10, 20, 30,
                10, 20, 30);
        double[] o = UtmK.fromWgs84(ORIGIN);
        assertEquals(10, g.elevation(o[0], o[1]), 1e-6);
        assertEquals(15, g.elevation(o[0] + 50, o[1] - 50), 1e-6); // 칸 사이 가운데
        assertEquals(25, g.elevation(o[0] + 150, o[1] - 10), 1e-6);
        assertNull(g.elevation(o[0] - 10, o[1]));   // 격자 밖
        assertNull(g.elevation(o[0] + 250, o[1]));  // 오른쪽 끝 칸 너머
    }

    @Test
    void 값이_없는_칸이_섞이면_null() {
        DemGrid g = grid(10, -9999, 30,
                10, 20, 30,
                10, 20, 30);
        double[] o = UtmK.fromWgs84(ORIGIN);
        assertNull(g.elevation(o[0] + 50, o[1] - 50));
        assertEquals(25, g.elevation(o[0] + 150, o[1] - 150), 1e-6);
    }

    @Test
    void 공개DEM_범위_밖인_점만_OpenMeteo에_묻는다() {
        OpenMeteoElevationClient openMeteo = mock(OpenMeteoElevationClient.class);
        when(openMeteo.elevations(any())).thenAnswer(inv -> {
            List<?> pts = inv.getArgument(0);
            List<Double> out = new ArrayList<>();
            pts.forEach(p -> out.add(99.0));
            return out;
        });
        ElevationService service = new ElevationService(List.of(grid(10, 10, 10, 10, 10, 10, 10, 10, 10)), openMeteo);
        LatLng inside = new LatLng(ORIGIN.lat() - 0.0005, ORIGIN.lng() + 0.0005);
        LatLng outside = new LatLng(37.0, 127.0);

        List<Double> result = service.elevations(List.of(inside, outside, inside));

        assertEquals(List.of(10.0, 99.0, 10.0), result);
        verify(openMeteo).elevations(List.of(outside));
    }

    @Test
    void 공개DEM이_없으면_모두_OpenMeteo() {
        OpenMeteoElevationClient openMeteo = mock(OpenMeteoElevationClient.class);
        when(openMeteo.elevations(any())).thenReturn(List.of(5.0));
        ElevationService service = new ElevationService(List.of(), openMeteo);
        assertEquals(List.of(5.0), service.elevations(List.of(ORIGIN)));
    }

    @Test
    void 모두_공개DEM_안이면_OpenMeteo를_부르지_않는다() {
        OpenMeteoElevationClient openMeteo = mock(OpenMeteoElevationClient.class);
        ElevationService service = new ElevationService(List.of(grid(1, 1, 1, 1, 1, 1, 1, 1, 1)), openMeteo);
        service.elevations(List.of(new LatLng(ORIGIN.lat() - 0.0003, ORIGIN.lng() + 0.0003)));
        verify(openMeteo, never()).elevations(any());
    }

    @Test
    void Open_Meteo_대체가_꺼져_있으면_부르지_않고_알린다() {
        OpenMeteoElevationClient openMeteo = mock(OpenMeteoElevationClient.class);
        ElevationService service = new ElevationService(List.of(), openMeteo, false);
        ApiException e = assertThrows(ApiException.class, () -> service.elevations(List.of(ORIGIN)));
        assertEquals("ELEVATION_UNAVAILABLE", e.getCode());
        verify(openMeteo, never()).elevations(any());
    }

    /** 실제 공개DEM 파일이 data/dem 에 있을 때만 (git 에는 없음) */
    @Test
    void 실제_안양_공개DEM을_읽는다() throws Exception {
        Path file = Path.of("data/dem/37612.img");
        Assumptions.assumeTrue(Files.exists(file), "공개DEM 파일이 없어서 건너뜀");
        DemGrid g = DemGrid.read(file);
        assertEquals(90, g.cellSize(), 1e-6);
        double[] p = UtmK.fromWgs84(new LatLng(37.4016, 126.9227)); // 안양역
        Double h = g.elevation(p[0], p[1]);
        assertTrue(h != null && h > 10 && h < 60, "안양역 고도 " + h);
    }
}
