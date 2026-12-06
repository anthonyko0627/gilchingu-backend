package com.gilchingu.route.elevation;

import java.time.Duration;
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
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

/**
 * Open-Meteo Elevation API (무료, 비상업).
 * https://open-meteo.com/en/docs/elevation-api
 * 한 번에 최대 100개 좌표까지 물어볼 수 있다.
 * 땅 높이는 바뀌지 않으므로 좌표별로 기억해 두고, 처음 보는 좌표만 묻는다.
 */
@Component
public class OpenMeteoElevationClient {

    private static final int MAX_PER_CALL = 100;

    private final RestClient restClient;
    private final Cache<String, Double> cache = Caffeine.newBuilder()
            .maximumSize(300_000)
            .expireAfterAccess(Duration.ofDays(30))
            .build();

    public OpenMeteoElevationClient(RestClient.Builder builder) {
        this.restClient = builder.baseUrl("https://api.open-meteo.com").build();
    }

    public List<Double> elevations(List<LatLng> points) {
        Double[] result = new Double[points.size()];
        List<Integer> missing = new ArrayList<>();
        for (int i = 0; i < points.size(); i++) {
            result[i] = cache.getIfPresent(key(points.get(i)));
            if (result[i] == null) {
                missing.add(i);
            }
        }
        for (int from = 0; from < missing.size(); from += MAX_PER_CALL) {
            List<Integer> chunk = missing.subList(from, Math.min(missing.size(), from + MAX_PER_CALL));
            List<Double> fetched = fetch(chunk.stream().map(points::get).toList());
            for (int j = 0; j < chunk.size(); j++) {
                int index = chunk.get(j);
                result[index] = fetched.get(j);
                cache.put(key(points.get(index)), fetched.get(j));
            }
        }
        return List.of(result);
    }

    private List<Double> fetch(List<LatLng> chunk) {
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
        if (body == null || body.elevation() == null || body.elevation().size() != chunk.size()
                || body.elevation().stream().anyMatch(e -> e == null)) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "ELEVATION_FAILED",
                    "경사 정보를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.");
        }
        return body.elevation();
    }

    /** 소수 6자리(약 0.1m)까지 같으면 같은 점 */
    private static String key(LatLng p) {
        return String.format(Locale.ROOT, "%.6f,%.6f", p.lat(), p.lng());
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ElevationResponse(List<Double> elevation) {
    }
}
