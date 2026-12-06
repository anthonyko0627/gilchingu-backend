package com.gilchingu.place;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.gilchingu.common.ApiException;
import com.gilchingu.config.GilchinguProperties;

/**
 * 카카오 로컬 API - 키워드로 장소 검색.
 * https://developers.kakao.com/docs/latest/ko/local/dev-guide#search-by-keyword
 */
@Component
public class KakaoLocalClient {

    private final RestClient restClient;
    private final GilchinguProperties properties;
    private final com.gilchingu.area.ServiceRegion region;

    public KakaoLocalClient(RestClient.Builder builder, GilchinguProperties properties, com.gilchingu.area.ServiceRegion region) {
        this.region = region;
        this.restClient = builder.baseUrl("https://dapi.kakao.com").build();
        this.properties = properties;
    }

    public List<PlaceResponse> searchKeyword(String query, Double lat, Double lng) {
        String key = properties.kakao().restApiKey();
        if (key == null || key.isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "KAKAO_KEY_MISSING",
                    "장소 검색 키(KAKAO_REST_API_KEY)가 설정되지 않았어요.");
        }
        double[] box = region.box();
        String rect = box[1] + "," + box[0] + "," + box[3] + "," + box[2];

        KakaoKeywordResponse body;
        try {
            body = restClient.get()
                    .uri(uri -> {
                        uri.path("/v2/local/search/keyword.json")
                                .queryParam("query", query)
                                .queryParam("rect", rect)
                                .queryParam("size", 15);
                        // 위치는 거리(distanceM)를 받으려고만 보낸다. 정렬은 정확도순(기본):
                        // 가까운 순이면 "평촌역"을 찾을 때 역보다 주변 가게("OO 평촌역점")가 먼저 나온다.
                        if (lat != null && lng != null) {
                            uri.queryParam("x", lng).queryParam("y", lat);
                        }
                        return uri.build();
                    })
                    .header("Authorization", "KakaoAK " + key)
                    .retrieve()
                    .body(KakaoKeywordResponse.class);
        } catch (RestClientException e) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "PLACE_SEARCH_FAILED",
                    "장소 검색에 실패했어요. 잠시 후 다시 시도해 주세요.");
        }
        if (body == null || body.documents() == null) {
            return List.of();
        }
        // 사각형 안이어도 안양시 밖(군포·의왕 등) 장소는 뺀다
        return body.documents().stream().map(KakaoDocument::toResponse)
                .filter(p -> region.contains(p.lat(), p.lng())).toList();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record KakaoKeywordResponse(List<KakaoDocument> documents) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record KakaoDocument(
            String id,
            @JsonProperty("place_name") String placeName,
            @JsonProperty("category_name") String categoryName,
            @JsonProperty("address_name") String addressName,
            @JsonProperty("road_address_name") String roadAddressName,
            String x,
            String y,
            String distance
    ) {
        PlaceResponse toResponse() {
            Integer d = (distance == null || distance.isBlank()) ? null : Integer.valueOf(distance);
            String category = categoryName == null ? "" : categoryName.substring(categoryName.lastIndexOf('>') + 1).trim();
            return new PlaceResponse(id, placeName, category, addressName, roadAddressName,
                    Double.parseDouble(y), Double.parseDouble(x), d);
        }
    }
}
