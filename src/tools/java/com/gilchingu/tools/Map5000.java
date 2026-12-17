package com.gilchingu.tools;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;

import com.fasterxml.jackson.databind.*;
import com.gilchingu.address.UtmK;
import com.gilchingu.route.*;
import com.gilchingu.route.elevation.DemGrid;
import com.gilchingu.route.tmap.TmapRoute.Structure;
import com.gilchingu.slope.SlopeClassifier.Classifier;
import com.gilchingu.slope.SlopeRange;

/**
 * 1:5,000 연속수치지형도(SHP)의 등고선·표고점으로 10m 고도 격자를 만든다. 서버에는 들어가지 않는 도구다.
 *
 *   compare <지도 폴더> <공개DEM.img> <길 JSON 폴더>   지금 쓰는 90m 자료와 비교해서 결과.txt 를 쓴다 (오차 통계와 경사 단계만)
 *   grid    <지도 폴더> <공개DEM.img> <저장할.asc>      격자를 저장한다
 *
 * PC 안에서만 돌고 인터넷에 접속하지 않는다.
 * 지도 원본과 만든 격자는 국외 반출 허가 대상일 수 있다. 국토지리정보원에 확인하기 전에는 git·서버에 올리지 않는다.
 */
public final class Map5000 {

    static final double CELL = 10;
    /** 높이 자료에서 이보다 먼 칸은 값을 만들지 않는다 */
    static final double MAX_GAP = 300;
    /** 자료 끝에서 이 거리에 걸쳐 공개DEM 높이로 서서히 바꾼다. 갑자기 바뀌면 그 자리가 급경사로 나온다 */
    static final double BLEND = 300;
    static final int[] STRUCTURES = {1, 2, 3, 14};
    static final Classifier LEVELS = new Classifier(List.of(new SlopeRange(1, 0, 2.0), new SlopeRange(2, 2, 5.0),
            new SlopeRange(3, 5, 8.33), new SlopeRange(4, 8.33, 12.0), new SlopeRange(5, 12, null)));

    public record Spot(double x, double y, double z) { }
    public record Contour(double[] xy, int[] parts, double z) { }
    interface Surface { Double at(double x, double y); }

    static final StringBuilder out = new StringBuilder();
    static void say(String f, Object... a) { String s = String.format(f, a); System.out.println(s); out.append(s).append("\r\n"); }

    public static void main(String[] args) throws Exception {
        if (args.length != 4 || !List.of("compare", "grid").contains(args[0])) {
            throw new IllegalArgumentException("compare|grid <지도 폴더> <공개DEM.img> <길 JSON 폴더|저장할.asc>");
        }
        Path root = Path.of(args[1]);
        Path dem = Path.of(args[2]);
        List<Spot> spots = new ArrayList<>();
        List<Contour> contours = new ArrayList<>();
        try (Stream<Path> w = Files.walk(root)) {
            for (Path p : w.filter(p -> p.toString().toLowerCase().endsWith(".shp")).sorted().toList()) {
                if (p.getFileName().toString().contains("F0010000")) contours.addAll(readContours(p));
                else if (p.getFileName().toString().contains("F0020000")) spots.addAll(readSpots(p));
            }
        }
        int rawSpots = spots.size(), rawContours = contours.size();
        // 두 구의 파일에 겹쳐 들어 있는 점·선은 한 번만 쓴다
        spots = new ArrayList<>(new LinkedHashSet<>(spots));
        Map<String, Contour> unique = new LinkedHashMap<>();
        for (Contour c : contours) unique.putIfAbsent(c.z + ":" + Arrays.hashCode(c.xy), c);
        contours = new ArrayList<>(unique.values());
        if (spots.isEmpty() || contours.isEmpty()) throw new IOException("표고점이나 등고선이 없어요. 폴더를 확인해 주세요.");
        say("== 자료");
        say("표고점 %d개, 등고선 %d개 (겹치거나 뺀 것: 표고점 %d, 등고선 %d)", spots.size(), contours.size(),
                rawSpots - spots.size() + skippedSpots, rawContours - contours.size() + skippedContours);

        DemGrid old = DemGrid.read(dem);
        if (args[0].equals("grid")) {
            Path file = Path.of(args[3]);
            Grid g = Grid.build(spots, contours);
            g.blendEdge(old);
            g.write(file);
            say("10m 격자 %dx%d 칸을 저장했어요: %s", g.w, g.h, file.toAbsolutePath().normalize());
            return;
        }
        say("");
        say("== 높이 오차 (격자를 만들 때 빼 둔 표고점 20%%로 확인)");
        List<Spot> train = new ArrayList<>(), test = new ArrayList<>();
        for (int i = 0; i < spots.size(); i++) (i % 5 == 0 ? test : train).add(spots.get(i));
        Grid check = Grid.build(train, contours);
        error("지금 90m", old::elevation, test);
        error("새 10m", check::at, test);

        Grid grid = Grid.build(spots, contours);
        grid.blendEdge(old);
        say("");
        say("== 길별 경사 (내 조건 3단계, 숫자는 그 단계의 거리 m)");
        ObjectMapper json = new ObjectMapper();
        try (Stream<Path> files = Files.list(Path.of(args[3]))) {
            for (Path f : files.filter(p -> p.toString().endsWith(".json")).sorted().toList()) {
                say("");
                say("[%s]", f.getFileName().toString().replace(".json", ""));
                int n = 0;
                for (JsonNode r : json.readTree(f.toFile()).path("routes")) route(++n, r, old, grid);
            }
        }
        Path result = root.resolve("결과.txt");
        Files.writeString(result, "\uFEFF" + out, StandardCharsets.UTF_8);
        System.out.println("\n끝났어요. 같은 내용을 " + result.toAbsolutePath().normalize() + " 에 적어 뒀어요.");
    }

