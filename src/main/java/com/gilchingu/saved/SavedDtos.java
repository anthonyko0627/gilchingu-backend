package com.gilchingu.saved;

import java.time.LocalDateTime;

import com.gilchingu.common.Decimals;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 저장 장소·경로·최근 경로 요청·응답 모양. 프론트엔드 lib/store.js 와 같은 이름을 쓴다. */
public final class SavedDtos {

    private SavedDtos() {
    }

    /** 장소 저장 요청 (카카오 검색 결과 그대로 보내면 된다) */
    public record SavePlaceRequest(
            @Size(max = 30) String alias,
            @Size(max = 100) String name,
            String roadAddress,
            String address,
            @NotNull Double lat,
            @NotNull Double lng
    ) {
    }

    public record PlaceResponse(Long id, String alias, String name, String roadAddress, double lat, double lng,
                                LocalDateTime createdAt) {
        public static PlaceResponse from(SavedPlace p) {
            return new PlaceResponse(p.getId(), p.getAlias(), p.getPlaceName() == null ? p.getAlias() : p.getPlaceName(),
                    p.getRoadAddress(), Decimals.toDouble(p.getLatitude()), Decimals.toDouble(p.getLongitude()),
                    p.getCreatedAt());
        }
    }

    public record RenamePlaceRequest(@NotBlank @Size(max = 30) String alias) {
    }

    /** 출발지·도착지 (프론트 pick(): name, roadAddress, lat, lng) */
    public record EndpointDto(@Size(max = 100) String name, String roadAddress, @NotNull Double lat,
                              @NotNull Double lng) {
        public Endpoint toEntity() {
            String address = roadAddress == null ? null : (roadAddress.length() > 200 ? roadAddress.substring(0, 200) : roadAddress);
            return new Endpoint(name, address, lat, lng);
        }

        /** 주소 없이 저장한 곳(예: "현재 위치")은 주소 칸에 이름이 들어 있으므로 roadAddress 를 비워서 돌려준다. */
        public static EndpointDto from(Endpoint e) {
            boolean noAddress = e.getAddress().equals(e.getName()) || Endpoint.NO_NAME.equals(e.getAddress());
            return new EndpointDto(e.getName() == null ? e.getAddress() : e.getName(), noAddress ? "" : e.getAddress(),
                    Decimals.toDouble(e.getLat()), Decimals.toDouble(e.getLng()));
        }
    }

    public record SaveRouteRequest(
            @Size(max = 30) String name,
            @NotNull @Valid EndpointDto origin,
            @NotNull @Valid EndpointDto destination,
            @Min(1) @Max(5) Integer maxSlopeLevel,
            @Min(0) Integer distanceM,
            @Min(0) Integer durationMin
    ) {
    }

    public record RouteResponse(Long id, String name, EndpointDto origin, EndpointDto destination,
                                Integer maxSlopeLevel, Integer distanceM, Integer durationMin, LocalDateTime createdAt) {
        public static RouteResponse from(SavedRoute r) {
            return new RouteResponse(r.getId(), r.getName(), EndpointDto.from(r.getOrigin()),
                    EndpointDto.from(r.getDestination()), r.getMaxSlopeLevel(), r.getDistanceM(), r.getDurationMin(),
                    r.getCreatedAt());
        }
    }

    public record RenameRouteRequest(@NotBlank @Size(max = 30) String name) {
    }

    public record AddRecentRequest(@NotNull @Valid EndpointDto origin, @NotNull @Valid EndpointDto destination) {
    }

    public record RecentResponse(Long id, EndpointDto origin, EndpointDto destination, LocalDateTime searchedAt) {
        public static RecentResponse from(RecentRoute r) {
            return new RecentResponse(r.getId(), EndpointDto.from(r.getOrigin()), EndpointDto.from(r.getDestination()),
                    r.getSearchedAt());
        }
    }
}
