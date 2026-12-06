package com.gilchingu.barrier;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface BarrierRepository extends JpaRepository<Barrier, Long> {

    /** 사각형 범위 안의 장벽 (경로 근처 장벽을 찾을 때 먼저 넓게 거른다) */
    List<Barrier> findByLatitudeBetweenAndLongitudeBetween(BigDecimal minLat, BigDecimal maxLat,
                                                           BigDecimal minLng, BigDecimal maxLng);

    List<Barrier> findAllByOrderByUpdatedAtDesc();

    List<Barrier> findByTypeOrderByUpdatedAtDesc(String type);

    @Modifying
    @Query("delete from Barrier b where b.source = :source")
    int deleteBySource(String source);

    boolean existsByReportId(Long reportId);
}
