package com.gilchingu.saved;

import java.time.LocalDateTime;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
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

    @Column(name = "member_id", nullable = false)
    private Long memberId;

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

    /** 같은 경로를 다시 찾으면 새 줄을 만드는 대신 이 시각만 바꾼다. */
    @Column(name = "searched_at", nullable = false)
    private LocalDateTime searchedAt;

    protected RecentRoute() {
    }

    public static RecentRoute of(Long memberId, Endpoint origin, Endpoint destination) {
        RecentRoute r = new RecentRoute();
        r.memberId = memberId;
        r.origin = origin;
        r.destination = destination;
        r.searchedAt = LocalDateTime.now();
        return r;
    }

    public boolean sameAs(Endpoint origin, Endpoint destination) {
        return this.origin.samePlace(origin) && this.destination.samePlace(destination);
    }

    /** 다시 찾았을 때: 이름·좌표를 새 값으로 바꾸고 맨 위로 올린다. */
    public void searchedAgain(Endpoint origin, Endpoint destination) {
        this.origin = origin;
        this.destination = destination;
        this.searchedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Long getMemberId() {
        return memberId;
    }

    public Endpoint getOrigin() {
        return origin;
    }

    public Endpoint getDestination() {
        return destination;
    }

    public LocalDateTime getSearchedAt() {
        return searchedAt;
    }
}
