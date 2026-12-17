package com.gilchingu.route.elevation;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.StringTokenizer;

/**
 * 국토지리정보원 공개DEM 한 장(격자 고도). 좌표는 UTM-K(EPSG:5179) 미터.
 * 격자 사이의 고도는 둘레 4칸으로 쌍선형 보간한다.
 *
 * 두 가지 파일을 읽는다.
 * - ERDAS Imagine(.img, HFA): 공개DEM 이 쓰는 모양만 (밴드 1개, 32비트 실수, 압축 없음)
 * - ESRI ASCII 격자(.asc): 1:5,000 지도로 직접 만든 격자 (src/tools 의 Map5000)
 */
public final class DemGrid {

    /** 이 값보다 낮으면 값이 없는 칸(바다·범위 밖)으로 본다 */
    private static final float NO_DATA_BELOW = -1000f;

    private final String name;
    private final int width;
    private final int height;
    /** 왼쪽 위 칸 "중심"의 좌표 */
    private final double originX;
    private final double originY;
    private final double cellSize;
    /** 행 우선(위 → 아래) */
    private final float[] values;

    DemGrid(String name, int width, int height, double originX, double originY, double cellSize, float[] values) {
        if (values.length != width * height) {
            throw new IllegalArgumentException("격자 크기와 값 수가 달라요.");
        }
        this.name = name;
        this.width = width;
        this.height = height;
        this.originX = originX;
        this.originY = originY;
        this.cellSize = cellSize;
        this.values = values;
    }

    public String name() {
        return name;
    }

    public double cellSize() {
        return cellSize;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    /** UTM-K 좌표의 고도(m). 격자 밖이거나 값이 없는 칸이 섞이면 null */
    public Double elevation(double x, double y) {
        double fc = (x - originX) / cellSize;
        double fr = (originY - y) / cellSize;
        int c = (int) Math.floor(fc);
        int r = (int) Math.floor(fr);
        if (c < 0 || r < 0 || c + 1 >= width || r + 1 >= height) {
            return null;
        }
        float v00 = values[r * width + c];
        float v10 = values[r * width + c + 1];
        float v01 = values[(r + 1) * width + c];
        float v11 = values[(r + 1) * width + c + 1];
        if (noData(v00) || noData(v10) || noData(v01) || noData(v11)) {
            return null;
        }
        double dx = fc - c;
        double dy = fr - r;
        return v00 * (1 - dx) * (1 - dy) + v10 * dx * (1 - dy) + v01 * (1 - dx) * dy + v11 * dx * dy;
    }

    private static boolean noData(float v) {
        return Float.isNaN(v) || v < NO_DATA_BELOW;
    }

    // ---------- 파일 읽기 ----------

    public static DemGrid read(Path file) throws IOException {
        return file.getFileName().toString().toLowerCase().endsWith(".asc") ? readAsc(file) : readImg(file);
    }

    private static DemGrid readImg(Path file) throws IOException {
        ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(file)).order(ByteOrder.LITTLE_ENDIAN);
        if (!"EHFA_HEADER_TAG".equals(cstr(b, 0, 16))) {
            throw new IOException(file + ": ERDAS Imagine(.img) 파일이 아니에요.");
        }
        int root = b.getInt(b.getInt(16) + 8);
        int layer = find(b, root, "Eimg_Layer");
        int mapInfo = find(b, root, "Eprj_MapInfo");
        int dms = find(b, root, "Edms_State");
        if (layer < 0 || mapInfo < 0 || dms < 0) {
            throw new IOException(file + ": 고도 격자 정보를 찾지 못했어요.");
        }

        int width = b.getInt(layer);
        int height = b.getInt(layer + 4);
        int pixelType = Short.toUnsignedInt(b.getShort(layer + 10));
        int blockWidth = b.getInt(layer + 12);
        int blockHeight = b.getInt(layer + 16);
        if (pixelType != 9) { // 9 = f32
            throw new IOException(file + ": 32비트 실수 고도만 읽을 수 있어요. (pixelType " + pixelType + ")");
        }

        // Eprj_MapInfo: proName(문자열), upperLeftCenter, lowerRightCenter, pixelSize, units
        int o = mapInfo;
        int nameLength = b.getInt(o);
        o += 8;
        String projection = cstr(b, o, nameLength);
        o += nameLength;
        double originX = b.getDouble(o + 8);
        double originY = b.getDouble(o + 16);
        o += 24 * 2; // upperLeftCenter, lowerRightCenter
        double cellX = b.getDouble(o + 8);
        double cellY = b.getDouble(o + 16);
        if (!projection.contains("Unified") && !projection.contains("UTM-K") && !projection.contains("5179")) {
            throw new IOException(file + ": UTM-K 좌표계가 아니에요. (" + projection + ")");
        }
        if (Math.abs(cellX - cellY) > 1e-6) {
            throw new IOException(file + ": 가로·세로 칸 크기가 다른 격자는 읽지 않아요.");
        }

        // Edms_State: numvirtualblocks, numobjectsperblock, nextobjectnum, compressionType, blockinfo[]
        int blockCount = b.getInt(dms + 14);
        int blocksPerRow = (width + blockWidth - 1) / blockWidth;
        int blockRows = (height + blockHeight - 1) / blockHeight;
        if (blockCount != blocksPerRow * blockRows) {
            throw new IOException(file + ": 블록 수가 맞지 않아요.");
        }
        float[] values = new float[width * height];
        for (int bi = 0; bi < blockCount; bi++) {
            int info = dms + 22 + bi * 14;
            int offset = b.getInt(info + 2);
            int compression = Short.toUnsignedInt(b.getShort(info + 12));
            if (compression != 0) {
                throw new IOException(file + ": 압축된 블록은 읽지 않아요.");
            }
            int bc = bi % blocksPerRow;
            int br = bi / blocksPerRow;
            for (int r = 0; r < blockHeight; r++) {
                int row = br * blockHeight + r;
                if (row >= height) {
                    break;
                }
                for (int c = 0; c < blockWidth; c++) {
                    int col = bc * blockWidth + c;
                    if (col >= width) {
                        break;
                    }
                    values[row * width + col] = b.getFloat(offset + (r * blockWidth + c) * 4);
                }
            }
        }
        return new DemGrid(file.getFileName().toString(), width, height, originX, originY, cellX, values);
    }

