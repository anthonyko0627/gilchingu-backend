package com.gilchingu.address;

import org.locationtech.proj4j.BasicCoordinateTransform;
import org.locationtech.proj4j.CRSFactory;
import org.locationtech.proj4j.CoordinateReferenceSystem;
import org.locationtech.proj4j.ProjCoordinate;

import com.gilchingu.route.LatLng;

/**
 * 행안부 좌표제공 API 좌표(UTM-K, GRS80, EPSG:5179) ↔ 위도·경도(WGS84) 변환.
 * UTM-K: 원점 위도 38°, 경도 127.5°, 축척 0.9996, 원점 가산값 X 1,000,000m / Y 2,000,000m
 */
public final class UtmK {

    private static final CRSFactory FACTORY = new CRSFactory();
    private static final CoordinateReferenceSystem UTMK = FACTORY.createFromParameters("UTM-K",
            "+proj=tmerc +lat_0=38 +lon_0=127.5 +k=0.9996 +x_0=1000000 +y_0=2000000 +ellps=GRS80 +units=m +no_defs");
    private static final CoordinateReferenceSystem WGS84 = FACTORY.createFromParameters("WGS84",
            "+proj=longlat +datum=WGS84 +no_defs");

    private UtmK() {
    }

    /** x = entX(동쪽), y = entY(북쪽) */
    public static LatLng toWgs84(double x, double y) {
        ProjCoordinate out = new ProjCoordinate();
        new BasicCoordinateTransform(UTMK, WGS84).transform(new ProjCoordinate(x, y), out);
        return new LatLng(out.y, out.x);
    }

    /** 확인·테스트용 반대 방향 */
    public static double[] fromWgs84(LatLng p) {
        ProjCoordinate out = new ProjCoordinate();
        new BasicCoordinateTransform(WGS84, UTMK).transform(new ProjCoordinate(p.lng(), p.lat()), out);
        return new double[] {out.x, out.y};
    }
}
