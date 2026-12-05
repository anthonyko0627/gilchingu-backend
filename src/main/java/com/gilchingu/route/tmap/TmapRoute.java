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
        List<Step> steps
) {
}
