package com.gilchingu.saved;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SavedRouteRepository extends JpaRepository<SavedRoute, Long> {

    List<SavedRoute> findByMemberIdOrderByCreatedAtDesc(Long memberId);

    Optional<SavedRoute> findByIdAndMemberId(Long id, Long memberId);

    /** 회원 탈퇴 때 */
    long deleteByMemberId(Long memberId);
}
