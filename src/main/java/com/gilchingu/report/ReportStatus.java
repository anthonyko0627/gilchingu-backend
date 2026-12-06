package com.gilchingu.report;

/** 제보 처리 상태: 접수됨 → 확인 중 → 반영됨 / 반영 안 됨 */
public enum ReportStatus {
    RECEIVED, CHECKING, APPLIED, REJECTED;

    public boolean isFinished() {
        return this == APPLIED || this == REJECTED;
    }
}
