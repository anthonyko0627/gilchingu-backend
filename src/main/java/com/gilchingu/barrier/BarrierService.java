package com.gilchingu.barrier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gilchingu.common.ApiException;
import com.gilchingu.common.Decimals;
import com.gilchingu.config.GilchinguProperties;
import com.gilchingu.route.GeoUtils;
import com.gilchingu.route.LatLng;

@Service
public class BarrierService {

    private final BarrierRepository repository;
    private final GilchinguProperties properties;

    public BarrierService(BarrierRepository repository, GilchinguProperties properties) {
        this.repository = repository;
        this.properties = properties;
    }

    /**
     * 이동장벽 목록. type 으로 거르고, lat·lng 를 주면 radiusM 안의 것만 가까운 순으로.
     */
    public List<BarrierResponse> list(BarrierType type, Double lat, Double lng, Integer radiusM) {
        List<Barrier> all = type == null ? repository.findAllByOrderByUpdatedAtDesc()
                : repository.findByTypeOrderByUpdatedAtDesc(type.name());
        if (lat == null || lng == null) {
            return all.stream().map(BarrierResponse::from).toList();
        }
        LatLng center = new LatLng(lat, lng);
        int radius = radiusM == null ? 1000 : Math.min(Math.max(radiusM, 10), 10_000);
        return all.stream()
                .filter(b -> GeoUtils.distanceM(center, new LatLng(b.lat(), b.lng())) <= radius)
                .sorted(Comparator.comparingDouble(b -> GeoUtils.distanceM(center, new LatLng(b.lat(), b.lng()))))
                .map(BarrierResponse::from).toList();
    }

    /** 사각형 범위(경로 전체를 감싸는 범위 + 여유) 안의 장벽 */
    public List<Barrier> inBox(double minLat, double maxLat, double minLng, double maxLng) {
        return repository.findByLatitudeBetweenAndLongitudeBetween(Decimals.coord(minLat), Decimals.coord(maxLat),
                Decimals.coord(minLng), Decimals.coord(maxLng));
    }

    @Transactional
    public BarrierResponse create(BarrierRequest req) {
        checkArea(req.lat(), req.lng());
        Barrier saved = repository.save(Barrier.of(req.type(), req.placeName(), req.lat(), req.lng(), req.detail(),
                req.available() == null || req.available(), Barrier.SOURCE_PUBLIC_DATA, null));
        return BarrierResponse.from(saved);
    }

    @Transactional
    public BarrierResponse update(Long id, BarrierUpdateRequest req) {
        Barrier b = repository.findById(id).orElseThrow(BarrierService::notFound);
        b.update(req.type(), req.placeName(), req.detail(), req.available());
        repository.flush();
        return BarrierResponse.from(b);
    }

    @Transactional
    public void delete(Long id) {
        repository.delete(repository.findById(id).orElseThrow(BarrierService::notFound));
    }

    /**
     * 공공데이터 CSV 넣기. replace 가 true 면 기존 공공데이터 장벽을 지우고 새로 넣는다 (제보로 생긴 장벽은 그대로).
     * 잘못된 줄과 지원 지역 밖 줄은 건너뛰고 알려준다.
     */
    @Transactional
    public ImportResult importCsv(String text, boolean replace) {
        BarrierCsv.Parsed parsed = BarrierCsv.parse(text);
        List<BarrierCsv.LineError> errors = new ArrayList<>(parsed.errors());
        if (parsed.rows().isEmpty() && !errors.isEmpty()) {
            return new ImportResult(0, 0, errors);
        }
        int deleted = replace ? repository.deleteBySource(Barrier.SOURCE_PUBLIC_DATA) : 0;
        List<Barrier> toSave = new ArrayList<>();
        for (BarrierCsv.Row row : parsed.rows()) {
            if (!properties.serviceArea().contains(row.lat(), row.lng())) {
                errors.add(new BarrierCsv.LineError(row.line(), "지원 지역(안양시) 밖이에요."));
                continue;
            }
            toSave.add(Barrier.of(row.type(), row.placeName(), row.lat(), row.lng(), row.detail(), row.available(),
                    Barrier.SOURCE_PUBLIC_DATA, null));
        }
        repository.saveAll(toSave);
        return new ImportResult(toSave.size(), deleted, errors);
    }

    private void checkArea(double lat, double lng) {
        if (!properties.serviceArea().contains(lat, lng)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "OUT_OF_SERVICE_AREA",
                    "지원 지역(안양시) 밖의 위치예요.");
        }
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "이동장벽을 찾지 못했어요.");
    }

    public record BarrierRequest(
            @jakarta.validation.constraints.NotNull BarrierType type,
            @jakarta.validation.constraints.Size(max = 100) String placeName,
            @jakarta.validation.constraints.NotNull Double lat,
            @jakarta.validation.constraints.NotNull Double lng,
            @jakarta.validation.constraints.Size(max = 500) String detail,
            Boolean available
    ) {
    }

    public record BarrierUpdateRequest(
            BarrierType type,
            @jakarta.validation.constraints.Size(max = 100) String placeName,
            @jakarta.validation.constraints.Size(max = 500) String detail,
            Boolean available
    ) {
    }

    public record ImportResult(int imported, int deletedBefore, List<BarrierCsv.LineError> errors) {
    }
}
