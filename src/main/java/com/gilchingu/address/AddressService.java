package com.gilchingu.address;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.gilchingu.common.ApiException;
import com.gilchingu.route.LatLng;

/**
 * 저장장소의 주소·좌표를 행안부 API 값으로 바꾼다 (데이터 명세: 저장장소는 행안부 값만 저장).
 * 카카오 검색 결과는 보여주기만 하고 저장하지 않는다.
 * 행안부 키가 없으면(개발 중) 화면에서 보낸 주소·좌표를 그대로 쓰고 fromJuso=false 로 알린다.
 */
@Service
public class AddressService {

    private static final Logger log = LoggerFactory.getLogger(AddressService.class);

    private final JusoClient jusoClient;

    public AddressService(JusoClient jusoClient) {
        this.jusoClient = jusoClient;
    }

    /**
     * @param address 도로명주소(없으면 지번주소). 비어 있으면 장소 이름으로 찾는다.
     */
    public NormalizedAddress normalize(String name, String address, double lat, double lng) {
        String keyword = address != null && !address.isBlank() ? address.trim() : (name == null ? "" : name.trim());
        if (!jusoClient.configured()) {
            log.debug("행안부 주소 API 키가 없어 받은 주소·좌표를 그대로 써요: {}", keyword);
            if (keyword.isBlank()) {
                throw addressNotFound();
            }
            return new NormalizedAddress(keyword, lat, lng, false);
        }
        if (keyword.isBlank()) {
            throw addressNotFound();
        }
        JusoClient.JusoAddress found = jusoClient.search(keyword).orElseThrow(AddressService::addressNotFound);
        LatLng coord = jusoClient.coordinate(found).orElseThrow(AddressService::addressNotFound);
        return new NormalizedAddress(found.roadAddress(), coord.lat(), coord.lng(), true);
    }

    private static ApiException addressNotFound() {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "ADDRESS_NOT_FOUND",
                "이 장소의 도로명주소를 찾지 못했어요. 주소가 있는 장소를 골라 주세요.");
    }
}
