package com.gilchingu.barrier;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.gilchingu.route.GeoUtils;
import com.gilchingu.route.LatLng;

/**
 * OpenStreetMap(Overpass API) 응답 → 이동장벽.
 *
 * 가져오는 것
 * - 계단: highway=steps (선) → 가운데 점
 * - 엘리베이터: highway=elevator (점 또는 선·면의 가운데)
 * - 턱: kerb=raised/yes/rolled 또는 barrier=kerb (낮춘 턱 lowered·flush 는 장벽이 아니므로 뺀다)
 *
 * 데이터 © OpenStreetMap 기여자 (ODbL). 화면에 출처를 표시해야 한다.
 */
public final class OsmBarriers {

    static final String UNNAMED_ELEVATOR = "이름 없는 엘리베이터";

    private OsmBarriers() {
    }

    /** 안양 사각형 범위의 Overpass 질의. 뒤쪽은 엘리베이터 이름을 붙일 주변 시설 ({@link ElevatorNames}) */
    public static String query(double minLat, double minLng, double maxLat, double maxLng) {
        String box = String.format(Locale.ROOT, "(%.5f,%.5f,%.5f,%.5f)", minLat, minLng, maxLat, maxLng);
        return "[out:json][timeout:60];("
                + "way[\"highway\"=\"steps\"]" + box + ";"
                + "node[\"highway\"=\"elevator\"]" + box + ";"
                + "way[\"highway\"=\"elevator\"]" + box + ";"
                + "node[\"kerb\"]" + box + ";"
                + "node[\"barrier\"=\"kerb\"]" + box + ";"
                + ");out tags geom;"
                + "(node[\"highway\"=\"elevator\"]" + box + ";way[\"highway\"=\"elevator\"]" + box + ";)->.e;("
                + "node[\"railway\"=\"station\"][\"name\"](around.e:150);"
                + "node[\"highway\"=\"bus_stop\"][\"name\"](around.e:100);"
                + "nwr[\"building\"][\"name\"](around.e:100);"
                + "nwr[\"amenity\"=\"townhall\"][\"name\"](around.e:100);"
                + "way[\"bridge\"][\"name\"](around.e:100);"
                + ");out tags center;";
    }

    /** line: 선이면 {시작 위도, 시작 경도, 끝 위도, 끝 경도}, 점이면 null */
    public record Item(String osmId, BarrierType type, String placeName, double lat, double lng, String detail,
                       boolean available, double[] line) {
        public Item(String osmId, BarrierType type, String placeName, double lat, double lng, String detail,
                    boolean available) {
            this(osmId, type, placeName, lat, lng, detail, available, null);
        }
    }

    public static List<Item> parse(JsonNode json) {
        List<Item> items = new ArrayList<>();
        Set<String> seen = new HashSet<>(); // 주변 시설로 한 번 더 나온 것은 건너뛴다
        for (JsonNode e : json.path("elements")) {
            JsonNode tags = e.path("tags");
            double lat;
            double lng;
            double[] line = null;
            List<LatLng> geometry = geometry(e.path("geometry"));
            if (e.has("lat")) {
                lat = e.path("lat").asDouble();
                lng = e.path("lon").asDouble();
            } else if (geometry.size() >= 2) {
                LatLng mid = GeoUtils.pointAlong(geometry, GeoUtils.length(geometry) / 2);
                lat = mid.lat();
                lng = mid.lng();
                LatLng first = geometry.get(0);
                LatLng last = geometry.get(geometry.size() - 1);
                line = new double[] {first.lat(), first.lng(), last.lat(), last.lng()};
            } else if (e.has("center")) {
                lat = e.path("center").path("lat").asDouble();
                lng = e.path("center").path("lon").asDouble();
            } else {
                continue;
            }
            String osmId = e.path("type").asText() + "/" + e.path("id").asText();
            if (!seen.add(osmId)) {
                continue;
            }
            String highway = tags.path("highway").asText("");
            // OSM 에는 이름 없는 계단·엘리베이터가 많다 → 화면에 "null" 이 나오지 않게 기본 이름을 붙인다
            String name = blankToNull(tags.path("name").asText(""));

            if ("steps".equals(highway)) {
                items.add(new Item(osmId, BarrierType.STAIRS, name == null ? "이름 없는 계단" : name, lat, lng, stairsDetail(tags, osmId), true, line));
            } else if ("elevator".equals(highway)) {
                items.add(new Item(osmId, BarrierType.ELEVATOR, elevatorName(name, tags), lat, lng, elevatorDetail(tags, osmId),
                        elevatorAvailable(tags)));
            } else if (isRaisedKerb(tags)) {
                items.add(new Item(osmId, BarrierType.CURB, name == null ? "이름 없는 턱" : name, lat, lng,
                        cut("턱 높이: " + tags.path("kerb").asText("있음") + height(tags) + " · OSM " + osmId), true));
            }
        }
        return items;
    }

