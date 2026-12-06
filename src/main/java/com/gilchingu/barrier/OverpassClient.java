package com.gilchingu.barrier;

import java.time.Duration;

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
 * 공용 서버라 붐비면 잠시 뒤 다시 시도해야 한다.
 */
@Component
public class OverpassClient {

    private final RestClient restClient;

    public OverpassClient(RestClient.Builder builder,
                          @Value("${gilchingu.osm.overpass-url:https://overpass-api.de/api/interpreter}") String url) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(90));
        this.restClient = builder.baseUrl(url).requestFactory(factory)
                .defaultHeader("User-Agent", "gilchingu-backend")
                .build();
    }

    public JsonNode query(String overpassQuery) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("data", overpassQuery);
        try {
            JsonNode body = restClient.post()
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(JsonNode.class);
            if (body == null || !body.has("elements")) {
                throw new RestClientException("elements 없음");
            }
            return body;
        } catch (RestClientException e) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "OSM_FETCH_FAILED",
                    "OpenStreetMap 서버가 붐벼서 가져오지 못했어요. 1~2분 뒤 다시 시도해 주세요.");
        }
    }
}
