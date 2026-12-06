package com.gilchingu.address;

import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.databind.JsonNode;
import com.gilchingu.common.ApiException;
import com.gilchingu.config.GilchinguProperties;
import com.gilchingu.route.LatLng;

/**
 * 행정안전부 도로명주소 API.
 * - 검색 API: 주소 문자열 → 표준 도로명주소 + 건물 식별값
 *   https://business.juso.go.kr/addrlink/openApi/searchApi.do
 * - 좌표제공 API: 건물 식별값 → 출입구 좌표(UTM-K)
 *   https://business.juso.go.kr/addrlink/openApi/apiExprn.do (좌표제공 API)
 */
@Component
public class JusoClient {

    private final RestClient restClient;
    private final GilchinguProperties.Juso keys;

    public JusoClient(RestClient.Builder builder, GilchinguProperties properties) {
        this.restClient = builder.baseUrl("https://business.juso.go.kr").build();
        this.keys = properties.juso();
    }

    public boolean configured() {
        return keys != null && keys.configured();
    }

    /** 주소 검색 결과 첫 번째. 없으면 빈 값. */
    public Optional<JusoAddress> search(String keyword) {
        JsonNode json = call("/addrlink/addrLinkApi.do", uri -> uri
                .queryParam("confmKey", keys.searchKey())
                .queryParam("currentPage", 1)
                .queryParam("countPerPage", 1)
                .queryParam("keyword", keyword)
                .queryParam("resultType", "json"));
        JsonNode first = json.path("results").path("juso").path(0);
        if (first.isMissingNode() || first.isNull()) {
            return Optional.empty();
        }
        return Optional.of(new JusoAddress(first.path("roadAddr").asText(), first.path("admCd").asText(),
                first.path("rnMgtSn").asText(), first.path("udrtYn").asText(), first.path("buldMnnm").asText(),
                first.path("buldSlno").asText(), first.path("bdNm").asText("")));
    }

    /** 건물 출입구 좌표를 WGS84 로 바꿔서 준다. */
    public Optional<LatLng> coordinate(JusoAddress a) {
        JsonNode json = call("/addrlink/addrCoordApi.do", uri -> uri
                .queryParam("confmKey", keys.coordKey())
                .queryParam("admCd", a.admCd())
                .queryParam("rnMgtSn", a.rnMgtSn())
                .queryParam("udrtYn", a.udrtYn())
                .queryParam("buldMnnm", a.buldMnnm())
                .queryParam("buldSlno", a.buldSlno())
                .queryParam("resultType", "json"));
        JsonNode first = json.path("results").path("juso").path(0);
        String x = first.path("entX").asText("");
        String y = first.path("entY").asText("");
        if (x.isBlank() || y.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(UtmK.toWgs84(Double.parseDouble(x), Double.parseDouble(y)));
    }

    private JsonNode call(String path, java.util.function.Function<org.springframework.web.util.UriBuilder,
            org.springframework.web.util.UriBuilder> params) {
        JsonNode json;
        try {
            json = restClient.get().uri(uri -> params.apply(uri.path(path)).build()).retrieve().body(JsonNode.class);
        } catch (RestClientException e) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "ADDRESS_API_FAILED",
                    "주소 정보를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.");
        }
        if (json == null) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "ADDRESS_API_FAILED",
                    "주소 정보를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.");
        }
        String errorCode = json.path("results").path("common").path("errorCode").asText("0");
        if (!"0".equals(errorCode)) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "ADDRESS_API_FAILED",
                    "주소 정보를 불러오지 못했어요. (" + json.path("results").path("common").path("errorMessage").asText() + ")");
        }
        return json;
    }

    /** 검색 결과 한 건: 도로명주소, 좌표제공 API에 넘길 건물 식별값, 건물명(bdNm, 없으면 빈 값) */
    public record JusoAddress(String roadAddress, String admCd, String rnMgtSn, String udrtYn, String buldMnnm,
                              String buldSlno, String buildingName) {
    }
}
