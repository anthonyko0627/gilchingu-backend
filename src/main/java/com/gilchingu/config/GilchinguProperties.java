package com.gilchingu.config;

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
        Elevation elevation
) {
    public record ServiceArea(double minLat, double maxLat, double minLng, double maxLng) {
        public boolean contains(double lat, double lng) {
            return lat >= minLat && lat <= maxLat && lng >= minLng && lng <= maxLng;
        }
    }

    public record Kakao(String restApiKey) {
    }

    public record Tmap(String appKey) {
    }

    public record Elevation(int sampleIntervalM) {
    }
}
