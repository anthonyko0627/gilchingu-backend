package com.gilchingu.saved;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface RecentRouteRepository extends JpaRepository<RecentRoute, Long> {

    List<RecentRoute> findByMemberIdOrderBySearchedAtDescIdDesc(Long memberId);

    Optional<RecentRoute> findByIdAndMemberId(Long id, Long memberId);

    @Modifying
    @Query("delete from RecentRoute r where r.memberId = :memberId")
    int deleteAllByMemberId(Long memberId);

    /** 회원 탈퇴 때 */
    long deleteByMemberId(Long memberId);
}