    static void error(String name, Surface s, List<Spot> test) {
        double[] e = test.stream().map(t -> { Double v = s.at(t.x, t.y); return v == null ? null : Math.abs(v - t.z); })
                .filter(Objects::nonNull).mapToDouble(d -> d).sorted().toArray();
        if (e.length == 0) { say("%s: 비교할 점이 없어요", name); return; }
        say("%-7s 절반은 %.1fm 안, 90%%는 %.1fm 안 (평균제곱근 %.1fm, %d곳)", name, e[e.length / 2],
                e[(int) (e.length * .9)], Math.sqrt(Arrays.stream(e).map(d -> d * d).average().orElse(0)), e.length);
    }

    static void route(int no, JsonNode r, DemGrid old, Grid grid) {
        List<LatLng> path = new ArrayList<>();
        r.path("path").forEach(p -> path.add(new LatLng(p.get(0).asDouble(), p.get(1).asDouble())));
        double total = GeoUtils.length(path);
        List<LatLng> samples = GeoUtils.resample(path, 25);
        double[] along = GeoUtils.resampledDistances(samples.size(), 25, total);
        double steps = 0;
        for (JsonNode s : r.path("steps")) steps += s.path("distanceM").asDouble();
        List<Structure> structures = new ArrayList<>();
        double at = 0;
        for (JsonNode s : r.path("steps")) {
            double d = s.path("distanceM").asDouble() * total / steps;
            String code = s.path("facility").asText("");
            if (Arrays.stream(STRUCTURES).anyMatch(c -> code.equals("" + c)) && d > 0) structures.add(new Structure(code, at, at + d));
            at += d;
        }
        say(" 길 %d (%.0fm)", no, total);
        List<double[]> xy = UtmK.fromWgs84(samples);
        line("지금 90m 자료, 90m 평균", old::elevation, xy, samples, along, structures, 90);
        line("새 10m 자료, 90m 평균", grid::at, xy, samples, along, structures, 90);
        line("새 10m 자료, 50m 평균", grid::at, xy, samples, along, structures, 50);
        line("새 10m 자료, 25m 그대로", grid::at, xy, samples, along, structures, 25);
    }

    static void line(String name, Surface s, List<double[]> xy, List<LatLng> samples, double[] along, List<Structure> structures, double window) {
        List<Double> z = new ArrayList<>();
        int missing = 0;
        for (double[] p : xy) { Double v = s.at(p[0], p[1]); if (v == null) missing++; z.add(v); }
        if (missing > 0) { say("  %s: 안양시 밖이라 자료 없음 (%d/%d 지점)", name, missing, z.size()); return; }
        SlopeAnalyzer.Result a = SlopeAnalyzer.analyze(samples, along, StructureLeveler.level(z, along, structures), window, LEVELS, 3, List.of(), 0);
        int[] m = new int[6];
        int caution = 0;
        boolean was = false;
        for (var x : a.sections()) { m[x.level()] += x.distanceM(); if (x.caution() && !was) caution++; was = x.caution(); }
        say("  %s: 최대 %d단계 | 1:%d 2:%d 3:%d 4:%d 5:%d | 주의 %d곳", name, a.maxLevel(), m[1], m[2], m[3], m[4], m[5], caution);
    }

