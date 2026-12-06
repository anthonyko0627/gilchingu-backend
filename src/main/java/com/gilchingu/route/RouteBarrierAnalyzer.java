package com.gilchingu.route;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.gilchingu.barrier.BarrierType;
import com.gilchingu.route.RouteSearchResponse.RouteBarrier;
import com.gilchingu.route.tmap.TmapRoute;

/**
 * 이동장벽(barrier) 데이터로 경로를 살핀다.
 *
 * - 계단: T맵이 알려준 계단 + 경로 위의 계단 장벽(T맵 계단과 20m 안에 있으면 같은 계단으로 보고 한 번만 센다)
 *   선으로 된 계단(OSM)은 양 끝이 모두 경로 가까이 있고 경로와 나란할 때만 경로 위로 본다.
 *   (다리·둑길에서 옆으로 내려가는 계단처럼 경로에 붙어만 있는 계단은 세지 않는다)
 * - 단차: 경로 위의 단차 장벽. "단차 피함"이면 조건 위반
 * - 공사: 막힌 공사(이용 불가)는 누구에게나 조건 위반, 지나갈 수 있는 공사는 안내만
 * - 엘리베이터: 육교·지하보도마다 가까운 엘리베이터를 찾는다.
 *   "엘리베이터 우선"이면 쓸 수 있는 엘리베이터가 없는 육교·지하보도에 벌점을 줘서 추천 순서를 뒤로 미룬다.
 */
public final class RouteBarrierAnalyzer {

    /** T맵 계단과 이 거리 안의 계단 장벽은 같은 계단으로 본다. */
    static final double SAME_STAIRS_M = 20;
    /** 쓸 수 있는 엘리베이터가 없는 육교·지하보도 하나당 추천 순서에서 더하는 거리(m) */
    static final int NO_ELEVATOR_PENALTY_M = 300;
    /** 선 장벽이 경로와 이 각도 안으로 나란해야 경로 위로 본다 */
    static final double PARALLEL_MAX_DEG = 45;
    /** 이보다 짧은 선은 점처럼 본다 */
    static final double MIN_LINE_M = 3;

    private RouteBarrierAnalyzer() {
    }

    /** 장벽 한 건 (DB 엔티티와 떼어 놓아서 테스트하기 쉽게) */
    public record BarrierPoint(Long id, BarrierType type, String placeName, LatLng point, boolean available,
                               String detail, String source, LatLng from, LatLng to) {
        public BarrierPoint(Long id, BarrierType type, String placeName, LatLng point, boolean available,
                            String detail, String source) {
            this(id, type, placeName, point, available, detail, source, null, null);
        }

        RouteBarrier toResponse() {
            return new RouteBarrier(id, type.name(), placeName, point.lat(), point.lng(), available, detail, source);
        }
    }

    public record Condition(boolean avoidStairs, boolean avoidCurb, boolean preferElevator) {
    }

    public record Result(int stairsCount, int curbCount, boolean violatesCondition, int penaltyM,
                         List<String> warnings, List<RouteBarrier> barriers) {
    }

