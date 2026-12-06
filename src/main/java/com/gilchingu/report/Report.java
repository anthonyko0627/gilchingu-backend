package com.gilchingu.report;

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

/** ⑧ 제보 */
@Entity
@Table(name = "report")
public class Report {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "report_id")
    private Long id;

    /** 탈퇴한 회원의 반영된 제보는 누가 보냈는지 지우고(null) 남긴다. */
    @Column(name = "member_id")
    private Long memberId;

    /** STAIRS / CURB / STEEP / ELEVATOR_BROKEN / CONSTRUCTION / ETC */
    @Column(nullable = false, length = 20)
    private String type;

    @Column(name = "place_name", length = 100)
    private String placeName;

    @Column(nullable = false, precision = 10, scale = 7)
    private BigDecimal latitude;

    @Column(nullable = false, precision = 10, scale = 7)
    private BigDecimal longitude;

    @Column(nullable = false, length = 500)
    private String content;

    @Column(name = "photo_path")
    private String photoPath;

    /** RECEIVED / CHECKING / APPLIED / REJECTED */
    @Column(nullable = false, length = 10)
    private String status;

    @Column(name = "admin_memo", length = 500)
    private String adminMemo;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "handled_at")
    private LocalDateTime handledAt;

    @Column(name = "handler_id")
    private Long handlerId;

    protected Report() {
    }

    public static Report receive(Long memberId, ReportType type, String placeName, double lat, double lng,
                                 String content, String photoPath) {
        Report r = new Report();
        r.memberId = memberId;
        r.type = type.name();
        r.placeName = placeName;
        r.latitude = Decimals.coord(lat);
        r.longitude = Decimals.coord(lng);
        r.content = content;
        r.photoPath = photoPath;
        r.status = ReportStatus.RECEIVED.name();
        return r;
    }

    /** 관리자가 상태를 바꾼다. 반영·반영 안 됨이면 처리 일시를 남긴다. */
    public void handle(ReportStatus next, Long handlerId, String memo) {
        this.status = next.name();
        this.handlerId = handlerId;
        if (memo != null) {
            this.adminMemo = memo;
        }
        if (next.isFinished()) {
            this.handledAt = LocalDateTime.now();
        }
    }

    /** 회원 탈퇴: 반영된 제보는 이동장벽·확인된 경사의 근거로 남기되, 누가 보냈는지와 사진은 지운다. */
    public void anonymize() {
        this.memberId = null;
        this.photoPath = null;
    }

    /** 처리한 관리자가 탈퇴하면 처리자 칸만 비운다. */
    public void clearHandler() {
        this.handlerId = null;
    }

    public ReportType reportType() {
        return ReportType.valueOf(type);
    }

    public ReportStatus reportStatus() {
        return ReportStatus.valueOf(status);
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

    public Long getMemberId() {
        return memberId;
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

    public String getContent() {
        return content;
    }

    public String getPhotoPath() {
        return photoPath;
    }

    public String getStatus() {
        return status;
    }

    public String getAdminMemo() {
        return adminMemo;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getHandledAt() {
        return handledAt;
    }

    public Long getHandlerId() {
        return handlerId;
    }
}