    // ---------- 격자 만들기 ----------

    /** 높이를 아는 칸은 그대로 두고, 나머지는 둘레 칸의 평균이 되도록 부드럽게 채운다 */
    public static final class Grid {
        int w, h;
        double x0, y0; // 왼쪽 위 칸 중심
        double[] v;
        boolean[] near;

        public static Grid build(List<Spot> spots, List<Contour> contours) {
            double minX = 1e18, minY = 1e18, maxX = -1e18, maxY = -1e18;
            for (Spot s : spots) { minX = Math.min(minX, s.x); maxX = Math.max(maxX, s.x); minY = Math.min(minY, s.y); maxY = Math.max(maxY, s.y); }
            for (Contour c : contours) for (int i = 0; i < c.xy.length; i += 2) {
                minX = Math.min(minX, c.xy[i]); maxX = Math.max(maxX, c.xy[i]); minY = Math.min(minY, c.xy[i + 1]); maxY = Math.max(maxY, c.xy[i + 1]);
            }
            Grid g = new Grid();
            double pad = MAX_GAP + 2 * CELL;
            g.x0 = Math.floor((minX - pad) / CELL) * CELL;
            g.y0 = Math.ceil((maxY + pad) / CELL) * CELL;
            long w = (long) ((maxX + pad - g.x0) / CELL) + 1, h = (long) ((g.y0 - minY + pad) / CELL) + 1;
            if (w * h > 60_000_000L) throw new IllegalStateException("지도 범위가 너무 넓어요. 시군구 영역으로 받은 파일인지 확인해 주세요.");
            g.w = (int) w; g.h = (int) h;
            double[] sum = new double[g.w * g.h];
            int[] cnt = new int[sum.length];
            for (Contour c : contours) for (int p = 0; p < c.parts.length; p++) {
                int end = p + 1 < c.parts.length ? c.parts[p + 1] : c.xy.length / 2;
                for (int i = c.parts[p] + 1; i < end; i++) {
                    double ax = c.xy[2 * i - 2], ay = c.xy[2 * i - 1], bx = c.xy[2 * i], by = c.xy[2 * i + 1];
                    int n = Math.max(1, (int) Math.ceil(Math.hypot(bx - ax, by - ay) / 2));
                    for (int k = 0; k <= n; k++) { int j = g.cell(ax + (bx - ax) * k / n, ay + (by - ay) * k / n); sum[j] += c.z; cnt[j]++; }
                }
            }
            // 표고점이 있는 칸은 표고점을 쓴다 (도로 위에서 직접 잰 높이)
            Map<Integer, double[]> point = new HashMap<>();
            for (Spot s : spots) { double[] a = point.computeIfAbsent(g.cell(s.x, s.y), k -> new double[2]); a[0] += s.z; a[1]++; }
            point.forEach((j, a) -> { sum[j] = a[0]; cnt[j] = (int) a[1]; });
            boolean[] fixed = new boolean[sum.length];
            for (int i = 0; i < sum.length; i++) if (cnt[i] > 0) { fixed[i] = true; sum[i] /= cnt[i]; }
            g.v = fill(sum, fixed, g.w, g.h);
            g.near = within(fixed, g.w, g.h, MAX_GAP);
            return g;
        }

        int cell(double x, double y) { return (int) Math.round((y0 - y) / CELL) * w + (int) Math.round((x - x0) / CELL); }

        public Double at(double x, double y) {
            double fc = (x - x0) / CELL, fr = (y0 - y) / CELL;
            int c = (int) Math.floor(fc), r = (int) Math.floor(fr);
            if (c < 0 || r < 0 || c + 1 >= w || r + 1 >= h) return null;
            int i = r * w + c;
            if (!near[i] || !near[i + 1] || !near[i + w] || !near[i + w + 1]) return null;
            double dx = fc - c, dy = fr - r;
            return v[i] * (1 - dx) * (1 - dy) + v[i + 1] * dx * (1 - dy) + v[i + w] * (1 - dx) * dy + v[i + w + 1] * dx * dy;
        }

