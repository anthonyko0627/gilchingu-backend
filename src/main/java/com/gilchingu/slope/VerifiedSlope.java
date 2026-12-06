package com.gilchingu.slope;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.hibernate.annotations.UpdateTimestamp;

import com.gilchingu.common.Decimals;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** 확인된 경사: 실측(MEASURED)하거나 제보(REPORT)로 확인한 지점의 경사도 */
@Entity
@Table(name = "verified_slope")
public class VerifiedSlope {

    public static final String SOURCE_MEASURED = "MEASURED";
    public static final String SOURCE_REPORT = "REPORT";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "verified_id")
    private Long id;

    @Column(name = "place_name", length = 100)
    private String placeName;

    @Column(nullable = false, precision = 10, scale = 7)
    private BigDecimal latitude;

    @Column(nullable = false, precision = 10, scale = 7)
    private BigDecimal longitude;

    @Column(name = "slope_percent", nullable = false, precision = 5, scale = 2)
    private BigDecimal slopePercent;

    @Column(nullable = false, length = 20)
    private String source;

    @Column(name = "report_id", unique = true)
    private Long reportId;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected VerifiedSlope() {
    }

    public static VerifiedSlope of(String placeName, double lat, double lng, double percent, String source,
                                   Long reportId) {
        VerifiedSlope v = new VerifiedSlope();
        v.placeName = placeName;
        v.latitude = Decimals.coord(lat);
        v.longitude = Decimals.coord(lng);
        v.slopePercent = Decimals.percent(Math.abs(percent));
        v.source = source;
        v.reportId = reportId;
        return v;
    }

    public double lat() {
        return latitude.doubleValue();
    }

    public double lng() {
        return longitude.doubleValue();
    }

    public Long getId() {
        return id;
    }

    public String getPlaceName() {
        return placeName;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public BigDecimal getSlopePercent() {
        return slopePercent;
    }

    public String getSource() {
        return source;
    }

    public Long getReportId() {
        return reportId;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
