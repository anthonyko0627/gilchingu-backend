package com.gilchingu.saved;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.gilchingu.address.AddressService;
import com.gilchingu.address.JusoClient;
import com.gilchingu.address.NormalizedAddress;
import com.gilchingu.member.MemberService;
import com.gilchingu.route.LatLng;
import com.gilchingu.saved.SavedDtos.EndpointDto;
import com.gilchingu.saved.SavedDtos.SavePlaceRequest;

/** 카카오 검색 결과(장소명·주소·좌표)는 DB 에 저장하지 않고 행안부 값으로 바꿔 저장한다 */
class KakaoDataNotStoredTest {

    private static final JusoClient.JusoAddress CITY_HALL = new JusoClient.JusoAddress(
            "경기도 안양시 동안구 시민대로 235 (관양동)", "4117310200", "1", "0", "235", "0", "안양시청");

    private final JusoClient juso = mock(JusoClient.class);
    private final SavedService service = new SavedService(mock(SavedPlaceRepository.class),
            mock(SavedRouteRepository.class), mock(RecentRouteRepository.class), newAddressService(),
            mock(MemberService.class));

    private AddressService newAddressService() {
        when(juso.configured()).thenReturn(true);
        return new AddressService(juso);
    }

    @Test
    void 경로_출발지는_행안부_건물명_주소_좌표로_바꾼다() {
        when(juso.search("경기 안양시 동안구 시민대로 235")).thenReturn(Optional.of(CITY_HALL));
        when(juso.coordinate(CITY_HALL)).thenReturn(Optional.of(new LatLng(37.39431, 126.95681)));

        Endpoint e = service.endpoint(new EndpointDto("안양시청 (카카오)", "경기 안양시 동안구 시민대로 235", 37.3943, 126.9568));

        assertEquals("안양시청", e.getName());
        assertEquals("경기도 안양시 동안구 시민대로 235 (관양동)", e.getAddress());
        assertEquals(37.39431, e.getLat().doubleValue(), 1e-7);
    }

    @Test
    void 행안부에서_못_찾으면_이름_주소_없이_좌표만_남긴다() {
        when(juso.search(anyString())).thenReturn(Optional.empty());

        Endpoint e = service.endpoint(new EndpointDto("어떤 가게", "경기 안양시 어딘가 1", 37.39, 126.95));

        assertNull(e.getName());
        assertEquals(Endpoint.NO_NAME, e.getAddress());
    }

    @Test
    void 주소가_없는_현재_위치는_행안부에_묻지_않고_그대로() {
        Endpoint e = service.endpoint(new EndpointDto("현재 위치", "", 37.39, 126.95));

        assertEquals("현재 위치", e.getName());
        verify(juso, never()).search(any());
    }

    @Test
    void 이름없는_두_곳은_같은_곳으로_보지_않는다() {
        Endpoint a = new Endpoint(null, null, 37.39, 126.95);
        Endpoint b = new Endpoint(null, null, 37.40, 126.96);
        assertEquals(false, a.samePlace(b));
    }

    @Test
    void 저장장소는_카카오_장소명_대신_행안부_건물명을_쓴다() {
        SavePlaceRequest req = new SavePlaceRequest(null, "안양시청 (카카오)", "경기 안양시 동안구 시민대로 235", null,
                37.3943, 126.9568);
        SavedPlace p = SavedService.toPlace(1L, req,
                new NormalizedAddress("경기도 안양시 동안구 시민대로 235 (관양동)", 37.39431, 126.95681, true, "안양시청"));

        assertEquals("안양시청", p.getPlaceName());
        assertEquals("안양시청", p.getAlias());
    }

    @Test
    void 사용자가_정한_별칭은_그대로() {
        SavePlaceRequest req = new SavePlaceRequest("우리 집", "OO아파트 (카카오)", "경기 안양시 어딘가 1", null, 37.39, 126.95);
        SavedPlace p = SavedService.toPlace(1L, req,
                new NormalizedAddress("경기도 안양시 어딘가 1", 37.39, 126.95, true, null));

        assertEquals("우리 집", p.getAlias());
        assertNull(p.getPlaceName());
    }
}
