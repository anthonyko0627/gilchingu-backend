package com.gilchingu.member;

import java.time.LocalDateTime;

import org.hibernate.annotations.UpdateTimestamp;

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

    @Column(name = "member_id", nullable = false, unique = true)
    private Long memberId;

    @Column(name = "max_slope_level", nullable = false)
    private Integer maxSlopeLevel;

    @Column(name = "avoid_stairs", nullable = false)
    private Boolean avoidStairs;

    @Column(name = "avoid_curb", nullable = false)
    private Boolean avoidCurb;

    @Column(name = "prefer_elevator", nullable = false)
    private Boolean preferElevator;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected MoveCondition() {
    }

    /** 기본값: 경사 3단계까지, 계단·단차 피함, 엘리베이터 우선 */
    public static MoveCondition defaults(Long memberId) {
        MoveCondition c = new MoveCondition();
        c.memberId = memberId;
        c.change(3, true, true, true);
        return c;
    }

    public void change(int maxSlopeLevel, boolean avoidStairs, boolean avoidCurb, boolean preferElevator) {
        this.maxSlopeLevel = maxSlopeLevel;
        this.avoidStairs = avoidStairs;
        this.avoidCurb = avoidCurb;
        this.preferElevator = preferElevator;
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
