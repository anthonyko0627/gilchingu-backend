-- v1 스키마(첫 커밋)로 이미 만든 DB를 v2로 올린다. 새로 만드는 DB는 schema.sql 만 실행하면 된다.
-- 실행: mysql -u root -p < db/migration/V2__login_saved_report.sql
USE gilchingu;

-- 회원: 이동 방식, 약관 동의 일시, 글자 크기 값을 화면과 맞춤 (SMALL/NORMAL/LARGE → NORMAL/LARGE/XLARGE)
ALTER TABLE member
    ADD COLUMN mobility VARCHAR(20) NULL COMMENT '이동 방식 WHEELCHAIR / STROLLER / SENIOR / ETC' AFTER role,
    ADD COLUMN terms_agreed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '약관동의일시' AFTER font_size,
    MODIFY COLUMN font_size VARCHAR(10) NOT NULL DEFAULT 'NORMAL' COMMENT 'NORMAL / LARGE / XLARGE';
ALTER TABLE member ALTER COLUMN terms_agreed_at DROP DEFAULT;
-- NORMAL·LARGE 는 그대로, 없어진 SMALL 만 NORMAL 로
UPDATE member SET font_size = 'NORMAL' WHERE font_size = 'SMALL';

-- 제보: 장소명, 처리 메모
ALTER TABLE report
    ADD COLUMN place_name VARCHAR(100) NULL COMMENT '장소명' AFTER type,
    ADD COLUMN admin_memo VARCHAR(500) NULL COMMENT '처리 메모 (반영 안 된 이유 등, 제보자에게 보임)' AFTER status,
    ADD KEY idx_report_member (member_id, created_at);

-- 저장장소: 검색 결과 이름
ALTER TABLE saved_place
    ADD COLUMN place_name VARCHAR(100) NULL COMMENT '장소명 (검색 결과 이름)' AFTER alias;

-- 최근경로·저장경로: 출발지·도착지 이름
ALTER TABLE recent_route
    ADD COLUMN origin_name VARCHAR(100) NULL COMMENT '출발지 이름' AFTER member_id,
    ADD COLUMN destination_name VARCHAR(100) NULL COMMENT '도착지 이름' AFTER origin_lng;
ALTER TABLE saved_route
    ADD COLUMN origin_name VARCHAR(100) NULL COMMENT '출발지 이름' AFTER name,
    ADD COLUMN destination_name VARCHAR(100) NULL COMMENT '도착지 이름' AFTER origin_lng,
    ADD KEY idx_saved_route_member (member_id, created_at);

-- 확인된 경사 (새 테이블)
CREATE TABLE IF NOT EXISTS verified_slope (
    verified_id    BIGINT         NOT NULL AUTO_INCREMENT COMMENT '확인경사번호',
    place_name     VARCHAR(100)       NULL COMMENT '장소명',
    latitude       DECIMAL(10,7)  NOT NULL COMMENT '위도(WGS84)',
    longitude      DECIMAL(10,7)  NOT NULL COMMENT '경도(WGS84)',
    slope_percent  DECIMAL(5,2)   NOT NULL COMMENT '경사도(%)',
    source         VARCHAR(20)    NOT NULL COMMENT 'MEASURED / REPORT',
    report_id      BIGINT             NULL COMMENT '제보번호',
    updated_at     DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '수정일시',
    PRIMARY KEY (verified_id),
    KEY idx_verified_slope_location (latitude, longitude),
    UNIQUE KEY uk_verified_slope_report (report_id),
    CONSTRAINT fk_verified_slope_report FOREIGN KEY (report_id) REFERENCES report (report_id)
) COMMENT '확인된 경사';
