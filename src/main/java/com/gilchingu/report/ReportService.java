package com.gilchingu.report;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.gilchingu.barrier.Barrier;
import com.gilchingu.barrier.BarrierRepository;
import com.gilchingu.barrier.BarrierType;
import com.gilchingu.common.ApiException;
import com.gilchingu.config.GilchinguProperties;
import com.gilchingu.member.MemberService;
import com.gilchingu.report.ReportDtos.AdminReportResponse;
import com.gilchingu.report.ReportDtos.CreateReportRequest;
import com.gilchingu.report.ReportDtos.HandleReportRequest;
import com.gilchingu.report.ReportDtos.ReportResponse;
import com.gilchingu.slope.VerifiedSlope;
import com.gilchingu.slope.VerifiedSlopeRepository;

/**
 * 불편 구간 제보와 관리자 처리.
 * 반영(APPLIED)하면 이동장벽(barrier) 또는 확인된 경사(verified_slope)로 등록되어 경로 검색에 바로 쓰인다.
 */
@Service
public class ReportService {

    private final ReportRepository reportRepository;
    private final BarrierRepository barrierRepository;
    private final VerifiedSlopeRepository verifiedSlopeRepository;
    private final MemberService memberService;
    private final PhotoStorage photoStorage;
    private final GilchinguProperties properties;

    public ReportService(ReportRepository reportRepository, BarrierRepository barrierRepository,
                         VerifiedSlopeRepository verifiedSlopeRepository, MemberService memberService,
                         PhotoStorage photoStorage, GilchinguProperties properties) {
        this.reportRepository = reportRepository;
        this.barrierRepository = barrierRepository;
        this.verifiedSlopeRepository = verifiedSlopeRepository;
        this.memberService = memberService;
        this.photoStorage = photoStorage;
        this.properties = properties;
    }

    public ReportResponse create(Long memberId, CreateReportRequest req, MultipartFile photo) {
        memberService.get(memberId);
        if (!properties.serviceArea().contains(req.lat(), req.lng())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "OUT_OF_SERVICE_AREA",
                    "지금은 경기도 안양시 안의 장소만 제보할 수 있어요.");
        }
        String photoPath = photoStorage.save(photo);
        try {
            Report saved = reportRepository.save(Report.receive(memberId, req.type(), req.placeName(), req.lat(),
                    req.lng(), req.content().trim(), photoPath));
            return ReportResponse.from(saved);
        } catch (RuntimeException e) {
            photoStorage.delete(photoPath); // 저장에 실패하면 사진도 남기지 않는다
            throw e;
        }
    }

    public List<ReportResponse> myReports(Long memberId) {
        return reportRepository.findByMemberIdOrderByCreatedAtDesc(memberId).stream().map(ReportResponse::from).toList();
    }

    /** 사진은 제보한 사람과 관리자만 볼 수 있다. */
    public PhotoStorage.Photo photo(Long reportId, Long memberId, boolean admin) {
        Report r = reportRepository.findById(reportId).orElseThrow(ReportService::notFound);
        if (!admin && !r.getMemberId().equals(memberId)) {
            throw notFound();
        }
        PhotoStorage.Photo photo = photoStorage.load(r.getPhotoPath());
        if (photo == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "사진이 없어요.");
        }
        return photo;
    }

    // ---------- 관리자 ----------

    /** status 를 주면 그 상태만 오래된 순(처리할 순서), 안 주면 전체 최신순 */
    public List<AdminReportResponse> adminList(ReportStatus status) {
        List<Report> reports = status == null ? reportRepository.findAllByOrderByCreatedAtDesc()
                : reportRepository.findByStatusOrderByCreatedAtAsc(status.name());
        Map<Long, Long> barrierByReport = barrierRepository.findAll().stream()
                .filter(b -> b.getReportId() != null)
                .collect(Collectors.toMap(Barrier::getReportId, Barrier::getId, (a, b) -> a));
        Map<Long, Long> slopeByReport = verifiedSlopeRepository.findAll().stream()
                .filter(v -> v.getReportId() != null)
                .collect(Collectors.toMap(VerifiedSlope::getReportId, VerifiedSlope::getId, (a, b) -> a));
        return reports.stream().map(r -> toAdmin(r, barrierByReport.get(r.getId()), slopeByReport.get(r.getId())))
                .toList();
    }

    @Transactional
    public AdminReportResponse handle(Long reportId, Long adminId, HandleReportRequest req) {
        Report r = reportRepository.findById(reportId).orElseThrow(ReportService::notFound);
        if (r.reportStatus().isFinished()) {
            throw new ApiException(HttpStatus.CONFLICT, "REPORT_ALREADY_HANDLED", "이미 처리가 끝난 제보예요.");
        }
        if (req.status() == ReportStatus.RECEIVED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_STATUS", "접수됨으로는 되돌릴 수 없어요.");
        }
        Long barrierId = null;
        Long slopeId = null;
        if (req.status() == ReportStatus.APPLIED) {
            if (r.reportType() == ReportType.STEEP) {
                if (req.slopePercent() == null) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "SLOPE_PERCENT_REQUIRED",
                            "경사 제보를 반영하려면 현장에서 잰 경사도(%)를 넣어 주세요.");
                }
                slopeId = verifiedSlopeRepository.save(VerifiedSlope.of(r.getPlaceName(), r.lat(), r.lng(),
                        req.slopePercent(), VerifiedSlope.SOURCE_REPORT, r.getId())).getId();
            } else {
                barrierId = barrierRepository.save(toBarrier(r, req.barrier())).getId();
            }
        }
        r.handle(req.status(), adminId, req.memo());
        return toAdmin(r, barrierId, slopeId);
    }

    /** 제보 종류 → 이동장벽 종류. 엘리베이터 고장·공사는 "이용할 수 없음"으로 등록한다. */
    static Barrier toBarrier(Report r, HandleReportRequest.BarrierOverride o) {
        BarrierType type = switch (r.reportType()) {
            case STAIRS -> BarrierType.STAIRS;
            case CURB -> BarrierType.CURB;
            case ELEVATOR_BROKEN -> BarrierType.ELEVATOR;
            case CONSTRUCTION -> BarrierType.CONSTRUCTION;
            default -> BarrierType.ETC;
        };
        boolean available = !(r.reportType() == ReportType.ELEVATOR_BROKEN || r.reportType() == ReportType.CONSTRUCTION);
        String placeName = r.getPlaceName();
        String detail = r.getContent();
        if (o != null) {
            type = o.type() == null ? type : o.type();
            placeName = o.placeName() == null ? placeName : o.placeName();
            detail = o.detail() == null ? detail : o.detail();
            available = o.available() == null ? available : o.available();
        }
        return Barrier.of(type, placeName, r.lat(), r.lng(), detail, available, Barrier.SOURCE_REPORT, r.getId());
    }

    private static AdminReportResponse toAdmin(Report r, Long barrierId, Long slopeId) {
        return new AdminReportResponse(ReportResponse.from(r), r.getMemberId(), r.getHandlerId(), barrierId, slopeId);
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "제보를 찾지 못했어요.");
    }
}
