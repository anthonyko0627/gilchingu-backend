package com.gilchingu.route;

import java.util.List;

/**
 * 경로 검색 결과.
 * noMatchingRoute 가 true 이면 조건에 맞는 길이 하나도 없다는 뜻이다 (화면: "조건에 맞는 길이 없어요").
 */
public record RouteSearchResponse(boolean noMatchingRoute, List<Route> routes) {

    public record Route(
            String id,
            String label,
            boolean recommended,
            boolean meetsCondition,
            int distanceM,
            int durationMin,
            int maxSlopeLevel,
            int stairsCount,
            List<String> warnings,
            List<Section> sections,
            List<double[]> path,
            List<Step> steps
    ) {
    }

    /**
     * 경사 구간. estimated 가 true 이면 고도 데이터로 추정한 값이다
     * (실측·제보로 확인된 구간은 false 로 내려줄 예정).
     */
    public record Section(int level, int distanceM, boolean estimated) {
    }

    /** 구간 안내 문장 (T맵 안내 문구) */
    public record Step(String description, int distanceM, String facility) {
    }
}
