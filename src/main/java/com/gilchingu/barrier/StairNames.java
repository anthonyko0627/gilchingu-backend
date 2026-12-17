package com.gilchingu.barrier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

import com.fasterxml.jackson.databind.JsonNode;
import com.gilchingu.route.GeoUtils;
import com.gilchingu.route.LatLng;

/**
 * OSM 계단에는 이름이 거의 없어서(123곳 중 110곳) 주변 시설로 어디쯤인지 알 수 있는 이름을 붙인다.
 * 계단은 공원·강변·산길에도 많아 엘리베이터({@link ElevatorNames})보다 여러 시설을 본다.
 * 앞에서부터 먼저 맞는 것:
 * 1) 육교 → "진흥 육교 근처 계단"
 * 2) 학교·병원·공원·아파트 단지 안이면 "자유공원 계단". 대학 안이면 "대림대학교 홍지관 근처 계단"
 * 3) 바로 옆 시설·건물·단지·다리 → "임곡교 근처 계단"
 * 4) 정류장 → "농수산물시장 정류장 근처 계단", 5) 길 → "명학로 근처 계단", 6) 산 → "관악산 산길 계단"
 * 시설은 가운데 점이 아니라 실제 모양까지의 거리로 고른다 (큰 공원·단지는 가운데가 멀다).
 */
final class StairNames {

    static final String UNNAMED = "이름 없는 계단";

    /** 육교 좌표가 한쪽 끝일 때가 있지만, 계단은 육교와 상관없는 것도 많아 승강기(70m)보다 좁게 본다 */
    private static final double FOOTBRIDGE_M = 40;
    private static final double PLACE_M = 30;
    private static final double STOP_M = 60;
    private static final double ROAD_M = 60;
    private static final double PEAK_M = 1500;

    private StairNames() {
    }

    private enum Kind { CAMPUS, AREA, BUILDING, BRIDGE, STOP, ROAD, PEAK }

    /** lines: 점이면 점 하나짜리 선 하나, 관계(relation)면 테두리 조각 여러 개 */
    private record Landmark(String name, Kind kind, List<List<LatLng>> lines) {

        double distanceM(LatLng p) {
            if ((kind == Kind.CAMPUS || kind == Kind.AREA || kind == Kind.BUILDING) && contains(p)) {
                return 0;
            }
            return lines.stream().mapToDouble(l -> GeoUtils.distanceToPathM(p, l)).min().orElse(Double.MAX_VALUE);
        }

        /** 점에서 오른쪽으로 그은 선이 테두리와 만나는 횟수가 홀수면 안. 조각 순서와 상관없이 셀 수 있다 */
        boolean contains(LatLng p) {
            boolean inside = false;
            for (List<LatLng> line : lines) {
                for (int i = 1; i < line.size(); i++) {
                    LatLng a = line.get(i - 1);
                    LatLng b = line.get(i);
                    if ((a.lat() > p.lat()) != (b.lat() > p.lat())
                            && p.lng() < (b.lng() - a.lng()) * (p.lat() - a.lat()) / (b.lat() - a.lat()) + a.lng()) {
                        inside = !inside;
                    }
                }
            }
            return inside;
        }
    }

    /** "한남정맥" 같은 산줄기 이름은 수십 km 라 어디인지 알 수 없어서, 이름이 없는 것으로 본다 */
    static String nameOrUnnamed(String osmName) {
        return osmName == null || osmName.endsWith("정맥") ? UNNAMED : osmName;
    }

    static boolean unnamed(OsmBarriers.Item i) {
        return i.type() == BarrierType.STAIRS && UNNAMED.equals(i.placeName());
    }

    /** 이 계단들 주변에서 이름으로 쓸 시설을 찾는 Overpass 질의 */
    static String query(List<OsmBarriers.Item> stairs) {
        String ids = stairs.stream().map(s -> s.osmId().split("/")[1]).collect(Collectors.joining(","));
        return "[out:json][timeout:60];way(id:" + ids + ")->.e;("
                + "nwr[\"amenity\"~\"^(" + CAMPUS + "|" + FACILITY + ")$\"][\"name\"](around.e:30);"
                + "nwr[\"leisure\"~\"^(park|garden|nature_reserve)$\"][\"name\"](around.e:30);"
                + "nwr[\"landuse\"=\"residential\"][\"name\"](around.e:30);"
                + "nwr[\"building\"][\"name\"](around.e:30);"
                + "way[\"bridge\"][\"name\"](around.e:30);"
                + "node[\"highway\"=\"bus_stop\"][\"name\"](around.e:60);"
                + "way[\"highway\"][\"name\"](around.e:60);"
                + "node[\"natural\"=\"peak\"][\"name\"](around.e:1500);"
                + ");out tags geom;";
    }

    private static final String CAMPUS = "university|college";
    private static final String FACILITY = "school|kindergarten|hospital|townhall|library|community_centre|place_of_worship";

