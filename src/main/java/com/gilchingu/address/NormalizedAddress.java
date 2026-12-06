package com.gilchingu.address;

/**
 * 저장할 주소·좌표.
 * fromJuso 가 true 면 행안부 API 값, false 면 행안부 키가 없어서 화면에서 보낸 값을 그대로 쓴 것.
 */
public record NormalizedAddress(String roadAddress, double lat, double lng, boolean fromJuso) {
}
