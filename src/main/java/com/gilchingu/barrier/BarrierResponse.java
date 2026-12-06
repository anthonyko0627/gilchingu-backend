package com.gilchingu.barrier;

import java.time.LocalDateTime;

/** 이동장벽 한 건 (프론트 mockBarriers 와 같은 모양) */
public record BarrierResponse(Long id, String type, String placeName, double lat, double lng, String detail,
                              boolean available, String source, LocalDateTime updatedAt) {
    public static BarrierResponse from(Barrier b) {
        return new BarrierResponse(b.getId(), b.getType(), b.getPlaceName(), b.lat(), b.lng(), b.getDetail(),
                Boolean.TRUE.equals(b.getAvailable()), b.getSource(), b.getUpdatedAt());
    }
}
