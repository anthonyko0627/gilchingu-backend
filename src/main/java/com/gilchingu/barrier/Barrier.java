package com.gilchingu.barrier;

import java.math.BigDecimal;
import java.time.LocalDateTime;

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

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "barrier_id")
    private Long id;

    /** STAIRS / CURB / ELEVATOR / CONSTRUCTION / ETC */
    private String type;

    @Column(name = "place_name")
    private String placeName;

    private BigDecimal latitude;

    private BigDecimal longitude;

    private String detail;

    private Boolean available;

    /** PUBLIC_DATA / REPORT */
    private String source;

    @Column(name = "report_id")
    private Long reportId;

    @Column(name = "updated_at", insertable = false, updatable = false)
    private LocalDateTime updatedAt;

    protected Barrier() {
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
