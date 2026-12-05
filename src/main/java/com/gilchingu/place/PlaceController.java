package com.gilchingu.place;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/places")
public class PlaceController {

    private final KakaoLocalClient kakaoLocalClient;

    public PlaceController(KakaoLocalClient kakaoLocalClient) {
        this.kakaoLocalClient = kakaoLocalClient;
    }

    /** 장소 검색 (카카오 로컬 API 실시간 호출, 저장하지 않음) */
    @GetMapping("/search")
    public List<PlaceResponse> search(@RequestParam String query,
                                      @RequestParam(required = false) Double lat,
                                      @RequestParam(required = false) Double lng) {
        if (query.isBlank()) {
            return List.of();
        }
        return kakaoLocalClient.searchKeyword(query.trim(), lat, lng);
    }
}
