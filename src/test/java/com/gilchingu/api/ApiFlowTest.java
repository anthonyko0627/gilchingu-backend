package com.gilchingu.api;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gilchingu.barrier.OverpassClient;
import com.gilchingu.auth.GoogleTokenVerifier;
import com.gilchingu.auth.GoogleUser;
import com.gilchingu.route.LatLng;
import com.gilchingu.route.elevation.OpenMeteoElevationClient;
import com.gilchingu.route.tmap.TmapPedestrianClient;
import com.gilchingu.route.tmap.TmapRoute;

/**
 * 로그인 → 내 정보·이동 조건 → 저장 → 제보 → 관리자 처리 → 경로 검색 반영까지 한 번에 확인한다.
 * 구글·T맵·고도 API 는 가짜로 바꾼다. DB 는 메모리 DB.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ApiFlowTest {

    private static final double M = 1 / 111_195.0;
    private static final LatLng START = new LatLng(37.39, 126.95);
    private static final LatLng END = new LatLng(37.39 + 400 * M, 126.95);

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;
    @Autowired
    JdbcTemplate jdbc;

    @MockBean
    GoogleTokenVerifier google;
    @MockBean
    TmapPedestrianClient tmap;
    @MockBean
    OpenMeteoElevationClient elevation;
    @MockBean
    OverpassClient overpass;

    @BeforeEach
    void setUp() {
        jdbc.update("insert into \"slope_level\" (\"level\",\"name\",\"min_percent\",\"max_percent\",\"color\",\"description\") values "
                + "(1,'평지',0,2,'#6CC4A4',''),(2,'완만',2,5,'#F2C94C',''),(3,'보통',5,8.33,'#F2994A',''),"
                + "(4,'가파름',8.33,12,'#C9463F',''),(5,'매우 가파름',12,null,'#7A1F3D','')");
        when(google.verify("user-token")).thenReturn(new GoogleUser("sub-user", "user@test.com", "사용자"));
        when(google.verify("other-token")).thenReturn(new GoogleUser("sub-other", "other@test.com", "다른 사람"));
        when(google.verify("admin-token")).thenReturn(new GoogleUser("sub-admin", "admin@test.com", "관리자"));
        // 북쪽으로 400m 곧게 가는 평지 길 하나
        when(tmap.route(any(), any(), any(), any(), anyString()))
                .thenReturn(new TmapRoute("0", List.of(START, END), 400, 360, 0, List.of(), List.of()));
        when(elevation.elevations(any())).thenAnswer(inv -> {
            List<?> points = inv.getArgument(0);
            List<Double> flat = new ArrayList<>();
            points.forEach(p -> flat.add(10.0));
            return flat;
        });
    }

    // ---------- 로그인 ----------

    @Test
    void 처음_오면_약관_동의를_받고_가입한다() throws Exception {
        mvc.perform(post("/api/auth/google").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"user-token\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.signupRequired").value(true))
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andExpect(jsonPath("$.profile.email").value("user@test.com"));

        String token = login("user-token");
        mvc.perform(auth(get("/api/me"), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("user@test.com"))
                .andExpect(jsonPath("$.role").value("MEMBER"))
                .andExpect(jsonPath("$.settings.fontSize").value("NORMAL"))
                .andExpect(jsonPath("$.settings.notify").value(true))
                .andExpect(jsonPath("$.condition.maxSlopeLevel").value(3));

        // 두 번째부터는 약관 없이 바로 로그인
        mvc.perform(post("/api/auth/google").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"user-token\"}"))
                .andExpect(jsonPath("$.signupRequired").value(false))
                .andExpect(jsonPath("$.accessToken").isString());
    }

    @Test
    void 가입할_때_알림을_거부하면_처음부터_꺼진_채로_만든다() throws Exception {
        JsonNode res = body(mvc.perform(post("/api/auth/google").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"user-token\",\"agreeTerms\":true,\"notify\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.member.settings.notify").value(false)));
        mvc.perform(auth(get("/api/me"), res.get("accessToken").asText()))
                .andExpect(jsonPath("$.settings.notify").value(false));
    }

    @Test
    void 토큰이_없거나_틀리면_401() throws Exception {
        mvc.perform(get("/api/me")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_REQUIRED"));
        mvc.perform(get("/api/me").header("Authorization", "Bearer abc.def.ghi"))
                .andExpect(status().isUnauthorized());
        // 누구나 쓰는 주소는 그대로
        mvc.perform(get("/api/slope-levels")).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(5)));
        mvc.perform(get("/api/barriers")).andExpect(status().isOk());
    }

    @Test
    void 설정과_이동_조건을_저장한다() throws Exception {
        String token = login("user-token");
        mvc.perform(auth(patch("/api/me/settings"), token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fontSize\":\"XLARGE\",\"notify\":false,\"mobility\":\"WHEELCHAIR\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.settings.fontSize").value("XLARGE"))
                .andExpect(jsonPath("$.settings.notify").value(false))
                .andExpect(jsonPath("$.mobility").value("WHEELCHAIR"));
        mvc.perform(auth(patch("/api/me/settings"), token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fontSize\":\"SMALL\"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(auth(put("/api/me/condition"), token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"maxSlopeLevel\":2,\"avoidStairs\":true,\"avoidCurb\":false,\"preferElevator\":true}"))
                .andExpect(status().isOk());
        mvc.perform(auth(get("/api/me/condition"), token))
                .andExpect(jsonPath("$.maxSlopeLevel").value(2))
                .andExpect(jsonPath("$.avoidCurb").value(false));
        mvc.perform(auth(put("/api/me/condition"), token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"maxSlopeLevel\":6,\"avoidStairs\":true,\"avoidCurb\":true,\"preferElevator\":true}"))
                .andExpect(status().isBadRequest());
    }

    // ---------- 저장 ----------

    @Test
    void 장소를_저장하고_다른_사람은_못_건드린다() throws Exception {
        String token = login("user-token");
        String place = "{\"name\":\"평촌중앙공원\",\"roadAddress\":\"경기 안양시 동안구 시민대로 235\",\"lat\":37.3895,\"lng\":126.9622}";
        JsonNode saved = body(mvc.perform(auth(post("/api/me/places"), token).contentType(MediaType.APPLICATION_JSON)
                        .content(place))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.alias").value("평촌중앙공원"))
                .andExpect(jsonPath("$.roadAddress").value("경기 안양시 동안구 시민대로 235")));
        long id = saved.get("id").asLong();

        mvc.perform(auth(post("/api/me/places"), token).contentType(MediaType.APPLICATION_JSON).content(place))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_PLACE"));

        mvc.perform(auth(patch("/api/me/places/" + id), token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"alias\":\"우리 공원\"}"))
                .andExpect(jsonPath("$.alias").value("우리 공원"))
                .andExpect(jsonPath("$.name").value("평촌중앙공원"));

        String other = login("other-token");
        mvc.perform(auth(delete("/api/me/places/" + id), other)).andExpect(status().isNotFound());
        mvc.perform(auth(get("/api/me/places"), other)).andExpect(jsonPath("$", hasSize(0)));

        mvc.perform(auth(delete("/api/me/places/" + id), token)).andExpect(status().isNoContent());
        mvc.perform(auth(get("/api/me/places"), token)).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void 경로를_저장하고_이름을_바꾼다() throws Exception {
        String token = login("user-token");
        String route = "{\"origin\":{\"name\":\"현재 위치\",\"lat\":37.3943,\"lng\":126.9568},"
                + "\"destination\":{\"name\":\"평촌중앙공원\",\"roadAddress\":\"경기 안양시 동안구 시민대로 235\",\"lat\":37.3895,\"lng\":126.9622},"
                + "\"maxSlopeLevel\":2,\"distanceM\":850,\"durationMin\":14}";
        JsonNode saved = body(mvc.perform(auth(post("/api/me/routes"), token).contentType(MediaType.APPLICATION_JSON)
                        .content(route))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("현재 위치 → 평촌중앙공원"))
                .andExpect(jsonPath("$.origin.name").value("현재 위치"))
                .andExpect(jsonPath("$.origin.roadAddress").value(""))
                .andExpect(jsonPath("$.destination.roadAddress").value("경기 안양시 동안구 시민대로 235")));
        mvc.perform(auth(patch("/api/me/routes/" + saved.get("id").asLong()), token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"병원 가는 길\"}"))
                .andExpect(jsonPath("$.name").value("병원 가는 길"));
        mvc.perform(auth(get("/api/me/routes"), token)).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void 최근_경로는_20개까지_같은_길은_맨_위로() throws Exception {
        String token = login("user-token");
        for (int i = 0; i < 22; i++) {
            addRecent(token, "출발" + i, 37.39 + i * 0.001);
        }
        JsonNode list = body(mvc.perform(auth(get("/api/me/recent-routes"), token)).andExpect(jsonPath("$", hasSize(20))));
        assertEqualsText("출발21", list.get(0).get("origin").get("name").asText());

        addRecent(token, "출발5", 37.39 + 5 * 0.001); // 다시 찾음
        list = body(mvc.perform(auth(get("/api/me/recent-routes"), token)).andExpect(jsonPath("$", hasSize(20))));
        assertEqualsText("출발5", list.get(0).get("origin").get("name").asText());

        mvc.perform(auth(delete("/api/me/recent-routes"), token)).andExpect(status().isNoContent());
        mvc.perform(auth(get("/api/me/recent-routes"), token)).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void 기기_데이터를_계정으로_옮긴다() throws Exception {
        String token = login("user-token");
        String body = """
                {"condition":{"maxSlopeLevel":2,"avoidStairs":true,"avoidCurb":true,"preferElevator":false},
                 "mobility":"STROLLER","settings":{"fontSize":"LARGE","notify":false},
                 "savedPlaces":[
                   {"alias":"집","name":"우리집","roadAddress":"경기 안양시 동안구 관평로 1","lat":37.39,"lng":126.96},
                   {"alias":"집2","name":"같은 집","roadAddress":"경기 안양시 동안구 관평로 1","lat":37.39,"lng":126.96}],
                 "savedRoutes":[{"name":"새 길","origin":{"name":"A","lat":37.39,"lng":126.95},"destination":{"name":"B","lat":37.391,"lng":126.95}},
                                {"name":"옛 길","origin":{"name":"C","lat":37.39,"lng":126.95},"destination":{"name":"D","lat":37.391,"lng":126.95}}],
                 "recentRoutes":[{"origin":{"name":"최신","lat":37.39,"lng":126.95},"destination":{"name":"X","lat":37.391,"lng":126.95}},
                                 {"origin":{"name":"예전","lat":37.392,"lng":126.95},"destination":{"name":"Y","lat":37.393,"lng":126.95}}]}
                """;
        mvc.perform(auth(post("/api/me/import"), token).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.placesAdded").value(1))
                .andExpect(jsonPath("$.placesSkipped").value(1))
                .andExpect(jsonPath("$.routesAdded").value(2));
        mvc.perform(auth(get("/api/me"), token))
                .andExpect(jsonPath("$.condition.maxSlopeLevel").value(2))
                .andExpect(jsonPath("$.settings.fontSize").value("LARGE"))
                .andExpect(jsonPath("$.mobility").value("STROLLER"));
        mvc.perform(auth(get("/api/me/recent-routes"), token))
                .andExpect(jsonPath("$[0].origin.name").value("최신"));
    }

    // ---------- 경로 검색 ----------

    @Test
    void 출발지와_도착지가_20m_안이면_T맵을_부르지_않고_TOO_CLOSE() throws Exception {
        mvc.perform(post("/api/routes").contentType(MediaType.APPLICATION_JSON).content(routeRequestTo(START.lat() + 15 * M)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("TOO_CLOSE"));
        org.mockito.Mockito.verifyNoInteractions(tmap);

        mvc.perform(post("/api/routes").contentType(MediaType.APPLICATION_JSON).content(routeRequestTo(START.lat() + 25 * M)))
                .andExpect(status().isOk());
    }

    // ---------- 제보 · 관리자 ----------

    @Test
    void 제보를_반영하면_경로_검색에_바로_쓰인다() throws Exception {
        String user = login("user-token");
        String admin = login("admin-token");

        // 처음에는 조건에 맞는 길
        mvc.perform(post("/api/routes").contentType(MediaType.APPLICATION_JSON).content(routeRequest(null)))
                .andExpect(jsonPath("$.noMatchingRoute").value(false))
                .andExpect(jsonPath("$.routes[0].curbCount").value(0));

        // 경로 한가운데 단차 제보 (사진 포함)
        MockMultipartFile report = new MockMultipartFile("report", "", MediaType.APPLICATION_JSON_VALUE,
                ("{\"type\":\"CURB\",\"placeName\":\"관평로 횡단보도\",\"lat\":" + (START.lat() + 200 * M)
                        + ",\"lng\":126.95,\"content\":\"보도 턱이 높아요\"}").getBytes(StandardCharsets.UTF_8));
        MockMultipartFile photo = new MockMultipartFile("photo", "a.png", "image/png", png());
        JsonNode created = body(mvc.perform(auth(multipart("/api/reports").file(report).file(photo), user))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("RECEIVED"))
                .andExpect(jsonPath("$.hasPhoto").value(true)));
        long reportId = created.get("id").asLong();

        // 사진: 본인·관리자만
        mvc.perform(auth(get("/api/reports/" + reportId + "/photo"), user))
                .andExpect(status().isOk()).andExpect(content().contentType(MediaType.IMAGE_PNG));
        mvc.perform(auth(get("/api/reports/" + reportId + "/photo"), login("other-token")))
                .andExpect(status().isNotFound());

        // 일반 회원은 관리자 주소를 못 쓴다
        mvc.perform(auth(get("/api/admin/reports"), user)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mvc.perform(auth(get("/api/admin/reports").param("status", "RECEIVED"), admin))
                .andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(auth(patch("/api/admin/reports/" + reportId), admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPLIED\",\"memo\":\"현장 확인했어요\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.report.status").value("APPLIED"))
                .andExpect(jsonPath("$.barrierId").isNumber());
        mvc.perform(auth(patch("/api/admin/reports/" + reportId), admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"REJECTED\"}"))
                .andExpect(status().isConflict());

        mvc.perform(auth(get("/api/me/reports"), user))
                .andExpect(jsonPath("$[0].status").value("APPLIED"))
                .andExpect(jsonPath("$[0].adminMemo").value("현장 확인했어요"));
        mvc.perform(get("/api/barriers").param("type", "CURB"))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].source").value("REPORT"));

        // 이제 단차 피함 조건에 걸린다
        mvc.perform(post("/api/routes").contentType(MediaType.APPLICATION_JSON).content(routeRequest(null)))
                .andExpect(jsonPath("$.noMatchingRoute").value(true))
                .andExpect(jsonPath("$.routes[0].curbCount").value(1))
                .andExpect(jsonPath("$.routes[0].warnings", hasItem("단차(턱) 1곳 포함")))
                .andExpect(jsonPath("$.routes[0].barriers[0].type").value("CURB"))
                .andExpect(jsonPath("$.routes[0].penaltyM").doesNotExist());

        // 로그인한 회원이 조건을 안 보내면 저장한 조건(단차 괜찮음)을 쓴다
        mvc.perform(auth(put("/api/me/condition"), user).contentType(MediaType.APPLICATION_JSON)
                .content("{\"maxSlopeLevel\":3,\"avoidStairs\":true,\"avoidCurb\":false,\"preferElevator\":true}"));
        mvc.perform(auth(post("/api/routes"), user).contentType(MediaType.APPLICATION_JSON).content(routeRequest(null)))
                .andExpect(jsonPath("$.noMatchingRoute").value(false));
    }

    @Test
    void 경사_제보는_잰_경사도로_반영하고_구간이_확인됨으로_바뀐다() throws Exception {
        String user = login("user-token");
        String admin = login("admin-token");
        JsonNode created = body(mvc.perform(auth(post("/api/reports"), user).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"STEEP\",\"lat\":" + (START.lat() + 100 * M)
                                + ",\"lng\":126.95,\"content\":\"생각보다 가팔라요\"}"))
                .andExpect(status().isCreated()));
        long id = created.get("id").asLong();

        mvc.perform(auth(patch("/api/admin/reports/" + id), admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPLIED\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SLOPE_PERCENT_REQUIRED"));
        mvc.perform(auth(patch("/api/admin/reports/" + id), admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPLIED\",\"slopePercent\":9.5}"))
                .andExpect(jsonPath("$.verifiedSlopeId").isNumber());

        mvc.perform(post("/api/routes").contentType(MediaType.APPLICATION_JSON).content(routeRequest("{\"maxSlopeLevel\":3}")))
                .andExpect(jsonPath("$.noMatchingRoute").value(true))
                .andExpect(jsonPath("$.routes[0].maxSlopeLevel").value(4))
                .andExpect(jsonPath("$.routes[0].sections[1].estimated").value(false));
    }

    @Test
    void 사진이_아닌_파일과_지원_지역_밖_제보는_거절한다() throws Exception {
        String user = login("user-token");
        MockMultipartFile report = new MockMultipartFile("report", "", MediaType.APPLICATION_JSON_VALUE,
                "{\"type\":\"ETC\",\"lat\":37.39,\"lng\":126.95,\"content\":\"내용\"}".getBytes(StandardCharsets.UTF_8));
        MockMultipartFile fake = new MockMultipartFile("photo", "a.png", "image/png", "<script>".getBytes());
        mvc.perform(auth(multipart("/api/reports").file(report).file(fake), user))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_PHOTO"));
        mvc.perform(auth(post("/api/reports"), user).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"ETC\",\"lat\":37.5665,\"lng\":126.978,\"content\":\"서울\"}"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(auth(post("/api/reports"), user).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"NOPE\",\"lat\":37.39,\"lng\":126.95,\"content\":\"x\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 관리자는_공공데이터_CSV_를_넣는다() throws Exception {
        String admin = login("admin-token");
        String csv = "type,place_name,latitude,longitude,detail,available\n"
                + "ELEVATOR,평촌역 1번 출구 엘리베이터,37.3943,126.9637,지상 ↔ 대합실,true\n"
                + "STAIRS,서울 계단,37.5665,126.978,,true\n";
        MockMultipartFile file = new MockMultipartFile("file", "b.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
        mvc.perform(auth(multipart("/api/admin/barriers/import").file(file), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imported").value(1))
                .andExpect(jsonPath("$.errors", hasSize(1)));
        JsonNode list = body(mvc.perform(get("/api/barriers").param("lat", "37.3943").param("lng", "126.9637"))
                .andExpect(jsonPath("$", hasSize(1))));
        long id = list.get(0).get("id").asLong();

        mvc.perform(auth(patch("/api/admin/barriers/" + id), admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"available\":false,\"detail\":\"점검 중\"}"))
                .andExpect(jsonPath("$.available").value(false));
        // 다시 넣으면(replace) 공공데이터만 바뀐다
        mvc.perform(auth(multipart("/api/admin/barriers/import").file(file).param("replace", "true"), admin))
                .andExpect(jsonPath("$.deletedBefore").value(1));
        mvc.perform(get("/api/barriers")).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void 관리자는_OpenStreetMap_계단과_엘리베이터를_가져오고_경로에_쓰인다() throws Exception {
        String admin = login("admin-token");
        double midLat = START.lat() + 200 * M;
        String osm = "{\"elements\":["
                + "{\"type\":\"way\",\"id\":1,\"geometry\":[{\"lat\":" + (midLat - 10 * M) + ",\"lon\":126.95},{\"lat\":" + (midLat + 10 * M) + ",\"lon\":126.95}],"
                + "\"tags\":{\"highway\":\"steps\",\"step_count\":\"12\",\"handrail\":\"yes\"}},"
                + "{\"type\":\"node\",\"id\":2,\"lat\":37.3943,\"lon\":126.9637,\"tags\":{\"highway\":\"elevator\",\"level\":\"0;-1\"}},"
                + "{\"type\":\"node\",\"id\":3,\"lat\":37.3943,\"lon\":126.9638,\"tags\":{\"kerb\":\"lowered\"}},"
                + "{\"type\":\"way\",\"id\":4,\"center\":{\"lat\":37.5665,\"lon\":126.978},\"tags\":{\"highway\":\"steps\"}}"
                + "]}";
        when(overpass.query(anyString())).thenReturn(json.readTree(osm));
        // 이름용 주변 시설 조회가 실패해도 장벽은 들어간다
        when(overpass.query(org.mockito.ArgumentMatchers.contains("around.e"))).thenThrow(new com.gilchingu.common.ApiException(
                org.springframework.http.HttpStatus.BAD_GATEWAY, "OSM_FETCH_FAILED", "붐빔"));

        mvc.perform(auth(post("/api/admin/barriers/import-osm"), login("user-token")))
                .andExpect(status().isForbidden());
        mvc.perform(auth(post("/api/admin/barriers/import-osm"), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stairs").value(1))
                .andExpect(jsonPath("$.elevators").value(1))
                .andExpect(jsonPath("$.curbs").value(0));
        mvc.perform(get("/api/barriers").param("type", "STAIRS"))
                .andExpect(jsonPath("$[0].source").value("OSM"))
                .andExpect(jsonPath("$[0].detail").value("12칸 · 손잡이 있음 · OSM way/1"));

        // 경로 한가운데의 계단: 계단을 피하는 조건이면 조건 초과
        mvc.perform(post("/api/routes").contentType(MediaType.APPLICATION_JSON)
                        .content(routeRequest("{\"maxSlopeLevel\":5,\"avoidStairs\":true}")))
                .andExpect(jsonPath("$.noMatchingRoute").value(true))
                .andExpect(jsonPath("$.routes[0].stairsCount").value(1))
                .andExpect(jsonPath("$.routes[0].warnings", hasItem("계단 1곳 포함")));

        // 다시 가져오면 OSM 장벽만 새로 바뀐다
        mvc.perform(auth(post("/api/admin/barriers/import-osm"), admin))
                .andExpect(jsonPath("$.deletedBefore").value(2));
        mvc.perform(get("/api/barriers")).andExpect(jsonPath("$", hasSize(2)));
    }

    // ---------- 회원 탈퇴 ----------

    @Test
    void 탈퇴하면_내_데이터는_지우고_반영된_제보는_이름_없이_남긴다() throws Exception {
        String user = login("user-token");
        String admin = login("admin-token");
        mvc.perform(auth(put("/api/me/condition"), user).contentType(MediaType.APPLICATION_JSON)
                .content("{\"maxSlopeLevel\":2,\"avoidStairs\":true,\"avoidCurb\":true,\"preferElevator\":true}"));
        mvc.perform(auth(post("/api/me/places"), user).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"alias\":\"집\",\"name\":\"안양시청\",\"roadAddress\":\"경기 안양시 동안구 시민대로 235\",\"lat\":37.3943,\"lng\":126.9568}"))
                .andExpect(status().isCreated());
        mvc.perform(auth(post("/api/me/routes"), user).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"origin\":{\"name\":\"출발\",\"lat\":37.39,\"lng\":126.95},\"destination\":{\"name\":\"도착\",\"lat\":37.391,\"lng\":126.95}}"))
                .andExpect(status().isCreated());
        addRecent(user, "출발", 37.39);

        // 제보 2건: 하나는 반영(이동장벽의 근거), 하나는 아직 접수 상태. 둘 다 사진 포함
        long applied = reportWithPhoto(user, "CURB", "보도 턱이 높아요");
        long pending = reportWithPhoto(user, "ETC", "보도블록이 깨졌어요");
        mvc.perform(auth(patch("/api/admin/reports/" + applied), admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPLIED\"}"))
                .andExpect(jsonPath("$.reporterName").value("사용자"))
                .andExpect(jsonPath("$.handlerName").value("관리자"));
        // 관리자 목록에 제보자 이름·이메일이 보인다
        mvc.perform(auth(get("/api/admin/reports"), admin))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].reporterName").value("사용자"))
                .andExpect(jsonPath("$[0].reporterEmail").value("user@test.com"));

        List<String> photos = jdbc.queryForList("select \"photo_path\" from \"report\"", String.class);
        assertEqualsText("2", String.valueOf(photos.stream().filter(p -> Files.exists(Path.of("build/test-uploads", p))).count()));

        Long userId = jdbc.queryForObject("select \"member_id\" from \"member\" where \"email\" = 'user@test.com'", Long.class);
        mvc.perform(auth(delete("/api/me"), user)).andExpect(status().isNoContent());

        // 같은 토큰으로는 더 못 쓴다 (새로 저장도 안 된다)
        mvc.perform(auth(get("/api/me"), user)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_REQUIRED"));
        mvc.perform(auth(post("/api/me/recent-routes"), user).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"origin\":{\"name\":\"a\",\"lat\":37.39,\"lng\":126.95},\"destination\":{\"name\":\"b\",\"lat\":37.391,\"lng\":126.95}}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(auth(post("/api/routes"), user).contentType(MediaType.APPLICATION_JSON).content(routeRequest(null)))
                .andExpect(status().isUnauthorized());

        for (String table : List.of("move_condition", "saved_place", "saved_route", "recent_route")) {
            assertEqualsText(table + "=0", table + "=" + jdbc.queryForObject(
                    "select count(*) from \"" + table + "\" where \"member_id\" = ?", Integer.class, userId));
        }
        assertEqualsText("0", String.valueOf(jdbc.queryForObject(
                "select count(*) from \"member\" where \"email\" = 'user@test.com'", Integer.class)));
        // 반영된 제보만 남고, 누가 보냈는지와 사진은 지워진다. 이동장벽은 그대로
        assertEqualsText("[" + applied + "]", String.valueOf(jdbc.queryForList("select \"report_id\" from \"report\"", Long.class)));
        assertEqualsText("null/null", jdbc.queryForObject(
                "select concat(coalesce(cast(\"member_id\" as varchar), 'null'), '/', coalesce(\"photo_path\", 'null')) from \"report\"", String.class));
        mvc.perform(get("/api/barriers").param("type", "CURB")).andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(auth(get("/api/admin/reports"), admin))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].memberId").doesNotExist())
                .andExpect(jsonPath("$[0].reporterName").doesNotExist());
        assertEqualsText("0", String.valueOf(photos.stream().filter(p -> Files.exists(Path.of("build/test-uploads", p))).count()));
        mvc.perform(auth(get("/api/reports/" + pending + "/photo"), admin)).andExpect(status().isNotFound());

        // 같은 구글 계정으로 다시 오면 처음 온 사람처럼 약관부터
        mvc.perform(post("/api/auth/google").contentType(MediaType.APPLICATION_JSON).content("{\"idToken\":\"user-token\"}"))
                .andExpect(jsonPath("$.signupRequired").value(true));
    }

    @Test
    void 처리한_관리자가_탈퇴하면_처리자_칸만_비운다() throws Exception {
        String user = login("user-token");
        String admin = login("admin-token");
        long id = reportWithPhoto(user, "CURB", "턱");
        mvc.perform(auth(patch("/api/admin/reports/" + id), admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"REJECTED\",\"memo\":\"이미 고쳐졌어요\"}")).andExpect(status().isOk());

        mvc.perform(auth(delete("/api/me"), admin)).andExpect(status().isNoContent());

        mvc.perform(auth(get("/api/me/reports"), user))
                .andExpect(jsonPath("$[0].status").value("REJECTED"))
                .andExpect(jsonPath("$[0].adminMemo").value("이미 고쳐졌어요"));
        assertEqualsText("0", String.valueOf(jdbc.queryForObject(
                "select count(*) from \"report\" where \"handler_id\" is not null", Integer.class)));
    }

    // ---------- 도우미 ----------

    private long reportWithPhoto(String token, String type, String content) throws Exception {
        MockMultipartFile report = new MockMultipartFile("report", "", MediaType.APPLICATION_JSON_VALUE,
                ("{\"type\":\"" + type + "\",\"lat\":" + (START.lat() + 200 * M) + ",\"lng\":126.95,\"content\":\""
                        + content + "\"}").getBytes(StandardCharsets.UTF_8));
        MockMultipartFile photo = new MockMultipartFile("photo", "a.png", "image/png", png());
        return body(mvc.perform(auth(multipart("/api/reports").file(report).file(photo), token))
                .andExpect(status().isCreated())).get("id").asLong();
    }

    private String login(String idToken) throws Exception {
        JsonNode res = body(mvc.perform(post("/api/auth/google").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"" + idToken + "\",\"agreeTerms\":true}"))
                .andExpect(status().isOk()));
        return res.get("accessToken").asText();
    }

    private void addRecent(String token, String originName, double lat) throws Exception {
        mvc.perform(auth(post("/api/me/recent-routes"), token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"origin\":{\"name\":\"" + originName + "\",\"lat\":" + lat + ",\"lng\":126.95},"
                                + "\"destination\":{\"name\":\"도착\",\"roadAddress\":\"경기 안양시 동안구 시민대로 235\",\"lat\":37.3895,\"lng\":126.9622}}"))
                .andExpect(status().isOk());
    }

    private String routeRequest(String condition) {
        return "{\"origin\":{\"name\":\"출발\",\"lat\":" + START.lat() + ",\"lng\":" + START.lng() + "},"
                + "\"destination\":{\"name\":\"도착\",\"lat\":" + END.lat() + ",\"lng\":" + END.lng() + "}"
                + (condition == null ? "" : ",\"condition\":" + condition) + "}";
    }

    private String routeRequestTo(double destinationLat) {
        return "{\"origin\":{\"name\":\"출발\",\"lat\":" + START.lat() + ",\"lng\":" + START.lng() + "},"
                + "\"destination\":{\"name\":\"도착\",\"lat\":" + destinationLat + ",\"lng\":" + START.lng() + "}}";
    }

    private static MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder builder, String token) {
        return builder.header("Authorization", "Bearer " + token);
    }

    private JsonNode body(org.springframework.test.web.servlet.ResultActions actions) throws Exception {
        return json.readTree(actions.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private static void assertEqualsText(String expected, String actual) {
        org.junit.jupiter.api.Assertions.assertEquals(expected, actual);
    }

    /** 1x1 PNG */
    private static byte[] png() {
        return java.util.Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==");
    }
}
