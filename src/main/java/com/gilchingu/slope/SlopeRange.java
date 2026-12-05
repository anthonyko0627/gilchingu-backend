package com.gilchingu.slope;

/** 경사 단계 하나의 범위. maxPercent 가 null 이면 상한 없음. */
public record SlopeRange(int level, double minPercent, Double maxPercent) {

    public boolean includes(double percent) {
        return percent >= minPercent && (maxPercent == null || percent < maxPercent);
    }

    public static SlopeRange from(SlopeLevel s) {
        return new SlopeRange(s.getLevel(), s.getMinPercent().doubleValue(),
                s.getMaxPercent() == null ? null : s.getMaxPercent().doubleValue());
    }
}
