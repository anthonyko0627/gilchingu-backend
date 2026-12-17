package com.gilchingu.barrier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.gilchingu.route.GeoUtils;
import com.gilchingu.route.LatLng;

/**
 * OSM 엘리베이터에는 이름이 거의 없어서 주변 시설로 이름을 붙인다.
 * 1) 안양시 육교에 붙은 것 → "진흥 육교 엘리베이터"
 * 2) 가까운 역 → "석수역 근처 엘리베이터"
 * 3) 가까운 정류장·건물·다리 → "봉성빌딩 근처 엘리베이터"
 * 어디에 딸린 엘리베이터인지 확실하지 않은 2·3 은 "근처"라고 쓴다.
 */
final class ElevatorNames {

    static final double STATION_M = 150;
    static final double LANDMARK_M = 100;

    private ElevatorNames() {
    }

    private record Landmark(String name, LatLng point, boolean station) {
    }

    /** 이 엘리베이터들 주변에서 이름으로 쓸 시설을 찾는 Overpass 질의 */
    static String query(List<OsmBarriers.Item> elevators) {
        StringBuilder q = new StringBuilder("[out:json][timeout:60];(");
        for (OsmBarriers.Item e : elevators) {
            String[] id = e.osmId().split("/"); // node/123
            q.append(id[0]).append('(').append(id[1]).append(");");
        }
        return q.append(")->.e;(")
                .append("node[\"railway\"=\"station\"][\"name\"](around.e:150);")
                .append("node[\"highway\"=\"bus_stop\"][\"name\"](around.e:100);")
                .append("nwr[\"building\"][\"name\"](around.e:100);")
                .append("nwr[\"amenity\"=\"townhall\"][\"name\"](around.e:100);")
                .append("way[\"bridge\"][\"name\"](around.e:100);")
                .append(");out tags center;").toString();
    }

    static boolean unnamed(OsmBarriers.Item i) {
        return i.type() == BarrierType.ELEVATOR && OsmBarriers.UNNAMED_ELEVATOR.equals(i.placeName());
    }

    /** @param json {@link #query} 의 응답 */
    static List<OsmBarriers.Item> fill(List<OsmBarriers.Item> items, JsonNode json, List<Footbridge> footbridges) {
        List<Landmark> landmarks = landmarks(json);
        return items.stream().map(i -> {
            if (!unnamed(i)) {
                return i;
            }
            String name = nameFor(new LatLng(i.lat(), i.lng()), landmarks, footbridges);
            return name == null ? i : new OsmBarriers.Item(i.osmId(), i.type(), name, i.lat(), i.lng(), i.detail(),
                    i.available(), i.line());
        }).toList();
    }

    private static String nameFor(LatLng p, List<Landmark> landmarks, List<Footbridge> footbridges) {
        Footbridge footbridge = Footbridges.at(footbridges, p);
        if (footbridge != null) {
            return footbridge.name() + " 엘리베이터";
        }
        Landmark near = nearest(p, landmarks.stream().filter(Landmark::station).toList(), STATION_M);
        if (near == null) {
            near = nearest(p, landmarks.stream().filter(l -> !l.station()).toList(), LANDMARK_M);
        }
        return near == null ? null : near.name() + " 근처 엘리베이터";
    }

    private static Landmark nearest(LatLng p, List<Landmark> landmarks, double maxM) {
        return landmarks.stream()
                .filter(l -> GeoUtils.distanceM(l.point(), p) <= maxM)
                .min(Comparator.comparingDouble(l -> GeoUtils.distanceM(l.point(), p)))
                .orElse(null);
    }

    private static List<Landmark> landmarks(JsonNode json) {
        List<Landmark> result = new ArrayList<>();
        for (JsonNode e : json.path("elements")) {
            JsonNode tags = e.path("tags");
            String name = tags.path("name").asText("").trim();
            // "105", "906동" 같은 아파트 동 번호는 이름만 봐서는 어디인지 모른다
            if (name.isEmpty() || name.length() > 60 || name.matches("\\d+동?")) {
                continue;
            }
            boolean station = "station".equals(tags.path("railway").asText(""));
            boolean place = "bus_stop".equals(tags.path("highway").asText("")) || tags.has("building")
                    || "townhall".equals(tags.path("amenity").asText(""))
                    || (tags.has("bridge") && name.endsWith("교"));
            JsonNode at = e.has("lat") ? e : e.path("center");
            if ((!station && !place) || !at.has("lat")) {
                continue;
            }
            result.add(new Landmark(station && !name.endsWith("역") ? name + "역" : name,
                    new LatLng(at.path("lat").asDouble(), at.path("lon").asDouble()), station));
        }
        return result;
    }
}
