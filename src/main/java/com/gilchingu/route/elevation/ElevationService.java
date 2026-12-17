package com.gilchingu.route.elevation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.gilchingu.address.UtmK;
import com.gilchingu.common.ApiException;
import com.gilchingu.config.GilchinguProperties;
import com.gilchingu.route.LatLng;

/**
 * 경로 위 지점들의 고도.
 * 1) 국토지리정보원 공개DEM(서버에 둔 .img 파일) 범위 안이면 그 값을 쓴다. 외부 호출 없음.
 *    격자가 여러 개면 촘촘한 것부터 본다 (예: 안양시 안은 10m, 밖은 90m).
 * 2) 범위 밖인 점만 Open-Meteo 로 묻는다.
 *
 * 공개DEM 은 90m 격자지만 고도가 실수(소수점)라서, 1m 단위로 끊기는 Open-Meteo 처럼
 * 평지에서 갑자기 급경사가 나오지 않는다.
 */
@Service
public class ElevationService {

    private static final Logger log = LoggerFactory.getLogger(ElevationService.class);

    private final List<DemGrid> grids;
    private final OpenMeteoElevationClient openMeteo;
    private final boolean openMeteoFallback;

    @Autowired
    public ElevationService(GilchinguProperties properties, OpenMeteoElevationClient openMeteo) {
        this.openMeteo = openMeteo;
        this.grids = finestFirst(load(properties.elevation() == null ? null : properties.elevation().demDir()));
        this.openMeteoFallback = properties.elevation() != null && properties.elevation().openMeteoFallback();
        if (grids.isEmpty() && !openMeteoFallback) {
            log.error("공개DEM 이 없고 Open-Meteo 대체도 꺼져 있어서 경사를 계산할 수 없어요. "
                    + "DEM_DIR 에 공개DEM(.img)을 넣거나, 개발 중이면 OPEN_METEO_FALLBACK=true 로 켜 주세요.");
        }
    }

    ElevationService(List<DemGrid> grids, OpenMeteoElevationClient openMeteo) {
        this(grids, openMeteo, true);
    }

    ElevationService(List<DemGrid> grids, OpenMeteoElevationClient openMeteo, boolean openMeteoFallback) {
        this.grids = finestFirst(grids);
        this.openMeteo = openMeteo;
        this.openMeteoFallback = openMeteoFallback;
    }

    public List<Double> elevations(List<LatLng> points) {
        Double[] result = new Double[points.size()];
        List<Integer> missing = new ArrayList<>();
        List<double[]> xy = grids.isEmpty() ? List.of() : UtmK.fromWgs84(points);
        for (int i = 0; i < points.size(); i++) {
            result[i] = grids.isEmpty() ? null : fromGrids(xy.get(i));
            if (result[i] == null) {
                missing.add(i);
            }
        }
        if (!missing.isEmpty() && !openMeteoFallback) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "ELEVATION_UNAVAILABLE",
                    "이 길의 경사 정보를 계산할 수 없어요. 잠시 후 다시 시도해 주세요.");
        }
        if (!missing.isEmpty()) {
            List<Double> fetched = openMeteo.elevations(missing.stream().map(points::get).toList());
            for (int j = 0; j < missing.size(); j++) {
                result[missing.get(j)] = fetched.get(j);
            }
        }
        return List.of(result);
    }

    /** 고도를 공개DEM 에서 읽을 수 있는지 (상태 확인용) */
    public boolean hasDem() {
        return !grids.isEmpty();
    }

    private Double fromGrids(double[] p) {
        for (DemGrid g : grids) {
            Double v = g.elevation(p[0], p[1]);
            if (v != null) {
                return v;
            }
        }
        return null;
    }

    private static List<DemGrid> finestFirst(List<DemGrid> grids) {
        return grids.stream().sorted(Comparator.comparingDouble(DemGrid::cellSize)).toList();
    }

    private static List<DemGrid> load(String dir) {
        if (dir == null || dir.isBlank()) {
            log.info("공개DEM 폴더가 설정되지 않았어요.");
            return List.of();
        }
        Path folder = Path.of(dir);
        if (!Files.isDirectory(folder)) {
            log.warn("공개DEM 폴더 {} 가 없어요. (README 의 '고도 데이터' 참고)",
                    folder.toAbsolutePath());
            return List.of();
        }
        List<DemGrid> loaded = new ArrayList<>();
        try (Stream<Path> files = Files.walk(folder)) {
            for (Path f : files.filter(ElevationService::isDem).sorted().toList()) {
                try {
                    DemGrid g = DemGrid.read(f);
                    loaded.add(g);
                    log.info("공개DEM {} 을 읽었어요: {}x{} 칸, {}m 격자", g.name(), g.width(), g.height(), g.cellSize());
                } catch (IOException e) {
                    log.warn("공개DEM {} 을 읽지 못해 건너뛰어요: {}", f, e.getMessage());
                }
            }
        } catch (IOException e) {
            log.warn("공개DEM 폴더 {} 를 읽지 못했어요: {}", folder, e.getMessage());
        }
        return List.copyOf(loaded);
    }

    private static boolean isDem(Path file) {
        String name = file.getFileName().toString().toLowerCase();
        return name.endsWith(".img") || name.endsWith(".asc");
    }
}
