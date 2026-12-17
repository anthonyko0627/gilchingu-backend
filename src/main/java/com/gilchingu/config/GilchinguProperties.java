package com.gilchingu.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * application.yml 의 gilchingu.* 설정값.
 */
@ConfigurationProperties(prefix = "gilchingu")
public record GilchinguProperties(
        String frontendOrigin,
        ServiceArea serviceArea,
        Kakao kakao,
        Tmap tmap,
        Elevation elevation,
        Auth auth,
        Juso juso,
        Upload upload,
        Barrier barrier
) {
    /**
     * 지원 지역. boundary: 실제 경계 GeoJSON 위치(classpath:...). 비어 있거나 없으면 사각형(min/max)으로 판단.
     * edgeMarginM: 경계 바로 바깥 이 거리(m) 안도 지원 지역으로 본다. 판단은 {@link com.gilchingu.area.ServiceRegion}.
     */
    public record ServiceArea(double minLat, double maxLat, double minLng, double maxLng, String boundary,
                              double edgeMarginM) {
    }

    public record Kakao(String restApiKey) {
    }

    public record Tmap(String appKey, int cacheMinutes) {
    }

    /** demDir: 공개DEM(.img) 폴더. 비어 있거나 없으면 Open-Meteo 만 쓴다 */
    /** openMeteoFallback: 공개DEM 밖·DEM 없음일 때 Open-Meteo(무료는 비상업용만)로 채울지. 운영은 false. */
    public record Elevation(int sampleIntervalM, int slopeWindowM, String demDir, boolean openMeteoFallback) {
    }

    /**
     * 로그인 설정.
     * jwtSecret: 우리 서버 토큰 서명 키 (32자 이상). 비어 있으면 서버를 켤 때마다 새로 만든다(재시작하면 다시 로그인).
     * adminEmails: 이 이메일로 로그인하면 관리자.
     * devLogin: true 면 구글 없이 로그인하는 개발용 주소(/api/auth/dev-login)를 연다. 운영에서는 반드시 false.
     */
    public record Auth(String googleClientId, String jwtSecret, int tokenValidDays, List<String> adminEmails,
                       boolean devLogin) {
        public boolean isAdminEmail(String email) {
            return email != null && adminEmails != null
                    && adminEmails.stream().anyMatch(a -> a.trim().equalsIgnoreCase(email.trim()));
        }
    }

    /** 행정안전부 도로명주소 API (검색 API 키, 좌표제공 API 키는 따로 발급) */
    public record Juso(String searchKey, String coordKey) {
        public boolean configured() {
            return searchKey != null && !searchKey.isBlank() && coordKey != null && !coordKey.isBlank();
        }
    }

    /** 제보 사진 저장 폴더 */
    public record Upload(String dir) {
    }

    /** 경로에서 이 거리(m) 안에 있는 장벽을 "경로 위 장벽"으로 본다. */
    public record Barrier(int nearRouteM, int elevatorSearchM) {
    }
}
