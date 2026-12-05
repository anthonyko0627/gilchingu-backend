package com.gilchingu.saved;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** ⑥ 최근경로 (회원별 최근 20개) */
@Entity
@Table(name = "recent_route")
public class RecentRoute {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "recent_id")
    private Long id;

    @Column(name = "member_id")
    private Long memberId;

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

    @Column(name = "searched_at", insertable = false, updatable = false)
    private LocalDateTime searchedAt;

    protected RecentRoute() {
    }

    public Long getId() {
        return id;
    }

    public Long getMemberId() {
        return memberId;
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

    public LocalDateTime getSearchedAt() {
        return searchedAt;
    }
}
