package com.gilchingu.route.tmap;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.databind.JsonNode;
import com.gilchingu.common.ApiException;
import com.gilchingu.config.GilchinguProperties;
import com.gilchingu.route.LatLng;
import com.gilchingu.route.RouteSearchResponse.Step;

/**
 * T맵 보행자 경로 API.
 * https://openapi.sk.com (TMAP > 보행자 경로안내)
 *
 * searchOption: 0 추천, 4 추천+대로우선, 10 최단, 30 최단거리+계단제외
 */
@Component
public class TmapPedestrianClient {

    public static final String OPTION_RECOMMEND = "0";
    public static final String OPTION_SHORTEST = "10";
    public static final String OPTION_NO_STAIRS = "30";

    /** T맵 facilityType: 17 = 계단 */
    private static final String FACILITY_STAIRS = "17";

    private final RestClient restClient;
    private final GilchinguProperties properties;

    public TmapPedestrianClient(RestClient.Builder builder, GilchinguProperties properties) {
        this.restClient = builder.baseUrl("https://apis.openapi.sk.com").build();
        this.properties = properties;
    }

    public TmapRoute route(LatLng origin, String originName, LatLng destination, String destinationName,
                           String searchOption) {
        String key = properties.tmap().appKey();
        if (key == null || key.isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "TMAP_KEY_MISSING",
                    "경로 검색 키(TMAP_APP_KEY)가 설정되지 않았어요.");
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
        return parse(json, searchOption);
    }

    public static TmapRoute parse(JsonNode json, String searchOption) {
        List<LatLng> path = new ArrayList<>();
        List<Step> steps = new ArrayList<>();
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
                for (JsonNode coord : geometry.path("coordinates")) {
                    LatLng p = new LatLng(coord.get(1).asDouble(), coord.get(0).asDouble());
                    if (path.isEmpty() || !path.get(path.size() - 1).equals(p)) {
                        path.add(p);
                    }
                }
                String facility = props.path("facilityType").asText("");
                if (FACILITY_STAIRS.equals(facility)) {
                    stairs++;
                }
                steps.add(new Step(props.path("description").asText(""), props.path("distance").asInt(), facility));
            }
        }
        return new TmapRoute(searchOption, path, totalDistance, totalTime, stairs, steps);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
