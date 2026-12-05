package com.gilchingu.place;

/**
 * 장소 검색 결과 한 건. 카카오 검색 결과는 화면에 보여주기만 하고 DB에는 저장하지 않는다.
 */
public record PlaceResponse(
        String id,
        String name,
        String category,
        String address,
        String roadAddress,
        double lat,
        double lng,
        Integer distanceM
) {
}
