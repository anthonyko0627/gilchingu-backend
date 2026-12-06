package com.gilchingu.report;

import java.util.List;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.gilchingu.auth.LoginMember;
import com.gilchingu.report.ReportDtos.AdminReportResponse;
import com.gilchingu.report.ReportDtos.CreateReportRequest;
import com.gilchingu.report.ReportDtos.HandleReportRequest;
import com.gilchingu.report.ReportDtos.ReportResponse;

import jakarta.validation.Valid;

@RestController
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    /** 제보 (사진 없이): JSON 으로 보낸다. */
    @PostMapping(value = "/api/reports", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ReportResponse create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateReportRequest request) {
        return reportService.create(LoginMember.id(jwt), request, null);
    }

    /** 제보 (사진 포함): form-data 의 report(JSON) + photo(이미지, 10MB 까지) */
    @PostMapping(value = "/api/reports", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ReportResponse createWithPhoto(@AuthenticationPrincipal Jwt jwt,
                                          @Valid @RequestPart("report") CreateReportRequest request,
                                          @RequestPart(value = "photo", required = false) MultipartFile photo) {
        return reportService.create(LoginMember.id(jwt), request, photo);
    }

    /** 내 제보 목록과 처리 상태 */
    @GetMapping("/api/me/reports")
    public List<ReportResponse> myReports(@AuthenticationPrincipal Jwt jwt) {
        return reportService.myReports(LoginMember.id(jwt));
    }

    /** 제보 사진 (제보한 사람과 관리자만) */
    @GetMapping("/api/reports/{id}/photo")
    public ResponseEntity<byte[]> photo(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        boolean admin = jwt.getClaimAsStringList("roles") != null && jwt.getClaimAsStringList("roles").contains("ADMIN");
        PhotoStorage.Photo photo = reportService.photo(id, LoginMember.id(jwt), admin);
        return ResponseEntity.ok().contentType(photo.mediaType()).cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff").body(photo.bytes());
    }

    // ---------- 관리자 ----------

    @GetMapping("/api/admin/reports")
    public List<AdminReportResponse> adminList(@RequestParam(required = false) ReportStatus status) {
        return reportService.adminList(status);
    }

    @PatchMapping("/api/admin/reports/{id}")
    public AdminReportResponse handle(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                      @Valid @RequestBody HandleReportRequest request) {
        return reportService.handle(id, LoginMember.id(jwt), request);
    }
}
