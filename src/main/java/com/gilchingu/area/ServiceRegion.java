package com.gilchingu.area;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gilchingu.config.GilchinguProperties;
import com.gilchingu.route.GeoUtils;
import com.gilchingu.route.LatLng;

/**
 * 서비스 지원 지역 (MVP: 경기도 안양시).
 *
 * 안양시 실제 행정 경계(GeoJSON 다각형)로 안·밖을 판단한다. 경계선 위나 바로 바깥(edgeMarginM 안)도 안으로 본다
 * (역 출구·건물 입구가 경계에 걸친 경우). 경계 파일이 없으면 설정의 사각형으로 판단한다.
 *
 * 경계 데이터: © OpenStreetMap 기여자 (ODbL), src/main/resources/geo/anyang-boundary.geojson
 */
@Component
public class ServiceRegion {

    private static final Logger log = LoggerFactory.getLogger(ServiceRegion.class);

    /** 다각형 하나: 바깥 고리와 구멍들. 점은 {경도, 위도} */
    record Polygon(List<double[]> outer, List<List<double[]>> holes) {
    }

    private final List<Polygon> polygons;
    private final double edgeMarginM;
    private final double minLat;
    private final double maxLat;
    private final double minLng;
    private final double maxLng;

    @Autowired
    public ServiceRegion(GilchinguProperties properties, ResourceLoader resourceLoader, ObjectMapper mapper) {
        this(load(properties.serviceArea(), resourceLoader, mapper), properties.serviceArea());
    }

    ServiceRegion(List<Polygon> polygons, GilchinguProperties.ServiceArea fallback) {
        this.polygons = List.copyOf(polygons);
        this.edgeMarginM = fallback.edgeMarginM();
        if (polygons.isEmpty()) {
            minLat = fallback.minLat();
            maxLat = fallback.maxLat();
            minLng = fallback.minLng();
            maxLng = fallback.maxLng();
        } else {
            double a = 90, b = -90, c = 180, d = -180;
            for (Polygon p : polygons) {
                for (double[] pt : p.outer()) {
                    a = Math.min(a, pt[1]);
                    b = Math.max(b, pt[1]);
                    c = Math.min(c, pt[0]);
                    d = Math.max(d, pt[0]);
                }
            }
            minLat = a;
            maxLat = b;
            minLng = c;
            maxLng = d;
        }
    }

    public boolean contains(double lat, double lng) {
        // 사각형 범위 + 여유로 먼저 거른다 (위도 1도 ≈ 111km)
        double marginDeg = edgeMarginM / 111_000 * 2;
        if (lat < minLat - marginDeg || lat > maxLat + marginDeg || lng < minLng - marginDeg || lng > maxLng + marginDeg) {
            return false;
        }
        if (polygons.isEmpty()) {
            return lat >= minLat && lat <= maxLat && lng >= minLng && lng <= maxLng;
        }
        for (Polygon p : polygons) {
            if (inRing(p.outer(), lat, lng) && p.holes().stream().noneMatch(h -> inRing(h, lat, lng))) {
                return true;
            }
        }
        return edgeMarginM > 0 && nearEdge(new LatLng(lat, lng));
    }

    public boolean contains(LatLng p) {
        return contains(p.lat(), p.lng());
    }

    /** 경계를 감싸는 사각형 {minLat, minLng, maxLat, maxLng} (외부 검색 범위용) */
    public double[] box() {
        return new double[] {minLat, minLng, maxLat, maxLng};
    }

    public boolean hasBoundary() {
        return !polygons.isEmpty();
    }

    /** 반직선 교차 수로 안·밖 판단 */
    private static boolean inRing(List<double[]> ring, double lat, double lng) {
        boolean inside = false;
        for (int i = 0, j = ring.size() - 1; i < ring.size(); j = i++) {
            double xi = ring.get(i)[0], yi = ring.get(i)[1];
            double xj = ring.get(j)[0], yj = ring.get(j)[1];
            if ((yi > lat) != (yj > lat) && lng < (xj - xi) * (lat - yi) / (yj - yi) + xi) {
                inside = !inside;
            }
        }
        return inside;
    }

    private boolean nearEdge(LatLng p) {
        for (Polygon poly : polygons) {
            List<double[]> ring = poly.outer();
            for (int i = 1; i < ring.size(); i++) {
                LatLng a = new LatLng(ring.get(i - 1)[1], ring.get(i - 1)[0]);
                LatLng b = new LatLng(ring.get(i)[1], ring.get(i)[0]);
                if (GeoUtils.distanceToSegmentM(p, a, b) <= edgeMarginM) {
                    return true;
                }
            }
        }
        return false;
    }

    // ---------- GeoJSON 읽기 ----------

    private static List<Polygon> load(GilchinguProperties.ServiceArea config, ResourceLoader loader, ObjectMapper mapper) {
        String location = config.boundary();
        if (location == null || location.isBlank()) {
            log.info("지원 지역 경계 파일이 설정되지 않아 사각형으로 판단해요.");
            return List.of();
        }
        Resource resource = loader.getResource(location);
        if (!resource.exists()) {
            log.warn("지원 지역 경계 파일 {} 이 없어서 사각형으로 판단해요.", location);
            return List.of();
        }
        try (InputStream in = resource.getInputStream()) {
            List<Polygon> polygons = parse(mapper.readTree(in));
            log.info("지원 지역 경계를 읽었어요: {} (다각형 {}개)", location, polygons.size());
            return polygons;
        } catch (IOException | RuntimeException e) {
            log.warn("지원 지역 경계 파일 {} 을 읽지 못해 사각형으로 판단해요: {}", location, e.getMessage());
            return List.of();
        }
    }

    /** FeatureCollection / Feature / Polygon / MultiPolygon 을 읽는다 */
    static List<Polygon> parse(JsonNode node) {
        List<Polygon> result = new ArrayList<>();
        String type = node.path("type").asText();
        switch (type) {
            case "FeatureCollection" -> node.path("features").forEach(f -> result.addAll(parse(f)));
            case "Feature" -> result.addAll(parse(node.path("geometry")));
            case "Polygon" -> result.add(polygon(node.path("coordinates")));
            case "MultiPolygon" -> node.path("coordinates").forEach(c -> result.add(polygon(c)));
            default -> {
            }
        }
        return result;
    }

    private static Polygon polygon(JsonNode rings) {
        List<double[]> outer = ring(rings.get(0));
        List<List<double[]>> holes = new ArrayList<>();
        for (int i = 1; i < rings.size(); i++) {
            holes.add(ring(rings.get(i)));
        }
        return new Polygon(outer, holes);
    }

    private static List<double[]> ring(JsonNode coords) {
        List<double[]> ring = new ArrayList<>();
        coords.forEach(c -> ring.add(new double[] {c.get(0).asDouble(), c.get(1).asDouble()}));
        return ring;
    }
}
