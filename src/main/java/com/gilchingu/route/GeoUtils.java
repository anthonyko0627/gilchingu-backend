package com.gilchingu.route;

import java.util.ArrayList;
import java.util.List;

public final class GeoUtils {

    private static final double EARTH_RADIUS_M = 6_371_000;

    private GeoUtils() {
    }

    /** 두 점 사이 거리(m), 하버사인 공식 */
    public static double distanceM(LatLng a, LatLng b) {
        double dLat = Math.toRadians(b.lat() - a.lat());
        double dLng = Math.toRadians(b.lng() - a.lng());
        double h = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(a.lat())) * Math.cos(Math.toRadians(b.lat()))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * EARTH_RADIUS_M * Math.asin(Math.sqrt(h));
    }

    /**
     * 경로 선 위에 intervalM 간격으로 점을 다시 찍는다. 처음과 끝 점은 항상 들어간다.
     * 고도를 일정한 간격으로 재야 구간별 경사를 비교할 수 있다.
     */
    public static List<LatLng> resample(List<LatLng> path, double intervalM) {
        List<LatLng> result = new ArrayList<>();
        if (path.isEmpty()) {
            return result;
        }
        result.add(path.get(0));
        double carried = 0; // 직전 샘플 이후 지나온 거리
        for (int i = 1; i < path.size(); i++) {
            LatLng from = path.get(i - 1);
            LatLng to = path.get(i);
            double segment = distanceM(from, to);
            if (segment == 0) {
                continue;
            }
            double pos = intervalM - carried; // 이 선분 안에서 다음 샘플 위치
            while (pos <= segment) {
                double t = pos / segment;
                result.add(new LatLng(from.lat() + (to.lat() - from.lat()) * t,
                        from.lng() + (to.lng() - from.lng()) * t));
                pos += intervalM;
            }
            carried = segment - (pos - intervalM);
        }
        LatLng last = path.get(path.size() - 1);
        if (distanceM(result.get(result.size() - 1), last) > 1) {
            result.add(last);
        }
        return result;
    }
}
