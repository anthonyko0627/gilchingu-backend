package com.gilchingu.route;

import java.util.ArrayList;
import java.util.List;

import com.gilchingu.route.RouteSearchResponse.Section;
import com.gilchingu.slope.SlopeClassifier.Classifier;

/**
 * 일정 간격으로 잰 고도로 구간별 경사를 계산하고, 같은 단계끼리 묶는다.
 * 경사도(%) = 높이 차이 ÷ 걸은 거리 × 100
 *
 * 고도 자료가 90m 격자라, 25m 씩 끊어 재면 옆 언덕 높이가 섞인 평지가 급경사로 나온다.
 * 그래서 단계는 구간 앞뒤 windowM 의 평균 경사로 정한다. 그 사이의 짧은 급경사는 묻힐 수 있으므로,
 * 짧게 쟀을 때만 조건을 넘는 구간은 caution=true 로 알린다.
 * 확인된 경사(실측·제보) 지점이 구간 가까이 있으면 그 값을 쓰고 estimated=false 로 표시한다.
 */
public final class SlopeAnalyzer {

    private SlopeAnalyzer() {
    }

    public record Result(List<Section> sections, int maxLevel) {
    }

    /** 확인된 경사 한 지점 */
    public record VerifiedPoint(LatLng point, double percent) {
    }

    /**
     * @param along       samples 마다 출발지에서 걸어온 거리(m). 모퉁이를 가로지른 직선거리로 나누면 경사가 부풀려진다
     * @param windowM     경사를 평균 내는 길이(m)
     * @param maxSlopeLevel 이동 조건의 최대 경사 단계 (caution 판단용)
     * @param verified    확인된 경사 지점
     * @param nearM       구간에서 이 거리 안의 확인된 지점을 그 구간의 값으로 쓴다
     */
    public static Result analyze(List<LatLng> samples, double[] along, List<Double> elevations, double windowM,
                                 Classifier classifier, int maxSlopeLevel, List<VerifiedPoint> verified,
                                 double nearM) {
        if (samples.size() != elevations.size() || samples.size() != along.length) {
            throw new IllegalArgumentException("좌표 수와 고도 수가 달라요.");
        }
        List<Section> sections = new ArrayList<>();
        int maxLevel = 1;
        int currentLevel = -1;
        boolean currentEstimated = true;
        boolean currentCaution = false;
        double currentDistance = 0;

        for (int i = 1; i < samples.size(); i++) {
            LatLng a = samples.get(i - 1);
            LatLng b = samples.get(i);
            double distance = along[i] - along[i - 1];
            if (distance < 0.5) {
                continue;
            }
            double percent = windowPercent(along, elevations, (along[i - 1] + along[i]) / 2, windowM);
            double localPercent = (elevations.get(i) - elevations.get(i - 1)) / distance * 100;
            boolean estimated = true;
            VerifiedPoint v = nearest(verified, a, b, nearM);
            if (v != null) {
                percent = v.percent();
                estimated = false;
            }
            int level = classifier.classify(percent);
            maxLevel = Math.max(maxLevel, level);
            boolean caution = estimated && level <= maxSlopeLevel
                    && classifier.classify(localPercent) > maxSlopeLevel;

            if (level == currentLevel && estimated == currentEstimated && caution == currentCaution) {
                currentDistance += distance;
            } else {
                if (currentLevel != -1) {
                    sections.add(new Section(currentLevel, (int) Math.round(currentDistance), currentEstimated,
                            currentCaution));
                }
                currentLevel = level;
                currentEstimated = estimated;
                currentCaution = caution;
                currentDistance = distance;
            }
        }
        if (currentLevel != -1) {
            sections.add(new Section(currentLevel, (int) Math.round(currentDistance), currentEstimated,
                    currentCaution));
        }
        return new Result(sections, maxLevel);
    }

    /** 가운데가 centerM 인 windowM 길이의 평균 경사(%). 경로 처음·끝에서는 안쪽으로 밀어서 길이를 지킨다 */
    private static double windowPercent(double[] along, List<Double> elevations, double centerM, double windowM) {
        double total = along[along.length - 1];
        double to = Math.min(total, Math.max(0, centerM - windowM / 2) + windowM);
        double from = Math.max(0, to - windowM);
        return (elevationAt(along, elevations, to) - elevationAt(along, elevations, from)) / (to - from) * 100;
    }

    private static double elevationAt(double[] along, List<Double> elevations, double m) {
        int i = 1;
        while (i < along.length - 1 && along[i] < m) {
            i++;
        }
        double span = along[i] - along[i - 1];
        double t = span == 0 ? 1 : Math.min(1, (m - along[i - 1]) / span);
        return elevations.get(i - 1) + (elevations.get(i) - elevations.get(i - 1)) * t;
    }

    private static VerifiedPoint nearest(List<VerifiedPoint> verified, LatLng a, LatLng b, double nearM) {
        VerifiedPoint best = null;
        double bestDistance = nearM;
        for (VerifiedPoint v : verified) {
            double d = GeoUtils.distanceToSegmentM(v.point(), a, b);
            if (d <= bestDistance) {
                best = v;
                bestDistance = d;
            }
        }
        return best;
    }
}
