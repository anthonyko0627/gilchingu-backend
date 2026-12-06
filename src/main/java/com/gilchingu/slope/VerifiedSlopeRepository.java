package com.gilchingu.slope;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface VerifiedSlopeRepository extends JpaRepository<VerifiedSlope, Long> {

    List<VerifiedSlope> findByLatitudeBetweenAndLongitudeBetween(BigDecimal minLat, BigDecimal maxLat,
                                                                 BigDecimal minLng, BigDecimal maxLng);

    List<VerifiedSlope> findAllByOrderByUpdatedAtDesc();

    boolean existsByReportId(Long reportId);
}