        static double[] fill(double[] known, boolean[] fixed, int w, int h) {
            double[] v = known.clone();
            if (w > 8 && h > 8) { // 성긴 격자에서 먼저 풀어 첫 값으로 쓴다
                int cw = (w + 1) / 2, ch = (h + 1) / 2;
                double[] s = new double[cw * ch];
                int[] n = new int[s.length];
                for (int r = 0; r < h; r++) for (int c = 0; c < w; c++) if (fixed[r * w + c]) { int j = r / 2 * cw + c / 2; s[j] += known[r * w + c]; n[j]++; }
                boolean[] f = new boolean[s.length];
                for (int j = 0; j < s.length; j++) if (n[j] > 0) { f[j] = true; s[j] /= n[j]; }
                double[] coarse = fill(s, f, cw, ch);
                for (int r = 0; r < h; r++) for (int c = 0; c < w; c++) if (!fixed[r * w + c]) v[r * w + c] = coarse[r / 2 * cw + c / 2];
            } else {
                double m = 0; int n = 0;
                for (int i = 0; i < v.length; i++) if (fixed[i]) { m += v[i]; n++; }
                for (int i = 0; i < v.length; i++) if (!fixed[i]) v[i] = n == 0 ? 0 : m / n;
            }
            for (int it = 0; it < 400; it++) {
                double change = 0;
                for (int color = 0; color < 2; color++) for (int r = 0; r < h; r++) for (int c = (r + color) & 1; c < w; c += 2) {
                    int i = r * w + c;
                    if (fixed[i]) continue;
                    double s = 0; int n = 0;
                    if (c > 0) { s += v[i - 1]; n++; }
                    if (c < w - 1) { s += v[i + 1]; n++; }
                    if (r > 0) { s += v[i - w]; n++; }
                    if (r < h - 1) { s += v[i + w]; n++; }
                    double d = 1.7 * (s / n - v[i]);
                    v[i] += d;
                    change = Math.max(change, Math.abs(d));
                }
                if (change < 0.0005) break;
            }
            return v;
        }

        /** 값이 있는 범위의 바깥 테두리를 공개DEM 과 이어지게 한다. 안쪽은 바꾸지 않는다 */
        public void blendEdge(DemGrid outer) {
            boolean[] empty = new boolean[near.length];
            for (int i = 0; i < near.length; i++) empty[i] = !near[i];
            int[] toEdge = distances(empty, w, h, (int) (BLEND / CELL));
            for (int i = 0; i < near.length; i++) {
                if (!near[i] || toEdge[i] == Integer.MAX_VALUE) continue;
                Double o = outer.elevation(x0 + i % w * CELL, y0 - i / w * CELL);
                if (o == null) continue;
                double k = (toEdge[i] - 1) * CELL / BLEND;
                v[i] = k * v[i] + (1 - k) * o;
            }
        }

        /** ESRI ASCII 격자로 저장 (DemGrid 가 읽는 모양) */
        public void write(Path file) throws IOException {
            try (BufferedWriter o = Files.newBufferedWriter(file, StandardCharsets.ISO_8859_1)) {
                o.write("ncols " + w + "\nnrows " + h + "\nxllcenter " + x0 + "\nyllcenter " + (y0 - (h - 1) * CELL)
                        + "\ncellsize " + CELL + "\nNODATA_value -9999\n");
                for (int r = 0; r < h; r++) {
                    StringBuilder line = new StringBuilder();
                    for (int c = 0; c < w; c++) line.append(near[r * w + c] ? String.format(Locale.ROOT, "%.2f ", v[r * w + c]) : "-9999 ");
                    o.write(line.append('\n').toString());
                }
            }
        }

        static boolean[] within(boolean[] from, int w, int h, double meters) {
            int[] dist = distances(from, w, h, (int) (meters / CELL));
            boolean[] in = new boolean[from.length];
            for (int i = 0; i < in.length; i++) in[i] = dist[i] != Integer.MAX_VALUE;
            return in;
        }

