package com.gilchingu.barrier;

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

/** ④ 이동장벽 */
@Entity
@Table(name = "barrier")
public class Barrier {

    public static final String SOURCE_PUBLIC_DATA = "PUBLIC_DATA";
    public static final String SOURCE_REPORT = "REPORT";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "barrier_id")
    private Long id;

    /** STAIRS / CURB / ELEVATOR / CONSTRUCTION / ETC */
    @Column(nullable = false, length = 20)
    private String type;

    @Column(name = "place_name", length = 100)
    private String placeName;

    @Column(nullable = false, precision = 10, scale = 7)
    private BigDecimal latitude;

    @Column(nullable = false, precision = 10, scale = 7)
    private BigDecimal longitude;

    @Column(length = 500)
    private String detail;

    @Column(nullable = false)
    private Boolean available;

    /** PUBLIC_DATA / REPORT */
    @Column(nullable = false, length = 20)
    private String source;

    @Column(name = "report_id", unique = true)
    private Long reportId;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected Barrier() {
    }

    public static Barrier of(BarrierType type, String placeName, double lat, double lng, String detail,
                             boolean available, String source, Long reportId) {
        Barrier b = new Barrier();
        b.type = type.name();
        b.placeName = placeName;
        b.latitude = Decimals.coord(lat);
        b.longitude = Decimals.coord(lng);
        b.detail = detail;
        b.available = available;
        b.source = source;
        b.reportId = reportId;
        return b;
    }

    /** null 인 값은 그대로 둔다. */
    public void update(BarrierType type, String placeName, String detail, Boolean available) {
        if (type != null) {
            this.type = type.name();
        }
        if (placeName != null) {
            this.placeName = placeName;
        }
        if (detail != null) {
            this.detail = detail;
        }
        if (available != null) {
            this.available = available;
        }
    }

    public double lat() {
        return latitude.doubleValue();
    }

    public double lng() {
        return longitude.doubleValue();
    }

    public BarrierType barrierType() {
        return BarrierType.valueOf(type);
    }

    public Long getId() {
        return id;
    }

    public String getType() {
        return type;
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

    public String getDetail() {
        return detail;
    }

    public Boolean getAvailable() {
        return available;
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
