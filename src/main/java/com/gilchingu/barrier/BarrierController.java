package com.gilchingu.barrier;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.gilchingu.common.ApiException;

import jakarta.validation.Valid;

@RestController
public class BarrierController {

    private final BarrierService barrierService;

    public BarrierController(BarrierService barrierService) {
        this.barrierService = barrierService;
    }

    /** 이동장벽 목록 (누구나). 예: /api/barriers?type=ELEVATOR&lat=37.39&lng=126.96&radiusM=500 */
    @GetMapping("/api/barriers")
    public List<BarrierResponse> list(@RequestParam(required = false) BarrierType type,
                                      @RequestParam(required = false) Double lat,
                                      @RequestParam(required = false) Double lng,
                                      @RequestParam(required = false) Integer radiusM) {
        return barrierService.list(type, lat, lng, radiusM);
    }

    // ---------- 관리자 ----------

    @PostMapping("/api/admin/barriers")
    @ResponseStatus(HttpStatus.CREATED)
    public BarrierResponse create(@Valid @RequestBody BarrierService.BarrierRequest request) {
        return barrierService.create(request);
    }

    /** 이용 가능 여부(엘리베이터 고장·공사 끝남 등)와 설명 고치기 */
    @PatchMapping("/api/admin/barriers/{id}")
    public BarrierResponse update(@PathVariable Long id, @Valid @RequestBody BarrierService.BarrierUpdateRequest request) {
        return barrierService.update(id, request);
    }

    @DeleteMapping("/api/admin/barriers/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        barrierService.delete(id);
    }

    /**
     * OpenStreetMap 에서 안양 범위의 계단·엘리베이터·턱 가져오기. 전에 가져온 OSM 장벽은 새 값으로 바뀐다.
     * 공용 서버라 붐비면 502 OSM_FETCH_FAILED (잠시 뒤 다시).
     */
    @PostMapping("/api/admin/barriers/import-osm")
    public BarrierService.OsmImportResult importOsm() {
        return barrierService.saveOsm(barrierService.fetchOsm());
    }

    /** 공공데이터 CSV 올리기 (form-data: file). replace=true 면 기존 공공데이터를 바꿔 넣는다. */
    @PostMapping(value = "/api/admin/barriers/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public BarrierService.ImportResult importCsv(@RequestParam("file") MultipartFile file,
                                                 @RequestParam(defaultValue = "false") boolean replace) {
        String text;
        try {
            text = new String(file.getBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_FILE", "파일을 읽지 못했어요.");
        }
        return barrierService.importCsv(text, replace);
    }
}
