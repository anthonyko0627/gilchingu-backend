package com.gilchingu.slope;

import java.math.BigDecimal;

public record SlopeLevelResponse(
        int level,
        String name,
        BigDecimal minPercent,
        BigDecimal maxPercent,
        String color,
        String description
) {
    public static SlopeLevelResponse from(SlopeLevel s) {
        return new SlopeLevelResponse(s.getLevel(), s.getName(), s.getMinPercent(), s.getMaxPercent(),
                s.getColor(), s.getDescription());
    }
}
