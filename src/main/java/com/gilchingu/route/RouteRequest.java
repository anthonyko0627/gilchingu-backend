package com.gilchingu.route;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record RouteRequest(
        @NotNull @Valid Point origin,
        @NotNull @Valid Point destination,
        @Valid Condition condition
) {
    public record Point(String name, @NotNull Double lat, @NotNull Double lng) {
        public LatLng toLatLng() {
            return new LatLng(lat, lng);
        }
    }

    /** 이동 조건. 비회원은 화면에서 고른 값을 그대로 보낸다. */
    public record Condition(
            @Min(1) @Max(5) Integer maxSlopeLevel,
            Boolean avoidStairs,
            Boolean avoidCurb,
            Boolean preferElevator
    ) {
        public static Condition defaults() {
            return new Condition(3, true, true, true);
        }

        public int maxSlopeLevelOrDefault() {
            return maxSlopeLevel == null ? 3 : maxSlopeLevel;
        }

        public boolean avoidStairsOrDefault() {
            return avoidStairs == null || avoidStairs;
        }

        public boolean avoidCurbOrDefault() {
            return avoidCurb == null || avoidCurb;
        }

        public boolean preferElevatorOrDefault() {
            return preferElevator == null || preferElevator;
        }
    }

    public Condition conditionOrDefault() {
        return condition == null ? Condition.defaults() : condition;
    }
}
