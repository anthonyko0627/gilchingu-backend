package com.gilchingu.report;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ReportRepository extends JpaRepository<Report, Long> {

    List<Report> findByMemberIdOrderByCreatedAtDesc(Long memberId);

    List<Report> findAllByOrderByCreatedAtDesc();

    List<Report> findByStatusOrderByCreatedAtAsc(String status);

    List<Report> findByMemberId(Long memberId);

    List<Report> findByHandlerId(Long handlerId);
}
