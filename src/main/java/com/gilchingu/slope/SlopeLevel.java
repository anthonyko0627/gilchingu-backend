package com.gilchingu.slope;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** ③ 경사기준 */
@Entity
@Table(name = "slope_level")
public class SlopeLevel {

    @Id
    private Integer level;

    private String name;

    @Column(name = "min_percent")
    private BigDecimal minPercent;

    /** 5단계는 상한이 없어서 null */
    @Column(name = "max_percent")
    private BigDecimal maxPercent;

    private String color;

    private String description;

    protected SlopeLevel() {
    }

    public Integer getLevel() {
        return level;
    }

    public String getName() {
        return name;
    }

    public BigDecimal getMinPercent() {
        return minPercent;
    }

    public BigDecimal getMaxPercent() {
        return maxPercent;
    }

    public String getColor() {
        return color;
    }

    public String getDescription() {
        return description;
    }
}
