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
     * 점에서 선분까지 가장 가까운 거리(m). 짧은 거리라 그 근처를 평면으로 보고 계산한다.
     */
    public static double distanceToSegmentM(LatLng p, LatLng a, LatLng b) {
        double mPerDegLat = 111_195;
        double mPerDegLng = 111_195 * Math.cos(Math.toRadians(p.lat()));
        double ax = (a.lng() - p.lng()) * mPerDegLng;
        double ay = (a.lat() - p.lat()) * mPerDegLat;
        double bx = (b.lng() - p.lng()) * mPerDegLng;
        double by = (b.lat() - p.lat()) * mPerDegLat;
        double dx = bx - ax;
        double dy = by - ay;
        double lengthSq = dx * dx + dy * dy;
        double t = lengthSq == 0 ? 0 : Math.max(0, Math.min(1, -(ax * dx + ay * dy) / lengthSq));
        double x = ax + t * dx;
        double y = ay + t * dy;
        return Math.sqrt(x * x + y * y);
    }

    /** 점에서 경로 선까지 가장 가까운 거리(m) */
    public static double distanceToPathM(LatLng p, List<LatLng> path) {
        if (path.isEmpty()) {
            return Double.MAX_VALUE;
        }
        if (path.size() == 1) {
            return distanceM(p, path.get(0));
        }
        double min = Double.MAX_VALUE;
        for (int i = 1; i < path.size(); i++) {
            min = Math.min(min, distanceToSegmentM(p, path.get(i - 1), path.get(i)));
        }
        return min;
    }

    /** 경로 전체를 감싸는 사각형 [minLat, maxLat, minLng, maxLng] 을 marginM 만큼 넓혀서 */
    public static double[] boundingBox(List<LatLng> points, double marginM) {
        double minLat = Double.MAX_VALUE, maxLat = -Double.MAX_VALUE, minLng = Double.MAX_VALUE, maxLng = -Double.MAX_VALUE;
        for (LatLng p : points) {
            minLat = Math.min(minLat, p.lat());
            maxLat = Math.max(maxLat, p.lat());
            minLng = Math.min(minLng, p.lng());
            maxLng = Math.max(maxLng, p.lng());
        }
        double dLat = marginM / 111_195;
        double dLng = marginM / (111_195 * Math.cos(Math.toRadians((minLat + maxLat) / 2)));
        return new double[] {minLat - dLat, maxLat + dLat, minLng - dLng, maxLng + dLng};
    }

    /**
     * 경로 선 위에 intervalM 간격으로 점을 다시 찍는다. 처음과 끝 점은 항상 들어간다.
     * 고도를 일정한 간격으로 재야 구간별 경사를 비교할 수 있다.
     */
    /** 선을 따라 잰 전체 길이(m) */
    public static double length(List<LatLng> path) {
        double total = 0;
        for (int i = 1; i < path.size(); i++) {
            total += distanceM(path.get(i - 1), path.get(i));
        }
        return total;
    }

    /** 선을 따라 distanceM 만큼 간 지점 (선 길이를 넘으면 끝점) */
    public static LatLng pointAlong(List<LatLng> path, double distanceM) {
        double left = distanceM;
        for (int i = 1; i < path.size(); i++) {
            LatLng from = path.get(i - 1);
            LatLng to = path.get(i);
            double segment = distanceM(from, to);
            if (segment > 0 && left <= segment) {
                double t = left / segment;
                return new LatLng(from.lat() + (to.lat() - from.lat()) * t, from.lng() + (to.lng() - from.lng()) * t);
            }
            left -= segment;
        }
        return path.get(path.size() - 1);
    }

    /** {@link #resample} 로 찍은 점마다 처음부터 걸어온 거리(m). 마지막 점은 totalM */
    public static double[] resampledDistances(int count, double intervalM, double totalM) {
        double[] along = new double[count];
        for (int i = 0; i < count; i++) {
            along[i] = i == count - 1 ? totalM : Math.min(i * intervalM, totalM);
        }
        return along;
    }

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
