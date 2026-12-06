package com.gilchingu.saved;

import java.time.LocalDateTime;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** ⑦ 저장경로 (경로 선은 저장하지 않고 불러올 때 다시 탐색) */
@Entity
@Table(name = "saved_route")
public class SavedRoute {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "route_id")
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(nullable = false, length = 30)
    private String name;

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "name", column = @Column(name = "origin_name", length = 100)),
            @AttributeOverride(name = "address", column = @Column(name = "origin_address", nullable = false, length = 200)),
            @AttributeOverride(name = "lat", column = @Column(name = "origin_lat", nullable = false, precision = 10, scale = 7)),
            @AttributeOverride(name = "lng", column = @Column(name = "origin_lng", nullable = false, precision = 10, scale = 7))
    })
    private Endpoint origin;

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "name", column = @Column(name = "destination_name", length = 100)),
            @AttributeOverride(name = "address", column = @Column(name = "destination_address", nullable = false, length = 200)),
            @AttributeOverride(name = "lat", column = @Column(name = "destination_lat", nullable = false, precision = 10, scale = 7)),
            @AttributeOverride(name = "lng", column = @Column(name = "destination_lng", nullable = false, precision = 10, scale = 7))
    })
    private Endpoint destination;

    @Column(name = "max_slope_level")
    private Integer maxSlopeLevel;

    @Column(name = "distance_m")
    private Integer distanceM;

    @Column(name = "duration_min")
    private Integer durationMin;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected SavedRoute() {
    }

    public static SavedRoute of(Long memberId, String name, Endpoint origin, Endpoint destination,
                                Integer maxSlopeLevel, Integer distanceM, Integer durationMin) {
        SavedRoute r = new SavedRoute();
        r.memberId = memberId;
        r.name = name;
        r.origin = origin;
        r.destination = destination;
        r.maxSlopeLevel = maxSlopeLevel;
        r.distanceM = distanceM;
        r.durationMin = durationMin;
        return r;
    }

    public void rename(String name) {
        this.name = name;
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

    public Endpoint getOrigin() {
        return origin;
    }

    public Endpoint getDestination() {
        return destination;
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
