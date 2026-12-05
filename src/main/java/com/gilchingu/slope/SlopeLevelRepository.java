package com.gilchingu.slope;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SlopeLevelRepository extends JpaRepository<SlopeLevel, Integer> {

    List<SlopeLevel> findAllByOrderByLevelAsc();
}
