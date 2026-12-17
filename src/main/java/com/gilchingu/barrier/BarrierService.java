package com.gilchingu.barrier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.gilchingu.common.ApiException;
import com.gilchingu.common.Decimals;
import com.gilchingu.config.GilchinguProperties;
import com.gilchingu.route.GeoUtils;
import com.gilchingu.route.LatLng;

@Service
public class BarrierService {

    private static final Logger log = LoggerFactory.getLogger(BarrierService.class);

    private final BarrierRepository repository;
    private final GilchinguProperties properties;
    private final OverpassClient overpass;
    private final com.gilchingu.area.ServiceRegion region;
    private final Footbridges footbridges;

    public BarrierService(BarrierRepository repository, GilchinguProperties properties, OverpassClient overpass,
                          com.gilchingu.area.ServiceRegion region, Footbridges footbridges) {
        this.footbridges = footbridges;
        this.region = region;
        this.repository = repository;
        this.properties = properties;
        this.overpass = overpass;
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
            if (!region.contains(row.lat(), row.lng())) {
                errors.add(new BarrierCsv.LineError(row.line(), "지원 지역(안양시) 밖이에요."));
                continue;
            }
            toSave.add(Barrier.of(row.type(), row.placeName(), row.lat(), row.lng(), row.detail(), row.available(),
                    Barrier.SOURCE_PUBLIC_DATA, null));
        }
        repository.saveAll(toSave);
        return new ImportResult(toSave.size(), deleted, errors);
    }

    /**
     * OpenStreetMap 에서 안양 범위의 계단·엘리베이터·턱을 읽는다. (DB 트랜잭션 밖: 외부 호출이 길 수 있음)
     */
    public List<OsmBarriers.Item> fetchOsm() {
        double[] box = region.box();
        List<OsmBarriers.Item> items = OsmBarriers.parse(
                        overpass.query(OsmBarriers.query(box[0], box[1], box[2], box[3]))).stream()
                .filter(i -> region.contains(i.lat(), i.lng()))
                .toList();
        items = ElevatorNames.fill(items,
                landmarks(items.stream().filter(ElevatorNames::unnamed).toList(), ElevatorNames::query), footbridges.all());
        return StairNames.fill(items,
                landmarks(items.stream().filter(StairNames::unnamed).toList(), StairNames::query), footbridges.all());
    }

    /** 이름 없는 장벽 주변 시설. 이름은 없어도 되는 정보라, 못 받으면 장벽만이라도 넣는다 */
    private JsonNode landmarks(List<OsmBarriers.Item> unnamed, Function<List<OsmBarriers.Item>, String> query) {
        if (unnamed.isEmpty()) {
            return MissingNode.getInstance();
        }
        try {
            return overpass.query(query.apply(unnamed));
        } catch (ApiException e) {
            log.warn("이름 없는 {} {}곳의 주변 시설을 받지 못해 육교 이름만 붙여요.", unnamed.get(0).type(), unnamed.size());
            return MissingNode.getInstance();
        }
    }

    /**
     * 전에 가져온 OSM 장벽은 지우고 새로 넣는다. (공공데이터·제보로 생긴 장벽은 그대로)
     * 그래서 관리자가 OSM 장벽을 고친 내용은 다시 가져오면 사라진다. 고칠 일이 있으면 OpenStreetMap 에서 고친다.
     */
    @Transactional
    public OsmImportResult saveOsm(List<OsmBarriers.Item> items) {
        int deleted = repository.deleteBySource(Barrier.SOURCE_OSM);
        List<Barrier> toSave = items.stream()
                .filter(i -> region.contains(i.lat(), i.lng()))
                .map(i -> {
                    Barrier b = Barrier.of(i.type(), i.placeName(), i.lat(), i.lng(), i.detail(), i.available(),
                            Barrier.SOURCE_OSM, null);
                    return i.line() == null ? b : b.withLine(i.line()[0], i.line()[1], i.line()[2], i.line()[3]);
                })
                .toList();
        repository.saveAll(toSave);
        return new OsmImportResult(count(toSave, BarrierType.STAIRS), count(toSave, BarrierType.ELEVATOR),
                count(toSave, BarrierType.CURB), deleted);
    }

    private static int count(List<Barrier> list, BarrierType type) {
        return (int) list.stream().filter(b -> b.barrierType() == type).count();
    }

    private void checkArea(double lat, double lng) {
        if (!region.contains(lat, lng)) {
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

    /** OSM 가져오기 결과: 종류별 개수와 지운 이전 OSM 장벽 수 */
    public record OsmImportResult(int stairs, int elevators, int curbs, int deletedBefore) {
    }
}
