package com.gilchingu.barrier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import com.gilchingu.common.ApiException;
import com.sun.net.httpserver.HttpServer;

/** 붐비거나 자료가 오래된 Overpass 서버를 건너뛰는 규칙 (가짜 서버를 띄워서 확인) */
class OverpassClientTest {

    private HttpServer server;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private String serve(String path, String body) {
        server.createContext(path, ex -> {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            ex.getRequestBody().readAllBytes();
            ex.getResponseHeaders().set("Content-Type", "application/json");
            ex.sendResponseHeaders(200, bytes.length);
            ex.getResponseBody().write(bytes);
            ex.close();
        });
        return "http://" + server.getAddress().getHostString() + ":" + server.getAddress().getPort() + path;
    }

    private static String data(int id, Duration age, String extra) {
        return "{\"osm3s\":{\"timestamp_osm_base\":\"" + Instant.now().minus(age) + "\"}" + extra
                + ",\"elements\":[{\"id\":" + id + "}]}";
    }

    private static int idFrom(String urls) {
        return new OverpassClient(RestClient.builder(), urls, 7).query("q").path("elements").get(0).path("id").asInt();
    }

    @Test
    void 자료가_오래된_서버는_건너뛴다() {
        String stale = serve("/stale", data(1, Duration.ofDays(100), ""));
        String fresh = serve("/fresh", data(2, Duration.ofHours(1), ""));
        assertEquals(2, idFrom(stale + "," + fresh));
    }

    @Test
    void 시간_초과로_일부만_온_응답은_쓰지_않는다() {
        String partial = serve("/partial", data(1, Duration.ZERO,
                ",\"remark\":\"runtime error: Query timed out in \\\"query\\\" at line 1 after 61 seconds.\""));
        String fresh = serve("/fresh", data(2, Duration.ZERO, ""));
        assertEquals(2, idFrom(partial + "," + fresh));
    }

    @Test
    void 자료_시점을_모르거나_모두_오래됐으면_실패로_알린다() {
        String unknown = serve("/unknown", "{\"elements\":[]}");
        String stale = serve("/stale", data(1, Duration.ofDays(8), ""));
        ApiException e = assertThrows(ApiException.class, () -> idFrom(unknown + "," + stale));
        assertEquals("OSM_FETCH_FAILED", e.getCode());
    }
}
