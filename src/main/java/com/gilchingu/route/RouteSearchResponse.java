package com.gilchingu.route;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * 경로 검색 결과.
 * noMatchingRoute 가 true 이면 조건에 맞는 길이 하나도 없다는 뜻이다 (화면: "조건에 맞는 길이 없어요").
 */
public record RouteSearchResponse(boolean noMatchingRoute, List<Route> routes) {

    /**
     * @param stairsCount 계단 수 (T맵 계단 구간 + T맵이 모르는 이동장벽 계단)
     * @param curbCount   단차(턱) 수 (이동장벽 데이터)
     * @param barriers    경로 위·근처 이동장벽 (지도에 표시)
     * @param penaltyM    추천 순서를 정할 때 거리에 더하는 값 (화면에는 보내지 않음)
     */
    public record Route(
            String id,
            String label,
            boolean recommended,
            boolean meetsCondition,
            int distanceM,
            int durationMin,
            int maxSlopeLevel,
            int stairsCount,
            int curbCount,
            List<String> warnings,
            List<Section> sections,
            List<double[]> path,
            List<Step> steps,
            List<RouteBarrier> barriers,
            @JsonIgnore int penaltyM
    ) {
        public Route withLabel(String label, boolean recommended) {
            return new Route(id, label, recommended, meetsCondition, distanceM, durationMin, maxSlopeLevel,
                    stairsCount, curbCount, warnings, sections, path, steps, barriers, penaltyM);
        }
    }

    /**
     * 경사 구간. estimated 가 true 이면 고도 데이터로 추정한 값,
     * false 이면 실측·제보로 확인된 경사가 들어간 구간이다.
     * caution 이 true 이면 평균으로는 이동 조건에 맞지만, 짧게 재면 조건보다 가파르게 나온 구간이다 (짧은 급경사일 수 있음).
     */
    public record Section(int level, int distanceM, boolean estimated, boolean caution) {
    }

    /** 구간 안내 문장 (T맵 안내 문구) */
    public record Step(String description, int distanceM, String facility) {
    }

    /** 경로 위 이동장벽 (barrier 테이블) */
    public record RouteBarrier(Long id, String type, String placeName, double lat, double lng, boolean available,
                               String detail, String source) {
    }
}
