package com.gilchingu.address;

import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.gilchingu.common.ApiException;
import com.gilchingu.route.LatLng;

/**
 * 저장할 장소·경로의 주소·좌표·이름을 행안부 API 값으로 바꾼다.
 *
 * 카카오 로컬 API 결과(장소명·주소·좌표)는 카카오 운영정책상 DB 에 저장할 수 없다(장소 ID·URL 만 가능).
 * 그래서 카카오 검색 결과는 화면에 보여주기만 하고, 저장할 때는 행안부 도로명주소·출입구 좌표·건물명으로 바꾼다.
 * 행안부 키가 없으면(개발 중) 화면에서 보낸 값을 그대로 쓰고 fromJuso=false 로 알린다. 운영에서는 키가 꼭 있어야 한다.
 */
@Service
public class AddressService {

    private static final Logger log = LoggerFactory.getLogger(AddressService.class);

    private final JusoClient jusoClient;

    public AddressService(JusoClient jusoClient) {
        this.jusoClient = jusoClient;
        if (!jusoClient.configured()) {
            log.warn("행안부 주소 API 키(JUSO_SEARCH_KEY, JUSO_COORD_KEY)가 없어서 화면에서 보낸 장소 정보를 그대로 저장해요. "
                    + "카카오 검색 결과를 저장하게 되므로 운영에서는 반드시 키를 넣어 주세요.");
        }
    }

    public boolean configured() {
        return jusoClient.configured();
    }

    /**
     * 저장장소용. 행안부에서 못 찾으면 ADDRESS_NOT_FOUND.
     *
     * @param address 도로명주소(없으면 지번주소). 비어 있으면 장소 이름으로 찾는다.
     */
    public NormalizedAddress normalize(String name, String address, double lat, double lng) {
        String keyword = address != null && !address.isBlank() ? address.trim() : (name == null ? "" : name.trim());
        if (!jusoClient.configured()) {
            log.debug("행안부 주소 API 키가 없어 받은 주소·좌표를 그대로 써요: {}", keyword);
            if (keyword.isBlank()) {
                throw addressNotFound();
            }
            return new NormalizedAddress(keyword, lat, lng, false, null);
        }
        if (keyword.isBlank()) {
            throw addressNotFound();
        }
        return lookup(keyword).orElseThrow(AddressService::addressNotFound);
    }

    /**
     * 경로의 출발지·도착지용. 행안부에서 찾으면 그 값, 못 찾으면 빈 값 (부르는 쪽이 이름·주소 없이 좌표만 남긴다).
     * 주소가 비어 있으면(현재 위치·지도에서 고른 곳) 찾지 않는다.
     */
    public Optional<NormalizedAddress> lookupEndpoint(String address) {
        if (!jusoClient.configured() || address == null || address.isBlank()) {
            return Optional.empty();
        }
        return lookup(address.trim());
    }

    private Optional<NormalizedAddress> lookup(String keyword) {
        Optional<JusoClient.JusoAddress> found = jusoClient.search(keyword);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        JusoClient.JusoAddress a = found.get();
        Optional<LatLng> coord = jusoClient.coordinate(a);
        if (coord.isEmpty()) {
            return Optional.empty();
        }
        String building = a.buildingName() == null || a.buildingName().isBlank() ? null : a.buildingName().trim();
        return Optional.of(new NormalizedAddress(a.roadAddress(), coord.get().lat(), coord.get().lng(), true, building));
    }

    private static ApiException addressNotFound() {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "ADDRESS_NOT_FOUND",
                "이 장소의 도로명주소를 찾지 못했어요. 주소가 있는 장소를 골라 주세요.");
    }
}
