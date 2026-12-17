package com.gilchingu.barrier;

import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.databind.JsonNode;
import com.gilchingu.common.ApiException;

/**
 * OpenStreetMap Overpass API. 관리자가 가져오기를 누를 때만 부른다 (경로 검색 때는 부르지 않음).
 * 공용 서버는 자주 붐비므로(502 "at capacity") 설정한 서버들을 차례로 시도한다.
 * 가져오면 전에 넣은 장벽을 지우고 새로 넣으므로, 오래됐거나 일부만 온 자료는 쓰지 않고 다음 서버로 넘어간다.
 */
@Component
public class OverpassClient {

    private static final Logger log = LoggerFactory.getLogger(OverpassClient.class);

    private final RestClient restClient;
    private final List<String> urls;
    private final Duration maxAge;

    public OverpassClient(RestClient.Builder builder,
                          @Value("${gilchingu.osm.overpass-urls:https://overpass-api.de/api/interpreter,"
                                  + "https://maps.mail.ru/osm/tools/overpass/api/interpreter,"
                                  + "https://overpass.private.coffee/api/interpreter}") String urls,
                          @Value("${gilchingu.osm.max-age-days:7}") int maxAgeDays) {
        this.maxAge = Duration.ofDays(maxAgeDays);
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(90));
        this.restClient = builder.requestFactory(factory)
                .defaultHeader("User-Agent", "gilchingu-backend")
                .build();
        this.urls = Arrays.stream(urls.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    public JsonNode query(String overpassQuery) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("data", overpassQuery);
        for (String url : urls) {
            try {
                JsonNode body = restClient.post()
                        .uri(url)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .accept(MediaType.APPLICATION_JSON)
                        .body(form)
                        .retrieve()
                        .body(JsonNode.class);
                String problem = problem(body);
                if (problem == null) {
                    return body;
                }
                log.warn("Overpass {} 응답을 쓰지 않고 다음 서버로 넘어가요: {}", url, problem);
            } catch (RestClientException e) {
                log.warn("Overpass {} 실패, 다음 서버로 넘어가요: {}", url, e.getMessage());
            }
        }
        throw new ApiException(HttpStatus.BAD_GATEWAY, "OSM_FETCH_FAILED",
                "OpenStreetMap 서버가 모두 붐벼서 가져오지 못했어요. 1~2분 뒤 다시 시도해 주세요.");
    }

    /** 쓰면 안 되는 응답이면 이유, 괜찮으면 null */
    private String problem(JsonNode body) {
        if (body == null || !body.has("elements")) {
            return "elements 가 없음";
        }
        // 시간·메모리 초과면 200 으로 그때까지 찾은 일부만 보낸다
        String remark = body.path("remark").asText("");
        if (remark.contains("error")) {
            return "일부만 온 자료 (" + remark + ")";
        }
        String base = body.path("osm3s").path("timestamp_osm_base").asText("");
        try {
            return Instant.parse(base).isBefore(Instant.now().minus(maxAge)) ? "오래된 자료 (" + base + ")" : null;
        } catch (DateTimeParseException e) {
            return "자료 시점을 알 수 없음 (" + base + ")";
        }
    }
}
