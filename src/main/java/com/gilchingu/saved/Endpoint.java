package com.gilchingu.saved;

import java.math.BigDecimal;

import com.gilchingu.common.Decimals;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * 경로의 출발지 또는 도착지 (이름, 주소, 위도·경도).
 * 저장경로·최근경로 테이블의 origin_* / destination_* 칸에 나눠 들어간다.
 */
@Embeddable
public class Endpoint {

    static final String NO_NAME = "이름 없는 장소";

    @Column(length = 100)
    private String name;

    @Column(nullable = false, length = 200)
    private String address;

    @Column(nullable = false, precision = 10, scale = 7)
    private BigDecimal lat;

    @Column(nullable = false, precision = 10, scale = 7)
    private BigDecimal lng;

    protected Endpoint() {
    }

    public Endpoint(String name, String address, double lat, double lng) {
        this.name = name;
        // 주소가 없는 곳(예: "현재 위치")은 이름을 주소 칸에 넣는다. 주소 칸은 비울 수 없다.
        this.address = address == null || address.isBlank() ? (name == null || name.isBlank() ? NO_NAME : name) : address;
        this.lat = Decimals.coord(lat);
        this.lng = Decimals.coord(lng);
    }

    /** 같은 곳인지: 주소가 같거나, 좌표가 약 10m 안 */
    public boolean samePlace(Endpoint other) {
        if (!NO_NAME.equals(address) && address.equals(other.address)) {
            return true;
        }
        return Math.abs(lat.doubleValue() - other.lat.doubleValue()) < 0.0001
                && Math.abs(lng.doubleValue() - other.lng.doubleValue()) < 0.0001;
    }

    public String getName() {
        return name;
    }

    public String getAddress() {
        return address;
    }

    public BigDecimal getLat() {
        return lat;
    }

    public BigDecimal getLng() {
        return lng;
    }
}
