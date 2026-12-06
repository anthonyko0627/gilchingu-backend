package com.gilchingu.barrier;

import java.util.ArrayList;
import java.util.List;

/**
 * 공공데이터를 정리한 CSV 를 읽는다.
 * 첫 줄(머리글): type,place_name,latitude,longitude,detail,available
 * - type: STAIRS / CURB / ELEVATOR / CONSTRUCTION / ETC
 * - available: true/false (비우면 true)
 * 값에 쉼표가 있으면 큰따옴표로 감싼다. 큰따옴표 자체는 "" 로 쓴다.
 */
public final class BarrierCsv {

    public static final List<String> HEADER = List.of("type", "place_name", "latitude", "longitude", "detail", "available");

    private BarrierCsv() {
    }

    public record Row(int line, BarrierType type, String placeName, double lat, double lng, String detail,
                      boolean available) {
    }

    public record LineError(int line, String message) {
    }

    public record Parsed(List<Row> rows, List<LineError> errors) {
    }

    public static Parsed parse(String text) {
        List<Row> rows = new ArrayList<>();
        List<LineError> errors = new ArrayList<>();
        if (text.startsWith("﻿")) {
            text = text.substring(1); // 엑셀이 붙이는 BOM
        }
        String[] lines = text.split("\\r?\\n");
        if (lines.length == 0 || lines[0].isBlank()) {
            errors.add(new LineError(1, "빈 파일이에요."));
            return new Parsed(rows, errors);
        }
        List<String> header = split(lines[0]).stream().map(s -> s.trim().toLowerCase()).toList();
        if (!header.equals(HEADER)) {
            errors.add(new LineError(1, "첫 줄은 " + String.join(",", HEADER) + " 이어야 해요."));
            return new Parsed(rows, errors);
        }
        for (int i = 1; i < lines.length; i++) {
            int lineNo = i + 1;
            if (lines[i].isBlank()) {
                continue;
            }
            List<String> cols = split(lines[i]);
            if (cols.size() != HEADER.size()) {
                errors.add(new LineError(lineNo, "칸 수가 " + HEADER.size() + "개가 아니에요."));
                continue;
            }
            try {
                BarrierType type = BarrierType.valueOf(cols.get(0).trim().toUpperCase());
                double lat = Double.parseDouble(cols.get(2).trim());
                double lng = Double.parseDouble(cols.get(3).trim());
                String availableText = cols.get(5).trim().toLowerCase();
                boolean available = availableText.isEmpty() || availableText.equals("true") || availableText.equals("y")
                        || availableText.equals("1");
                rows.add(new Row(lineNo, type, blankToNull(cols.get(1), 100), lat, lng, blankToNull(cols.get(4), 500),
                        available));
            } catch (IllegalArgumentException e) {
                errors.add(new LineError(lineNo, "종류(type)나 좌표 값이 잘못됐어요."));
            }
        }
        return new Parsed(rows, errors);
    }

    /** 큰따옴표를 지원하는 한 줄 나누기 */
    static List<String> split(String line) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quoted) {
                if (c == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    cur.append('"');
                    i++;
                } else if (c == '"') {
                    quoted = false;
                } else {
                    cur.append(c);
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == ',') {
                out.add(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(c);
            }
        }
        out.add(cur.toString());
        return out;
    }

    private static String blankToNull(String value, int max) {
        String v = value.trim();
        if (v.isEmpty()) {
            return null;
        }
        return v.length() > max ? v.substring(0, max) : v;
    }
}
