package com.gilchingu.route.elevation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.gilchingu.address.UtmK;
import com.gilchingu.route.LatLng;
import com.gilchingu.tools.Map5000;
import com.gilchingu.tools.Map5000.Contour;
import com.gilchingu.tools.Map5000.Grid;
import com.gilchingu.tools.Map5000.Spot;

/** 1:5,000 지도로 만든 촘촘한 격자: 만들기, 공개DEM 과 잇기, 파일로 저장하고 읽기 */
class FineGridTest {

    private static final double X = 948000;
    private static final double Y = 1933000;

    @TempDir
    Path dir;

    /** 1km x 1km 안에 서쪽 50m 에서 동쪽으로 5% 오르막인 표고점·등고선 */
    private static Grid slope() {
        List<Spot> spots = new ArrayList<>();
        for (int x = 0; x <= 1000; x += 100) {
            for (int y = 0; y <= 1000; y += 100) {
                spots.add(new Spot(X + x, Y + y, 50 + x * 0.05));
            }
        }
        return Grid.build(spots, List.of(new Contour(new double[] {X + 500, Y, X + 500, Y + 1000}, new int[] {0}, 75)));
    }

    /** 둘레 4km 가 모두 100m 높이인 90m 격자 */
    private static DemGrid flat100() {
        float[] v = new float[60 * 60];
        Arrays.fill(v, 100);
        return new DemGrid("coarse", 60, 60, X - 2000, Y + 3000, 90, v);
    }

    @Test
    void 표고점_사이를_고르게_채운다() {
        Grid g = slope();
        assertEquals(50 + 333 * 0.05, g.at(X + 333, Y + 450), 0.4);
        assertNull(g.at(X + 1400, Y + 500)); // 자료에서 300m 넘게 떨어진 곳은 만들지 않는다
    }

    @Test
    void 자료_끝에서_공개DEM과_끊기지_않게_잇는다() {
        Grid g = slope();
        double inside = g.at(X + 500, Y + 500);
        DemGrid coarse = flat100();
        g.blendEdge(coarse);
        assertEquals(inside, g.at(X + 500, Y + 500), 1e-9); // 안쪽은 그대로

        // 서쪽 밖(100m 높이)에서 안(50m)으로 25m 씩 걸어도 한 번에 크게 바뀌지 않는다
        Double before = null;
        int fine = 0;
        for (double x = X - 500; x <= X + 500; x += 25) {
            Double v = g.at(x, Y + 500);
            fine += v != null ? 1 : 0;
            double h = v != null ? v : coarse.elevation(x, Y + 500);
            if (before != null) {
                assertTrue(Math.abs(h - before) < 6, "끊긴 곳: " + (x - X) + "m, " + before + " → " + h);
            }
            before = h;
        }
        assertTrue(fine > 25);
    }

    @Test
    void 저장한_격자를_서버가_그대로_읽고_촘촘한_것을_먼저_쓴다() throws Exception {
        Grid g = slope();
        Path file = dir.resolve("fine.asc");
        g.write(file);
        DemGrid read = DemGrid.read(file);
        assertEquals(10, read.cellSize());
        for (double[] p : new double[][] {{X + 123, Y + 456}, {X + 871, Y + 33}, {X - 100, Y + 700}}) {
            assertEquals(g.at(p[0], p[1]), read.elevation(p[0], p[1]), 0.006);
        }
        assertNull(read.elevation(X + 1400, Y + 500));

        ElevationService service = new ElevationService(List.of(flat100(), read), null, false);
        LatLng inside = UtmK.toWgs84(X + 500, Y + 500);
        LatLng outside = UtmK.toWgs84(X + 1800, Y + 500);
        List<Double> h = service.elevations(List.of(inside, outside));
        assertEquals(75, h.get(0), 0.1);
        assertEquals(100, h.get(1), 1e-6);
    }

    @Test
    void 잘못된_asc는_이유를_알려준다() throws Exception {
        Path file = Files.writeString(dir.resolve("bad.asc"), "ncols 2\nnrows 2\n");
        assertNotNull(assertThrows(IOException.class, () -> DemGrid.read(file)).getMessage());
        Files.writeString(file, "ncols 2\nnrows 1\nxllcenter 0\nyllcenter 0\ncellsize 10\nNODATA_value -9999\n1\n");
        assertTrue(assertThrows(IOException.class, () -> DemGrid.read(file)).getMessage().contains("칸 수"));
    }
}