    private static String elevatorName(String name, JsonNode tags) {
        if (name != null) {
            return name;
        }
        String operator = blankToNull(tags.path("operator").asText(""));
        return operator == null ? UNNAMED_ELEVATOR : blankToNull(operator + " 엘리베이터");
    }

    private static List<LatLng> geometry(JsonNode nodes) {
        List<LatLng> points = new ArrayList<>();
        for (JsonNode n : nodes) {
            if (n.has("lat") && n.has("lon")) {
                points.add(new LatLng(n.path("lat").asDouble(), n.path("lon").asDouble()));
            }
        }
        return points;
    }

    private static boolean isRaisedKerb(JsonNode tags) {
        String kerb = tags.path("kerb").asText("");
        if ("lowered".equals(kerb) || "flush".equals(kerb) || "no".equals(kerb)) {
            return false;
        }
        return "raised".equals(kerb) || "yes".equals(kerb) || "rolled".equals(kerb)
                || "kerb".equals(tags.path("barrier").asText(""));
    }

    private static String stairsDetail(JsonNode tags, String osmId) {
        List<String> parts = new ArrayList<>();
        String steps = tags.path("step_count").asText("");
        if (!steps.isEmpty()) {
            parts.add(steps + "칸");
        }
        if (yes(tags, "ramp:wheelchair")) {
            parts.add("휠체어 경사로 있음");
        } else if (yes(tags, "ramp")) {
            parts.add("경사로 있음");
        }
        if (yes(tags, "ramp:stroller")) {
            parts.add("유모차 경사로 있음");
        }
        if (yes(tags, "handrail") || yes(tags, "handrail:left") || yes(tags, "handrail:right")) {
            parts.add("손잡이 있음");
        }
        String conveying = tags.path("conveying").asText("");
        if (!conveying.isEmpty() && !"no".equals(conveying)) {
            parts.add("에스컬레이터");
        }
        parts.add("OSM " + osmId);
        return cut(String.join(" · ", parts));
    }

    private static String elevatorDetail(JsonNode tags, String osmId) {
        List<String> parts = new ArrayList<>();
        String level = tags.path("level").asText("");
        if (!level.isEmpty()) {
            parts.add("층: " + level);
        }
        if (yes(tags, "wheelchair")) {
            parts.add("휠체어 이용 가능");
        }
        String hours = tags.path("opening_hours").asText("");
        if (!hours.isEmpty()) {
            parts.add("운영: " + hours);
        }
        parts.add("OSM " + osmId);
        return cut(String.join(" · ", parts));
    }

    /** 휠체어 불가·폐쇄로 표시된 엘리베이터는 "이용할 수 없음" */
    private static boolean elevatorAvailable(JsonNode tags) {
        return !"no".equals(tags.path("wheelchair").asText(""))
                && !"no".equals(tags.path("access").asText(""))
                && !tags.has("disused:highway")
                && !"out_of_order".equals(tags.path("operational_status").asText(""));
    }

    private static String height(JsonNode tags) {
        String h = tags.path("kerb:height").asText("");
        return h.isEmpty() ? "" : " (" + h + ")";
    }

    private static boolean yes(JsonNode tags, String key) {
        return "yes".equals(tags.path(key).asText(""));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : (s.length() > 100 ? s.substring(0, 100) : s);
    }

    private static String cut(String s) {
        return s.length() > 500 ? s.substring(0, 500) : s;
    }
}
