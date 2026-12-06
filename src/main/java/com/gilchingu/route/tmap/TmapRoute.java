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
        List<Facility> facilities,
        List<Structure> structures
) {
    public TmapRoute(String searchOption, List<LatLng> path, int totalDistanceM, int totalTimeSec, int stairsCount,
                     List<Step> steps, List<Facility> facilities) {
        this(searchOption, path, totalDistanceM, totalTimeSec, stairsCount, steps, facilities, List.of());
    }

    /**
     * 땅 위에 떠 있거나 땅 밑을 지나는 구간 (교량·터널·고가·육교·지하보도).
     * 고도 데이터는 그 자리의 "땅" 높이(강바닥 등)라서, 이 구간은 경사를 따로 처리한다.
     * startM·endM: 경로 시작점부터 path 를 따라 잰 거리(m)
     */
    public record Structure(String facilityType, double startM, double endM) {
        /** 강·도로 위를 건너는 구조물: 양 끝 접속부도 고도 데이터가 흐릿하다 */
        public boolean spansOver() {
            return TmapPedestrianClient.FACILITY_BRIDGE.equals(facilityType)
                    || TmapPedestrianClient.FACILITY_ELEVATED.equals(facilityType);
        }
    }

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
