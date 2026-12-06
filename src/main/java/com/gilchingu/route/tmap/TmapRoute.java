package com.gilchingu.route.tmap;

import java.util.List;

import com.gilchingu.route.LatLng;
import com.gilchingu.route.RouteSearchResponse.Step;

/** T맵 보행자 경로 한 개를 정리한 값 */
public record TmapRoute(
        String searchOption,
        List<LatLng> path,
        int totalDistanceM,
        int totalTimeSec,
        int stairsCount,
        List<Step> steps,
        List<Facility> facilities
) {
    /**
     * 경로 위 특별한 시설 구간 (계단·육교·지하보도). point 는 그 구간의 가운데 점.
     * facilityType: 12 육교, 14 지하보도, 17 계단
     */
    public record Facility(String facilityType, LatLng point) {
        public boolean isStairs() {
            return TmapPedestrianClient.FACILITY_STAIRS.equals(facilityType);
        }

        /** 오르내려야 하는 건널목 (육교·지하보도): 엘리베이터가 있어야 휠체어로 지날 수 있다 */
        public boolean isVerticalCrossing() {
            return TmapPedestrianClient.FACILITY_OVERPASS.equals(facilityType)
                    || TmapPedestrianClient.FACILITY_UNDERPASS.equals(facilityType);
        }
    }
}
