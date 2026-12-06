package com.gilchingu.slope;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.gilchingu.common.ApiException;
import com.gilchingu.config.GilchinguProperties;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 관리자: 현장에서 잰 경사(실측) 등록·목록·삭제. 등록한 지점 근처 경로 구간은 estimated=false 가 된다. */
@RestController
@RequestMapping("/api/admin/verified-slopes")
public class VerifiedSlopeController {

    private final VerifiedSlopeRepository repository;
    private final GilchinguProperties properties;
    private final com.gilchingu.area.ServiceRegion region;

    public VerifiedSlopeController(VerifiedSlopeRepository repository, GilchinguProperties properties,
                                   com.gilchingu.area.ServiceRegion region) {
        this.region = region;
        this.repository = repository;
        this.properties = properties;
    }

    @GetMapping
    public List<Response> list() {
        return repository.findAllByOrderByUpdatedAtDesc().stream().map(Response::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Response create(@Valid @RequestBody Request request) {
        if (!region.contains(request.lat(), request.lng())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "OUT_OF_SERVICE_AREA", "지원 지역(안양시) 밖의 위치예요.");
        }
        return Response.from(repository.save(VerifiedSlope.of(request.placeName(), request.lat(), request.lng(),
                request.slopePercent(), VerifiedSlope.SOURCE_MEASURED, null)));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void delete(@PathVariable Long id) {
        repository.delete(repository.findById(id).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "확인된 경사를 찾지 못했어요.")));
    }

    public record Request(@Size(max = 100) String placeName, @NotNull Double lat, @NotNull Double lng,
                          @NotNull @DecimalMin("0") @DecimalMax("100") Double slopePercent) {
    }

    public record Response(Long id, String placeName, double lat, double lng, double slopePercent, String source,
                           Long reportId, LocalDateTime updatedAt) {
        static Response from(VerifiedSlope v) {
            return new Response(v.getId(), v.getPlaceName(), v.lat(), v.lng(), v.getSlopePercent().doubleValue(),
                    v.getSource(), v.getReportId(), v.getUpdatedAt());
        }
    }
}
