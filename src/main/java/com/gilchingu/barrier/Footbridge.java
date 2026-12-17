package com.gilchingu.barrier;

import com.gilchingu.route.LatLng;

/** 육교 한 곳과 계단 없이 오르내리는 방법 (안양시 육교정보) */
public record Footbridge(String name, Access access, LatLng point) {

    public enum Access {
        /** 승강기 */
        ELEVATOR,
        /** 경사로 (경사도는 데이터에 없음) */
        RAMP,
        /** 둘 다 없음: 계단으로만 건넌다 */
        NONE
    }
}
