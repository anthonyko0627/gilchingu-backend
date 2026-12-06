package com.gilchingu.address;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.gilchingu.route.LatLng;

class UtmKTest {

    @Test
    void 원점은_1000000_2000000() {
        LatLng origin = UtmK.toWgs84(1_000_000, 2_000_000);
        assertEquals(38.0, origin.lat(), 1e-7);
        assertEquals(127.5, origin.lng(), 1e-7);
    }

    @Test
    void 안양시청_좌표를_왕복_변환해도_같다() {
        LatLng cityHall = new LatLng(37.3943, 126.9568);
        double[] xy = UtmK.fromWgs84(cityHall);
        // 안양시는 원점(127.5°)보다 서쪽·남쪽이라 X < 1,000,000, Y < 2,000,000
        assertEquals(952_000, xy[0], 2_000);
        assertEquals(1_933_000, xy[1], 2_000);
        LatLng back = UtmK.toWgs84(xy[0], xy[1]);
        assertEquals(cityHall.lat(), back.lat(), 1e-7);
        assertEquals(cityHall.lng(), back.lng(), 1e-7);
    }
}
