package com.gilchingu.saved;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** ⑦ 저장경로 (경로 선은 불러올 때 다시 탐색) */
@Entity
@Table(name = "saved_route")
public class SavedRoute {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "route_id")
    private Long id;

    @Column(name = "member_id")
    private Long memberId;

    private String name;

    @Column(name = "origin_address")
    private String originAddress;

    @Column(name = "origin_lat")
    private BigDecimal originLat;

    @Column(name = "origin_lng")
    private BigDecimal originLng;

    @Column(name = "destination_address")
    private String destinationAddress;

    @Column(name = "destination_lat")
    private BigDecimal destinationLat;

    @Column(name = "destination_lng")
    private BigDecimal destinationLng;

    @Column(name = "max_slope_level")
    private Integer maxSlopeLevel;

    @Column(name = "distance_m")
    private Integer distanceM;

    @Column(name = "duration_min")
    private Integer durationMin;

    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    protected SavedRoute() {
    }

    public Long getId() {
        return id;
    }

    public Long getMemberId() {
        return memberId;
    }

    public String getName() {
        return name;
    }

    public String getOriginAddress() {
        return originAddress;
    }

    public BigDecimal getOriginLat() {
        return originLat;
    }

    public BigDecimal getOriginLng() {
        return originLng;
    }

    public String getDestinationAddress() {
        return destinationAddress;
    }

    public BigDecimal getDestinationLat() {
        return destinationLat;
    }

    public BigDecimal getDestinationLng() {
        return destinationLng;
    }

    public Integer getMaxSlopeLevel() {
        return maxSlopeLevel;
    }

    public Integer getDistanceM() {
        return distanceM;
    }

    public Integer getDurationMin() {
        return durationMin;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