    /** 머리글(ncols, nrows, xllcenter, yllcenter, cellsize, nodata_value) 뒤에 위 → 아래 순서로 값이 온다 */
    private static DemGrid readAsc(Path file) throws IOException {
        try (BufferedReader in = Files.newBufferedReader(file, StandardCharsets.ISO_8859_1)) {
            Map<String, Double> head = new HashMap<>();
            for (String key : List.of("ncols", "nrows", "xllcenter", "yllcenter", "cellsize", "nodata_value")) {
                String[] kv = String.valueOf(in.readLine()).trim().split("\\s+");
                if (kv.length != 2 || !kv[0].equalsIgnoreCase(key)) {
                    throw new IOException(file + ": 머리글에 " + key + " 가 있어야 해요.");
                }
                head.put(key, Double.parseDouble(kv[1]));
            }
            int width = head.get("ncols").intValue();
            int height = head.get("nrows").intValue();
            double noData = head.get("nodata_value");
            float[] values = new float[Math.multiplyExact(width, height)];
            for (int r = 0; r < height; r++) {
                StringTokenizer row = new StringTokenizer(String.valueOf(in.readLine()));
                if (row.countTokens() != width) {
                    throw new IOException(file + ": " + (r + 1) + "번째 줄의 칸 수가 맞지 않아요.");
                }
                for (int c = 0; c < width; c++) {
                    double v = Double.parseDouble(row.nextToken());
                    values[r * width + c] = v == noData ? Float.NaN : (float) v;
                }
            }
            double cell = head.get("cellsize");
            return new DemGrid(file.getFileName().toString(), width, height, head.get("xllcenter"),
                    head.get("yllcenter") + (height - 1) * cell, cell, values);
        } catch (NumberFormatException e) {
            throw new IOException(file + ": 숫자가 아닌 값이 있어요.", e);
        }
    }

    /** 노드 트리에서 type 이 같은 첫 노드의 데이터 위치. 없으면 -1 */
    private static int find(ByteBuffer b, int node, String type) {
        while (node != 0) {
            if (type.equals(cstr(b, node + 88, 32))) {
                return b.getInt(node + 16);
            }
            int child = b.getInt(node + 12);
            if (child != 0) {
                int found = find(b, child, type);
                if (found >= 0) {
                    return found;
                }
            }
            node = b.getInt(node);
        }
        return -1;
    }

    private static String cstr(ByteBuffer b, int offset, int max) {
        int end = offset;
        while (end < offset + max && end < b.limit() && b.get(end) != 0) {
            end++;
        }
        byte[] bytes = new byte[end - offset];
        b.get(offset, bytes);
        return new String(bytes, StandardCharsets.ISO_8859_1);
    }
}
