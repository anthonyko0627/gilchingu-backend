package com.gilchingu.route.tmap;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.databind.JsonNode;
import com.gilchingu.common.ApiException;
import com.gilchingu.config.GilchinguProperties;
import com.gilchingu.route.GeoUtils;
import com.gilchingu.route.LatLng;
import com.gilchingu.route.RouteSearchResponse.Step;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

/**
 * T맵 보행자 경로 API.
 * https://openapi.sk.com (TMAP > 보행자 경로안내)
 *
 * searchOption: 0 추천, 4 추천+대로우선, 10 최단, 30 최단거리+계단제외
 * 같은 출발·도착·옵션은 gilchingu.tmap.cache-minutes 동안 다시 묻지 않는다 (무료 사용량 아끼기).
 */
@Component
public class TmapPedestrianClient {

    public static final String OPTION_RECOMMEND = "0";
    public static final String OPTION_SHORTEST = "10";
    public static final String OPTION_NO_STAIRS = "30";

    /** T맵 facilityType: 1 교량, 2 터널, 3 고가도로, 12 육교, 14 지하보도, 17 계단 */
    public static final String FACILITY_BRIDGE = "1";
    public static final String FACILITY_TUNNEL = "2";
    public static final String FACILITY_ELEVATED = "3";
    public static final String FACILITY_OVERPASS = "12";
    public static final String FACILITY_UNDERPASS = "14";
    public static final String FACILITY_STAIRS = "17";
    private static final Set<String> TRACKED_FACILITIES = Set.of(FACILITY_OVERPASS, FACILITY_UNDERPASS, FACILITY_STAIRS);
    /** 고도 데이터로 경사를 재면 안 되는 구간 */
    private static final Set<String> STRUCTURES = Set.of(FACILITY_BRIDGE, FACILITY_TUNNEL, FACILITY_ELEVATED,
            FACILITY_OVERPASS, FACILITY_UNDERPASS);

    private final RestClient restClient;
    private final GilchinguProperties properties;
    private final Cache<String, TmapRoute> cache;

    public TmapPedestrianClient(RestClient.Builder builder, GilchinguProperties properties) {
        this.restClient = builder.baseUrl("https://apis.openapi.sk.com").build();
        this.properties = properties;
        this.cache = Caffeine.newBuilder()
                .maximumSize(2_000)
                .expireAfterWrite(Duration.ofMinutes(Math.max(1, properties.tmap().cacheMinutes())))
                .build();
    }

    public TmapRoute route(LatLng origin, String originName, LatLng destination, String destinationName,
                           String searchOption) {
        String key = properties.tmap().appKey();
        if (key == null || key.isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "TMAP_KEY_MISSING",
                    "경로 검색 키(TMAP_APP_KEY)가 설정되지 않았어요.");
        }
        // 소수 5자리(약 1m)까지 같으면 같은 요청으로 본다
        String cacheKey = String.format(Locale.ROOT, "%.5f,%.5f>%.5f,%.5f:%s", origin.lat(), origin.lng(),
                destination.lat(), destination.lng(), searchOption);
        TmapRoute cached = cache.getIfPresent(cacheKey);
        if (cached != null) {
            return cached;
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("startX", origin.lng());
        body.put("startY", origin.lat());
        body.put("endX", destination.lng());
        body.put("endY", destination.lat());
        body.put("startName", encode(originName == null ? "출발지" : originName));
        body.put("endName", encode(destinationName == null ? "도착지" : destinationName));
        body.put("searchOption", searchOption);
        body.put("reqCoordType", "WGS84GEO");
        body.put("resCoordType", "WGS84GEO");

        JsonNode json;
        try {
            json = restClient.post()
                    .uri("/tmap/routes/pedestrian?version=1&format=json")
                    .header("appKey", key)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientException e) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "ROUTE_SEARCH_FAILED",
                    "경로를 찾지 못했어요. 출발지와 도착지를 확인해 주세요.");
        }
        TmapRoute route = parse(json, searchOption);
        if (!route.path().isEmpty()) {
            cache.put(cacheKey, route);
        }
        return route;
    }

    public static TmapRoute parse(JsonNode json, String searchOption) {
        List<LatLng> path = new ArrayList<>();
        List<Step> steps = new ArrayList<>();
        List<TmapRoute.Facility> facilities = new ArrayList<>();
        List<TmapRoute.Structure> structures = new ArrayList<>();
        double along = 0; // path 를 따라 지나온 거리
        int totalDistance = 0;
        int totalTime = 0;
        int stairs = 0;

        for (JsonNode feature : json.path("features")) {
            JsonNode geometry = feature.path("geometry");
            JsonNode props = feature.path("properties");
            String type = geometry.path("type").asText();

            if ("Point".equals(type)) {
                if (props.has("totalDistance")) {
                    totalDistance = props.path("totalDistance").asInt();
                    totalTime = props.path("totalTime").asInt();
                }
            } else if ("LineString".equals(type)) {
                double lineStart = along;
                List<LatLng> line = new ArrayList<>();
                for (JsonNode coord : geometry.path("coordinates")) {
                    LatLng p = new LatLng(coord.get(1).asDouble(), coord.get(0).asDouble());
                    line.add(p);
                    if (path.isEmpty() || !path.get(path.size() - 1).equals(p)) {
                        if (!path.isEmpty()) {
                            along += GeoUtils.distanceM(path.get(path.size() - 1), p);
                        }
                        path.add(p);
                    }
                }
                String facility = props.path("facilityType").asText("");
                if (STRUCTURES.contains(facility) && along > lineStart) {
                    structures.add(new TmapRoute.Structure(facility, lineStart, along));
                }
                if (FACILITY_STAIRS.equals(facility)) {
                    stairs++;
                }
                if (TRACKED_FACILITIES.contains(facility) && !line.isEmpty()) {
                    facilities.add(new TmapRoute.Facility(facility, line.get(line.size() / 2)));
                }
                steps.add(new Step(props.path("description").asText(""), props.path("distance").asInt(), facility));
            }
        }
        return new TmapRoute(searchOption, path, totalDistance, totalTime, stairs, steps, facilities, structures);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