        /** from 칸에서 몇 칸 떨어졌는지. max 보다 멀면 MAX_VALUE */
        static int[] distances(boolean[] from, int w, int h, int max) {
            int[] dist = new int[from.length];
            Arrays.fill(dist, Integer.MAX_VALUE);
            ArrayDeque<Integer> q = new ArrayDeque<>();
            for (int i = 0; i < from.length; i++) if (from[i]) { dist[i] = 0; q.add(i); }
            while (!q.isEmpty()) {
                int i = q.poll(), c = i % w, r = i / w;
                if (dist[i] == max) continue;
                for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    int nc = c + d[0], nr = r + d[1], j = nr * w + nc;
                    if (nc >= 0 && nr >= 0 && nc < w && nr < h && dist[j] == Integer.MAX_VALUE) { dist[j] = dist[i] + 1; q.add(j); }
                }
            }
            return dist;
        }
    }

    // ---------- SHP·DBF 읽기 ----------

    static int skippedSpots, skippedContours;

    static List<Spot> readSpots(Path shp) throws IOException {
        Double[] z = heights(shp, "NUME");
        List<Spot> list = new ArrayList<>();
        records(shp, (i, b, type) -> {
            if (z[i] == null || type == 0) { skippedSpots++; return; }
            if (type % 10 == 1) list.add(new Spot(b.getDouble(4), b.getDouble(12), z[i]));
            else if (type % 10 == 8) for (int k = 0; k < b.getInt(36); k++) list.add(new Spot(b.getDouble(40 + 16 * k), b.getDouble(48 + 16 * k), z[i]));
            else throw new IllegalStateException("표고점이 점이 아니에요 (종류 " + type + ")");
        });
        return list;
    }

    static List<Contour> readContours(Path shp) throws IOException {
        Double[] z = heights(shp, "CONT");
        List<Contour> list = new ArrayList<>();
        records(shp, (i, b, type) -> {
            if (z[i] == null || type == 0) { skippedContours++; return; }
            if (type % 10 != 3) throw new IllegalStateException("등고선이 선이 아니에요 (종류 " + type + ")");
            int[] parts = new int[b.getInt(36)];
            double[] xy = new double[b.getInt(40) * 2];
            for (int k = 0; k < parts.length; k++) parts[k] = b.getInt(44 + 4 * k);
            for (int k = 0; k < xy.length; k++) xy[k] = b.getDouble(44 + 4 * parts.length + 8 * k);
            list.add(new Contour(xy, parts, z[i]));
        });
        return list;
    }

    interface Rec { void read(int index, ByteBuffer content, int type); }

    static void records(Path shp, Rec rec) throws IOException {
        Path prj = sibling(shp, ".prj");
        String p = Files.exists(prj) ? Files.readString(prj, StandardCharsets.ISO_8859_1).replace(" ", "") : "";
        if (!p.contains("127.5") || !p.contains("1000000") || !p.contains("2000000"))
            throw new IOException(shp.getFileName() + ": 좌표계가 UTM-K(EPSG:5179)가 아니에요. 이 문장을 그대로 알려주세요.");
        ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(shp));
        for (int o = 100, i = 0; o + 8 <= b.limit(); i++) {
            int len = b.order(ByteOrder.BIG_ENDIAN).getInt(o + 4) * 2;
            ByteBuffer c = b.slice(o + 8, len).order(ByteOrder.LITTLE_ENDIAN);
            rec.read(i, c, c.getInt(0));
            o += 8 + len;
        }
    }

    /** DBF 에서 높이 칸만 읽는다. 비었거나 숫자가 아니거나 0 이하면 null */
    static Double[] heights(Path shp, String field) throws IOException {
        ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(sibling(shp, ".dbf"))).order(ByteOrder.LITTLE_ENDIAN);
        int n = b.getInt(4), head = Short.toUnsignedInt(b.getShort(8)), size = Short.toUnsignedInt(b.getShort(10));
        int at = 1, width = 0;
        List<String> names = new ArrayList<>();
        for (int o = 32; o + 32 <= head && b.get(o) != 0x0D; o += 32) {
            byte[] raw = new byte[11];
            b.get(o, raw);
            String name = new String(raw, StandardCharsets.ISO_8859_1).split("\0", 2)[0].trim();
            names.add(name);
            int len = Byte.toUnsignedInt(b.get(o + 16));
            if (name.equalsIgnoreCase(field)) { width = len; break; }
            at += len;
        }
        if (width == 0) throw new IOException(shp.getFileName() + ": 높이 칸 " + field + " 이 없어요. 있는 칸 이름: " + names);
        Double[] z = new Double[n];
        for (int i = 0; i < n; i++) {
            byte[] raw = new byte[width];
            b.get(head + i * size + at, raw);
            try {
                double d = Double.parseDouble(new String(raw, StandardCharsets.ISO_8859_1).replace("\0", "").trim());
                if (d > 0 && d < 2000) z[i] = d;
            } catch (NumberFormatException e) { /* 값 없음 */ }
        }
        return z;
    }

    static Path sibling(Path shp, String ext) {
        String n = shp.getFileName().toString();
        return shp.resolveSibling(n.substring(0, n.length() - 4) + ext);
    }
}