    public static Result analyze(TmapRoute route, List<BarrierPoint> barriers, Condition c, double nearRouteM,
                                 double elevatorSearchM) {
        List<LatLng> path = route.path();
        List<BarrierPoint> onRoute = barriers.stream()
                .filter(b -> b.type() != BarrierType.ELEVATOR)
                .filter(b -> onRoute(b, path, nearRouteM))
                .toList();
        List<TmapRoute.Facility> tmapStairs = route.facilities().stream().filter(TmapRoute.Facility::isStairs).toList();
        List<TmapRoute.Facility> crossings = route.facilities().stream()
                .filter(TmapRoute.Facility::isVerticalCrossing).toList();

        List<String> warnings = new ArrayList<>();
        List<BarrierPoint> shown = new ArrayList<>(onRoute);
        boolean violates = false;
        int penalty = 0;

        // 계단
        long extraStairs = onRoute.stream()
                .filter(b -> b.type() == BarrierType.STAIRS)
                .filter(b -> tmapStairs.stream().noneMatch(s -> GeoUtils.distanceM(s.point(), b.point()) <= SAME_STAIRS_M))
                .count();
        int stairs = route.stairsCount() + (int) extraStairs;
        if (stairs > 0) {
            warnings.add("계단 " + stairs + "곳 포함");
            violates |= c.avoidStairs();
        }

        // 단차
        int curbs = (int) onRoute.stream().filter(b -> b.type() == BarrierType.CURB).count();
        if (curbs > 0) {
            warnings.add("단차(턱) " + curbs + "곳 포함");
            violates |= c.avoidCurb();
        }

        // 공사
        long blocked = onRoute.stream().filter(b -> b.type() == BarrierType.CONSTRUCTION && !b.available()).count();
        long passable = onRoute.stream().filter(b -> b.type() == BarrierType.CONSTRUCTION && b.available()).count();
        if (blocked > 0) {
            warnings.add("공사로 막힌 곳 " + blocked + "곳");
            violates = true;
        }
        if (passable > 0) {
            warnings.add("공사 중인 곳 " + passable + "곳 (지나갈 수 있음)");
        }

        long etc = onRoute.stream().filter(b -> b.type() == BarrierType.ETC).count();
        if (etc > 0) {
            warnings.add("불편 신고된 곳 " + etc + "곳");
        }

        // 육교·지하보도의 엘리베이터
        List<BarrierPoint> elevators = barriers.stream().filter(b -> b.type() == BarrierType.ELEVATOR).toList();
        int noElevator = 0;
        int broken = 0;
        for (TmapRoute.Facility crossing : crossings) {
            List<BarrierPoint> near = elevators.stream()
                    .filter(e -> GeoUtils.distanceM(e.point(), crossing.point()) <= elevatorSearchM)
                    .sorted(Comparator.comparingDouble(e -> GeoUtils.distanceM(e.point(), crossing.point())))
                    .toList();
            shown.addAll(near);
            if (near.stream().noneMatch(BarrierPoint::available)) {
                noElevator++;
                if (!near.isEmpty()) {
                    broken++;
                }
            }
        }
        // 경로 바로 위의 고장 난 엘리베이터 (육교·지하보도가 아니어도 지하철 출구 등)
        elevators.stream()
                .filter(e -> !e.available())
                .filter(e -> GeoUtils.distanceToPathM(e.point(), path) <= nearRouteM)
                .filter(e -> !shown.contains(e))
                .forEach(shown::add);

        if (broken > 0) {
            warnings.add("엘리베이터 고장·점검 " + broken + "곳");
        }
        if (noElevator > 0 && c.preferElevator()) {
            int unknown = noElevator - broken;
            if (unknown > 0) {
                warnings.add("육교·지하보도 " + unknown + "곳에 엘리베이터 정보 없음");
            }
            penalty += noElevator * NO_ELEVATOR_PENALTY_M;
        }

        List<RouteBarrier> barrierList = shown.stream().distinct().map(BarrierPoint::toResponse).toList();
        return new Result(stairs, curbs, violates, penalty, warnings, barrierList);
    }

    /** 점 장벽은 경로에서 nearRouteM 안이면, 선 장벽은 양 끝이 모두 가깝고 경로와 나란하면 경로 위 */
    static boolean onRoute(BarrierPoint b, List<LatLng> path, double nearRouteM) {
        if (b.from() == null || b.to() == null || GeoUtils.distanceM(b.from(), b.to()) < MIN_LINE_M || path.size() < 2) {
            return GeoUtils.distanceToPathM(b.point(), path) <= nearRouteM;
        }
        if (GeoUtils.distanceToPathM(b.from(), path) > nearRouteM || GeoUtils.distanceToPathM(b.to(), path) > nearRouteM) {
            return false;
        }
        // 선 가운데에서 가장 가까운 경로 선분과 방향 비교 (올라가든 내려가든 상관없음)
        int nearest = 0;
        double best = Double.MAX_VALUE;
        for (int i = 1; i < path.size(); i++) {
            if (GeoUtils.distanceM(path.get(i - 1), path.get(i)) == 0) {
                continue;
            }
            double d = GeoUtils.distanceToSegmentM(b.point(), path.get(i - 1), path.get(i));
            if (d < best) {
                best = d;
                nearest = i;
            }
        }
        if (nearest == 0) {
            return true;
        }
        double angle = angleDeg(b.from(), b.to(), path.get(nearest - 1), path.get(nearest));
        return angle <= PARALLEL_MAX_DEG || angle >= 180 - PARALLEL_MAX_DEG;
    }

    /** 두 선(a1→a2, b1→b2)이 이루는 각도 0~180° */
    private static double angleDeg(LatLng a1, LatLng a2, LatLng b1, LatLng b2) {
        double cos = Math.cos(Math.toRadians((a1.lat() + b1.lat()) / 2));
        double ax = (a2.lng() - a1.lng()) * cos;
        double ay = a2.lat() - a1.lat();
        double bx = (b2.lng() - b1.lng()) * cos;
        double by = b2.lat() - b1.lat();
        double dot = ax * bx + ay * by;
        double len = Math.hypot(ax, ay) * Math.hypot(bx, by);
        return len == 0 ? 0 : Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, dot / len))));
    }
}
