package com.gilchingu.route;

import java.util.ArrayList;
import java.util.List;

import com.gilchingu.route.RouteSearchResponse.Section;
import com.gilchingu.slope.SlopeClassifier.Classifier;

/**
 * 일정 간격으로 잰 고도로 구간별 경사를 계산하고, 같은 단계끼리 묶는다.
 * 경사도(%) = 높이 차이 ÷ 수평 거리 × 100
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

    public static Result analyze(List<LatLng> samples, List<Double> elevations, Classifier classifier) {
        return analyze(samples, elevations, classifier, List.of(), 0);
    }

    /**
     * @param verified 확인된 경사 지점
     * @param nearM    구간에서 이 거리 안의 확인된 지점을 그 구간의 값으로 쓴다
     */
    public static Result analyze(List<LatLng> samples, List<Double> elevations, Classifier classifier,
                                 List<VerifiedPoint> verified, double nearM) {
        if (samples.size() != elevations.size()) {
            throw new IllegalArgumentException("좌표 수와 고도 수가 달라요.");
        }
        List<Section> sections = new ArrayList<>();
        int maxLevel = 1;
        int currentLevel = -1;
        boolean currentEstimated = true;
        double currentDistance = 0;

        for (int i = 1; i < samples.size(); i++) {
            LatLng a = samples.get(i - 1);
            LatLng b = samples.get(i);
            double distance = GeoUtils.distanceM(a, b);
            if (distance < 0.5) {
                continue;
            }
            double percent = (elevations.get(i) - elevations.get(i - 1)) / distance * 100;
            boolean estimated = true;
            VerifiedPoint v = nearest(verified, a, b, nearM);
            if (v != null) {
                percent = v.percent();
                estimated = false;
            }
            int level = classifier.classify(percent);
            maxLevel = Math.max(maxLevel, level);

            if (level == currentLevel && estimated == currentEstimated) {
                currentDistance += distance;
            } else {
                if (currentLevel != -1) {
                    sections.add(new Section(currentLevel, (int) Math.round(currentDistance), currentEstimated));
                }
                currentLevel = level;
                currentEstimated = estimated;
                currentDistance = distance;
            }
        }
        if (currentLevel != -1) {
            sections.add(new Section(currentLevel, (int) Math.round(currentDistance), currentEstimated));
        }
        return new Result(sections, maxLevel);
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
