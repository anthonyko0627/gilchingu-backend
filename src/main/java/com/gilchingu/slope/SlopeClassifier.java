package com.gilchingu.slope;

import java.util.List;

import org.springframework.stereotype.Component;

/**
 * 경사도(%)를 경사 단계(1~5)로 바꾼다. 기준은 slope_level 테이블 값을 따른다.
 */
@Component
public class SlopeClassifier {

    private final SlopeLevelRepository repository;

    public SlopeClassifier(SlopeLevelRepository repository) {
        this.repository = repository;
    }

    public Classifier load() {
        return new Classifier(repository.findAllByOrderByLevelAsc().stream().map(SlopeRange::from).toList());
    }

    /** 한 번 불러온 기준표로 여러 구간을 분류할 때 쓴다. */
    public static class Classifier {
        private final List<SlopeRange> ranges;

        public Classifier(List<SlopeRange> ranges) {
            this.ranges = ranges;
        }

        public int classify(double percent) {
            double p = Math.abs(percent);
            for (SlopeRange range : ranges) {
                if (range.includes(p)) {
                    return range.level();
                }
            }
            return ranges.isEmpty() ? 1 : ranges.get(ranges.size() - 1).level();
        }
    }
}
