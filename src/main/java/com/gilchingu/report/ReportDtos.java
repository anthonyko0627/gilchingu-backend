package com.gilchingu.report;

import java.time.LocalDateTime;

import com.gilchingu.barrier.BarrierType;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class ReportDtos {

    private ReportDtos() {
    }

    /** 제보 접수 (프론트 addReport: type, placeName, lat, lng, content) */
    public record CreateReportRequest(
            @NotNull ReportType type,
            @Size(max = 100) String placeName,
            @NotNull Double lat,
            @NotNull Double lng,
            @NotBlank @Size(max = 500) String content
    ) {
    }

    /** 내 제보 목록 한 건 */
    public record ReportResponse(Long id, String type, String placeName, double lat, double lng, String content,
                                 boolean hasPhoto, String status, String adminMemo, LocalDateTime createdAt,
                                 LocalDateTime handledAt) {
        public static ReportResponse from(Report r) {
            return new ReportResponse(r.getId(), r.getType(), r.getPlaceName(), r.lat(), r.lng(), r.getContent(),
                    r.getPhotoPath() != null, r.getStatus(), r.getAdminMemo(), r.getCreatedAt(), r.getHandledAt());
        }
    }

    /**
     * 관리자 화면용: 제보자, 처리자, 반영 결과까지.
     * 제보자가 탈퇴했으면 memberId·reporterName·reporterEmail 이 모두 null 이다.
     */
    public record AdminReportResponse(ReportResponse report, Long memberId, String reporterName, String reporterEmail,
                                      Long handlerId, String handlerName, Long barrierId, Long verifiedSlopeId) {
    }

    /**
     * 제보 처리.
     * status: CHECKING(확인 중) / APPLIED(반영) / REJECTED(반영 안 함)
     * APPLIED 일 때
     *  - STEEP(경사) 제보: slopePercent(현장에서 잰 경사도 %) 필수 → 확인된 경사로 등록
     *  - 그 밖의 제보: 이동장벽으로 등록. barrier 값으로 종류·이름·설명·이용 가능 여부를 고칠 수 있다
     * memo: 제보자에게 보이는 메모 (반영 안 한 이유 등)
     */
    public record HandleReportRequest(
            @NotNull ReportStatus status,
            @Size(max = 500) String memo,
            BarrierOverride barrier,
            @DecimalMin("0") @DecimalMax("100") Double slopePercent
    ) {
        public record BarrierOverride(BarrierType type, @Size(max = 100) String placeName,
                                      @Size(max = 500) String detail, Boolean available) {
        }
    }
}
