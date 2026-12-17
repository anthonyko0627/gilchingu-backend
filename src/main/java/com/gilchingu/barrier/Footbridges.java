package com.gilchingu.barrier;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Component;

import com.gilchingu.route.GeoUtils;
import com.gilchingu.route.LatLng;

/**
 * 안양시 육교 목록. 서버에 넣어 둔 파일(geo/anyang-footbridges.csv)을 켤 때 한 번 읽는다.
 * 반기마다 바뀌는 데이터라 새로 받으면 파일만 바꾼다.
 */
@Component
public class Footbridges {

    static final String FILE = "/geo/anyang-footbridges.csv";
    /**
     * 이 거리(m) 안이면 같은 육교로 본다. 데이터 좌표가 육교 한쪽 끝일 때가 있어서,
     * T맵이 알려준 육교 구간과 최대 68m 까지 차이 났다. (육교끼리는 가장 가까워도 140m 넘게 떨어져 있음)
     */
    public static final double SAME_FOOTBRIDGE_M = 70;

    private final List<Footbridge> all;

    public Footbridges() {
        this.all = load();
    }

    public List<Footbridge> all() {
        return all;
    }

    /** 이 지점의 육교. 없으면 null */
    public static Footbridge at(List<Footbridge> footbridges, LatLng p) {
        return footbridges.stream()
                .filter(f -> GeoUtils.distanceM(f.point(), p) <= SAME_FOOTBRIDGE_M)
                .min(Comparator.comparingDouble(f -> GeoUtils.distanceM(f.point(), p)))
                .orElse(null);
    }

    private static List<Footbridge> load() {
        try (InputStream in = Footbridges.class.getResourceAsStream(FILE)) {
            if (in == null) {
                throw new IllegalStateException(FILE + " 이 없어요.");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .filter(l -> !l.isBlank() && !l.startsWith("#") && !l.startsWith("name,"))
                    .map(l -> l.split(","))
                    .map(c -> new Footbridge(c[0], Footbridge.Access.valueOf(c[1]),
                            new LatLng(Double.parseDouble(c[2]), Double.parseDouble(c[3]))))
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
