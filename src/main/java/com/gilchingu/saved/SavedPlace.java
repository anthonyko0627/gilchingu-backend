package com.gilchingu.saved;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.hibernate.annotations.CreationTimestamp;

import com.gilchingu.common.Decimals;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** ⑤ 저장장소 (주소·좌표는 행안부 API 값만) */
@Entity
@Table(name = "saved_place", uniqueConstraints = @UniqueConstraint(columnNames = {"member_id", "road_address"}))
public class SavedPlace {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "place_id")
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(nullable = false, length = 30)
    private String alias;

    @Column(name = "place_name", length = 100)
    private String placeName;

    @Column(name = "road_address", nullable = false, length = 200)
    private String roadAddress;

    @Column(nullable = false, precision = 10, scale = 7)
    private BigDecimal latitude;

    @Column(nullable = false, precision = 10, scale = 7)
    private BigDecimal longitude;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected SavedPlace() {
    }

    public static SavedPlace of(Long memberId, String alias, String placeName, String roadAddress,
                                double lat, double lng) {
        SavedPlace p = new SavedPlace();
        p.memberId = memberId;
        p.alias = alias;
        p.placeName = placeName;
        p.roadAddress = roadAddress;
        p.latitude = Decimals.coord(lat);
        p.longitude = Decimals.coord(lng);
        return p;
    }

    public void rename(String alias) {
        this.alias = alias;
    }

    public Long getId() {
        return id;
    }

    public Long getMemberId() {
        return memberId;
    }

    public String getAlias() {
        return alias;
    }

    public String getPlaceName() {
        return placeName;
    }

    public String getRoadAddress() {
        return roadAddress;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
