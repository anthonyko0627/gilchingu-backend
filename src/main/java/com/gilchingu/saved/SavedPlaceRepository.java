package com.gilchingu.saved;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SavedPlaceRepository extends JpaRepository<SavedPlace, Long> {

    List<SavedPlace> findByMemberIdOrderByCreatedAtDesc(Long memberId);

    Optional<SavedPlace> findByIdAndMemberId(Long id, Long memberId);

    boolean existsByMemberIdAndRoadAddress(Long memberId, String roadAddress);

    /** 회원 탈퇴 때 */
    long deleteByMemberId(Long memberId);
}
