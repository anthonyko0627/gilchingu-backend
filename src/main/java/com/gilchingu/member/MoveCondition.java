package com.gilchingu.member;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** ② 이동조건 (회원 1명당 1개) */
@Entity
@Table(name = "move_condition")
public class MoveCondition {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "condition_id")
    private Long id;

    @Column(name = "member_id")
    private Long memberId;

    @Column(name = "max_slope_level")
    private Integer maxSlopeLevel;

    @Column(name = "avoid_stairs")
    private Boolean avoidStairs;

    @Column(name = "avoid_curb")
    private Boolean avoidCurb;

    @Column(name = "prefer_elevator")
    private Boolean preferElevator;

    @Column(name = "updated_at", insertable = false, updatable = false)
    private LocalDateTime updatedAt;

    protected MoveCondition() {
    }

    public Long getId() {
        return id;
    }

    public Long getMemberId() {
        return memberId;
    }

    public Integer getMaxSlopeLevel() {
        return maxSlopeLevel;
    }

    public Boolean getAvoidStairs() {
        return avoidStairs;
    }

    public Boolean getAvoidCurb() {
        return avoidCurb;
    }

    public Boolean getPreferElevator() {
        return preferElevator;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
