package com.gilchingu.slope;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/slope-levels")
public class SlopeLevelController {

    private final SlopeLevelRepository repository;

    public SlopeLevelController(SlopeLevelRepository repository) {
        this.repository = repository;
    }

    /** 경사 5단계 기준표 */
    @GetMapping
    public List<SlopeLevelResponse> list() {
        return repository.findAllByOrderByLevelAsc().stream().map(SlopeLevelResponse::from).toList();
    }
}
