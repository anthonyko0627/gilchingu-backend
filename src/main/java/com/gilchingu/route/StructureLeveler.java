package com.gilchingu.route;

import java.util.ArrayList;
import java.util.List;

import com.gilchingu.route.tmap.TmapRoute.Structure;

/**
 * 교량·터널·고가·육교·지하보도 구간의 고도를 고친다.
 *
 * 고도 데이터(DEM)는 그 자리의 "땅" 높이라서 다리 위를 걸어도 강바닥 높이가 나온다.
 * 그래서 이 구간은 고도 데이터를 쓰지 않고, 구간 앞뒤 땅 높이를 곧게 잇는다.
 * 교량·고가는 90m 격자가 접속부까지 흐리게 만들므로 앞뒤로 {@link #SPAN_MARGIN_M} 만큼 넓혀서 잇는다.
 * (육교·지하보도의 오르내림은 계단·엘리베이터로 따로 판단한다)
 */
public final class StructureLeveler {

    /** 교량·고가 양 끝에서 더 넓혀 잇는 거리(m). 공개DEM 한 칸(90m)의 절반 */
    public static final double SPAN_MARGIN_M = 45;

    private StructureLeveler() {
    }

    /**
     * @param intervalM samples 를 만든 간격 ({@link GeoUtils#resample})
     * @param totalM    경로 전체 길이(path 를 따라 잰 거리)
     */
    public static List<Double> level(List<Double> elevations, double intervalM, double totalM,
                                     List<Structure> structures) {
        if (structures == null || structures.isEmpty() || elevations.size() < 2) {
            return elevations;
        }
        int n = elevations.size();
        double[] along = new double[n];
        for (int i = 0; i < n; i++) {
            along[i] = Math.min(i * intervalM, totalM);
        }
        List<Double> result = new ArrayList<>(elevations);
        for (Structure s : structures) {
            double margin = s.spansOver() ? SPAN_MARGIN_M : 0;
            double from = s.startM() - margin;
            double to = s.endM() + margin;
            boolean startsInside = from <= 0;   // 경로 처음이 구간 안
            boolean endsInside = to >= totalM;  // 경로 끝이 구간 안
            int before = -1; // 구간 앞 마지막 점
            int after = -1;  // 구간 뒤 첫 점
            for (int i = 0; i < n; i++) {
                if (!startsInside && along[i] <= from) {
                    before = i;
                }
                if (!endsInside && along[i] >= to && after < 0) {
                    after = i;
                }
            }
            if (before < 0 && after < 0) {
                continue;
            }
            // 경로 처음이나 끝이 구간 안이면 반대쪽 높이로 평평하게
            double h0 = result.get(before >= 0 ? before : after);
            double h1 = result.get(after >= 0 ? after : before);
            double d0 = before >= 0 ? along[before] : from;
            double d1 = after >= 0 ? along[after] : to;
            for (int i = Math.max(before + 1, 0); i < (after >= 0 ? after : n); i++) {
                double t = d1 > d0 ? (along[i] - d0) / (d1 - d0) : 0;
                result.set(i, h0 + (h1 - h0) * Math.max(0, Math.min(1, t)));
            }
        }
        return result;
    }
}
