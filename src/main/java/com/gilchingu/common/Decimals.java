package com.gilchingu.common;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** DB의 DECIMAL(10,7) 위도·경도, DECIMAL(5,2) 경사도 값을 다룬다. */
public final class Decimals {

    private Decimals() {
    }

    public static BigDecimal coord(double value) {
        return BigDecimal.valueOf(value).setScale(7, RoundingMode.HALF_UP);
    }

    public static BigDecimal percent(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }

    public static double toDouble(BigDecimal value) {
        return value == null ? 0 : value.doubleValue();
    }
}
