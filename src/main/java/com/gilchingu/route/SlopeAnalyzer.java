package com.gilchingu.route;

import java.util.ArrayList;
import java.util.List;

import com.gilchingu.route.RouteSearchResponse.Section;
import com.gilchingu.slope.SlopeClassifier.Classifier;

/**
 * 일정 간격으로 잰 고도로 구간별 경사를 계산하고, 같은 단계끼리 묶는다.
 * 경사도(%) = 높이 차이 ÷ 수평 거리 × 100
 */
public final class SlopeAnalyzer {

    private SlopeAnalyzer() {
    }

    public record Result(List<Section> sections, int maxLevel) {
    }

    public static Result analyze(List<LatLng> samples, List<Double> elevations, Classifier classifier) {
        if (samples.size() != elevations.size()) {
            throw new IllegalArgumentException("좌표 수와 고도 수가 달라요.");
        }
        List<Section> sections = new ArrayList<>();
        int maxLevel = 1;
        int currentLevel = -1;
        double currentDistance = 0;

        for (int i = 1; i < samples.size(); i++) {
            double distance = GeoUtils.distanceM(samples.get(i - 1), samples.get(i));
            if (distance < 0.5) {
                continue;
            }
            double percent = (elevations.get(i) - elevations.get(i - 1)) / distance * 100;
            int level = classifier.classify(percent);
            maxLevel = Math.max(maxLevel, level);

            if (level == currentLevel) {
                currentDistance += distance;
            } else {
                if (currentLevel != -1) {
                    sections.add(new Section(currentLevel, (int) Math.round(currentDistance), true));
                }
                currentLevel = level;
                currentDistance = distance;
            }
        }
        if (currentLevel != -1) {
            sections.add(new Section(currentLevel, (int) Math.round(currentDistance), true));
        }
        return new Result(sections, maxLevel);
    }
}
