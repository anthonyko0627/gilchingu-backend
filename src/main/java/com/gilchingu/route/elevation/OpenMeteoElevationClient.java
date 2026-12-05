package com.gilchingu.route.elevation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.gilchingu.common.ApiException;
import com.gilchingu.route.LatLng;

/**
 * Open-Meteo Elevation API (무료, 비상업).
 * https://open-meteo.com/en/docs/elevation-api
 * 한 번에 최대 100개 좌표까지 물어볼 수 있다.
 */
@Component
public class OpenMeteoElevationClient {

    private static final int MAX_PER_CALL = 100;

    private final RestClient restClient;

    public OpenMeteoElevationClient(RestClient.Builder builder) {
        this.restClient = builder.baseUrl("https://api.open-meteo.com").build();
    }

    public List<Double> elevations(List<LatLng> points) {
        List<Double> result = new ArrayList<>(points.size());
        for (int from = 0; from < points.size(); from += MAX_PER_CALL) {
            List<LatLng> chunk = points.subList(from, Math.min(points.size(), from + MAX_PER_CALL));
            String lats = chunk.stream().map(p -> String.format(Locale.ROOT, "%.6f", p.lat())).collect(Collectors.joining(","));
            String lngs = chunk.stream().map(p -> String.format(Locale.ROOT, "%.6f", p.lng())).collect(Collectors.joining(","));
            ElevationResponse body;
            try {
                body = restClient.get()
                        .uri(uri -> uri.path("/v1/elevation")
                                .queryParam("latitude", lats)
                                .queryParam("longitude", lngs)
                                .build())
                        .retrieve()
                        .body(ElevationResponse.class);
            } catch (RestClientException e) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "ELEVATION_FAILED",
                        "경사 정보를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.");
            }
            if (body == null || body.elevation() == null || body.elevation().size() != chunk.size()) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "ELEVATION_FAILED",
                        "경사 정보를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.");
            }
            result.addAll(body.elevation());
        }
        return result;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ElevationResponse(List<Double> elevation) {
    }
}