    /** @param json {@link #query} 의 응답. 못 받았으면 빈 값 (육교 이름만 붙는다) */
    static List<OsmBarriers.Item> fill(List<OsmBarriers.Item> items, JsonNode json, List<Footbridge> footbridges) {
        List<Landmark> landmarks = landmarks(json);
        return items.stream().map(i -> {
            if (!unnamed(i)) {
                return i;
            }
            String name = nameFor(new LatLng(i.lat(), i.lng()), landmarks, footbridges);
            return name == null || name.length() > 100 ? i : new OsmBarriers.Item(i.osmId(), i.type(), name, i.lat(),
                    i.lng(), i.detail(), i.available(), i.line());
        }).toList();
    }

    private static String nameFor(LatLng p, List<Landmark> landmarks, List<Footbridge> footbridges) {
        Footbridge footbridge = Footbridges.at(footbridges, p);
        if (footbridge != null && GeoUtils.distanceM(footbridge.point(), p) <= FOOTBRIDGE_M) {
            return footbridge.name() + " 근처 계단";
        }
        Landmark campus = nearest(p, landmarks, 0, Kind.CAMPUS);
        if (campus != null) {
            Landmark building = nearest(p, landmarks, PLACE_M, Kind.BUILDING);
            return campus.name() + (building == null ? " 계단" : " " + building.name() + " 근처 계단");
        }
        Landmark area = nearest(p, landmarks, 0, Kind.AREA);
        if (area != null) {
            return area.name() + " 계단";
        }
        Landmark place = nearest(p, landmarks, PLACE_M, Kind.CAMPUS, Kind.AREA, Kind.BUILDING, Kind.BRIDGE);
        if (place != null) {
            return place.name() + " 근처 계단";
        }
        Landmark stop = nearest(p, landmarks, STOP_M, Kind.STOP);
        if (stop != null) {
            return stop.name() + " 정류장 근처 계단";
        }
        Landmark road = nearest(p, landmarks, ROAD_M, Kind.ROAD);
        if (road != null) {
            return road.name() + " 근처 계단";
        }
        Landmark peak = nearest(p, landmarks, PEAK_M, Kind.PEAK);
        return peak == null ? null : peak.name() + " 산길 계단";
    }

    private static Landmark nearest(LatLng p, List<Landmark> landmarks, double maxM, Kind... kinds) {
        List<Kind> wanted = List.of(kinds);
        return landmarks.stream()
                .filter(l -> wanted.contains(l.kind()) && l.distanceM(p) <= maxM)
                .min(Comparator.comparingDouble(l -> l.distanceM(p)))
                .orElse(null);
    }

    private static List<Landmark> landmarks(JsonNode json) {
        List<Landmark> result = new ArrayList<>();
        for (JsonNode e : json.path("elements")) {
            JsonNode tags = e.path("tags");
            String name = tags.path("name").asText("").trim();
            // "105", "906동", "A동", "수위실", "쉼터" 와 산 전체인 "수리산도립공원" 은 이름만 봐서는 어디인지 모른다
            if (name.isEmpty() || name.matches("\\d+동?|.동|수위실|경비실|강당|본관|별관|쉼터|.+[국도]립공원")) {
                continue;
            }
            Kind kind = kind(tags, name);
            List<List<LatLng>> lines = lines(e);
            if (kind != null && !lines.isEmpty()) {
                result.add(new Landmark(name, kind, lines));
            }
        }
        return result;
    }

    private static Kind kind(JsonNode tags, String name) {
        String amenity = tags.path("amenity").asText("");
        String highway = tags.path("highway").asText("");
        if (amenity.matches(CAMPUS)) {
            return Kind.CAMPUS;
        }
        if (amenity.matches(FACILITY) || tags.has("leisure") || "residential".equals(tags.path("landuse").asText(""))) {
            return Kind.AREA;
        }
        if (tags.has("building")) {
            return Kind.BUILDING;
        }
        if ("bus_stop".equals(highway)) {
            return Kind.STOP;
        }
        if ("peak".equals(tags.path("natural").asText(""))) {
            return Kind.PEAK;
        }
        if (tags.has("bridge") && name.endsWith("교")) {
            return Kind.BRIDGE;
        }
        // 자동차 전용 도로는 걸어서 갈 수 없고, 둘레길·자전거길 이름은 길어서 어디쯤인지 모른다
        boolean road = !highway.isEmpty() && !highway.startsWith("motorway") && !"steps".equals(highway)
                && !name.matches(".*(자전거|둘레길|정맥).*");
        return road ? Kind.ROAD : null;
    }

    private static List<List<LatLng>> lines(JsonNode e) {
        if (e.has("lat")) {
            return List.of(List.of(new LatLng(e.path("lat").asDouble(), e.path("lon").asDouble())));
        }
        List<List<LatLng>> lines = new ArrayList<>();
        addLine(lines, e.path("geometry"));
        for (JsonNode member : e.path("members")) {
            addLine(lines, member.path("geometry"));
        }
        return lines;
    }

    private static void addLine(List<List<LatLng>> lines, JsonNode geometry) {
        List<LatLng> line = OsmBarriers.geometry(geometry);
        if (line.size() >= 2) {
            lines.add(line);
        }
    }
}
