package com.gilchingu.member;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface MoveConditionRepository extends JpaRepository<MoveCondition, Long> {

    Optional<MoveCondition> findByMemberId(Long memberId);
}
