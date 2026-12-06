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

    private RouteBarrierAnalyzer() {
    }

    /** 장벽 한 건 (DB 엔티티와 떼어 놓아서 테스트하기 쉽게) */
    public record BarrierPoint(Long id, BarrierType type, String placeName, LatLng point, boolean available,
                               String detail, String source) {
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
                .filter(b -> GeoUtils.distanceToPathM(b.point(), path) <= nearRouteM)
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
}
