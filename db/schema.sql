-- 길친구 DB 스키마 (MySQL 8)
-- 데이터 명세서 v1.0.0(11/26) 기준 8개 테이블 + 확인된 경사(verified_slope).
-- 바뀐 점은 README "바뀐 점 (명세서 대비)" 참고.
-- 이미 만든 DB는 db/migration/ 의 SQL 을 차례로 실행하면 된다 (v1 → V2, v2 → V3, v3 → V4).

CREATE DATABASE IF NOT EXISTS gilchingu DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE gilchingu;

-- ③ 경사기준: 다른 테이블이 참조하므로 먼저 만든다
CREATE TABLE IF NOT EXISTS slope_level (
    level        INT           NOT NULL COMMENT '경사단계 1~5',
    name         VARCHAR(20)   NOT NULL COMMENT '단계명',
    min_percent  DECIMAL(5,2)  NOT NULL COMMENT '최소경사도(%)',
    max_percent  DECIMAL(5,2)      NULL COMMENT '최대경사도(%), 5단계는 상한 없음',
    color        VARCHAR(7)    NOT NULL COMMENT '표시색상 #RRGGBB',
    description  VARCHAR(200)      NULL COMMENT '단계설명',
    PRIMARY KEY (level),
    CONSTRAINT chk_slope_level CHECK (level BETWEEN 1 AND 5)
) COMMENT '경사기준';

-- ① 회원
CREATE TABLE IF NOT EXISTS member (
    member_id       BIGINT        NOT NULL AUTO_INCREMENT COMMENT '회원번호',
    google_sub      VARCHAR(64)   NOT NULL COMMENT '구글 계정 고유 번호(sub)',
    name            VARCHAR(50)   NOT NULL COMMENT '이름',
    email           VARCHAR(100)  NOT NULL COMMENT '이메일',
    role            VARCHAR(10)   NOT NULL DEFAULT 'MEMBER' COMMENT 'MEMBER / ADMIN',
    mobility        VARCHAR(20)       NULL COMMENT '이동 방식 WHEELCHAIR / STROLLER / SENIOR / ETC',
    notify          BOOLEAN       NOT NULL DEFAULT TRUE COMMENT '알림수신여부',
    font_size       VARCHAR(10)   NOT NULL DEFAULT 'NORMAL' COMMENT 'NORMAL / LARGE / XLARGE',
    terms_agreed_at DATETIME      NOT NULL COMMENT '약관동의일시',
    created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '가입일시',
    PRIMARY KEY (member_id),
    UNIQUE KEY uk_member_google_sub (google_sub),
    UNIQUE KEY uk_member_email (email)
) COMMENT '회원';

-- ② 이동조건 (회원 1명당 1개)
CREATE TABLE IF NOT EXISTS move_condition (
    condition_id       BIGINT    NOT NULL AUTO_INCREMENT COMMENT '조건번호',
    member_id          BIGINT    NOT NULL COMMENT '회원번호',
    max_slope_level    INT       NOT NULL DEFAULT 3 COMMENT '최대경사단계',
    avoid_stairs       BOOLEAN   NOT NULL DEFAULT TRUE COMMENT '계단회피',
    avoid_curb         BOOLEAN   NOT NULL DEFAULT TRUE COMMENT '단차회피',
    prefer_elevator    BOOLEAN   NOT NULL DEFAULT TRUE COMMENT '엘리베이터우선',
    updated_at         DATETIME  NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '수정일시',
    PRIMARY KEY (condition_id),
    UNIQUE KEY uk_move_condition_member (member_id),
    CONSTRAINT fk_move_condition_member FOREIGN KEY (member_id) REFERENCES member (member_id) ON DELETE CASCADE,
    CONSTRAINT fk_move_condition_slope  FOREIGN KEY (max_slope_level) REFERENCES slope_level (level)
) COMMENT '이동조건';

-- ⑧ 제보 (이동장벽이 참조하므로 먼저 만든다)
CREATE TABLE IF NOT EXISTS report (
    report_id     BIGINT         NOT NULL AUTO_INCREMENT COMMENT '제보번호',
    member_id     BIGINT             NULL COMMENT '회원번호 (탈퇴하면 비움: 반영된 제보만 남음)',
    type          VARCHAR(20)    NOT NULL COMMENT 'STAIRS / CURB / STEEP / ELEVATOR_BROKEN / CONSTRUCTION / ETC',
    place_name    VARCHAR(100)       NULL COMMENT '장소명',
    latitude      DECIMAL(10,7)  NOT NULL COMMENT '위도(WGS84)',
    longitude     DECIMAL(10,7)  NOT NULL COMMENT '경도(WGS84)',
    content       VARCHAR(500)   NOT NULL COMMENT '제보내용',
    photo_path    VARCHAR(255)       NULL COMMENT '사진 파일 경로',
    status        VARCHAR(10)    NOT NULL DEFAULT 'RECEIVED' COMMENT 'RECEIVED / CHECKING / APPLIED / REJECTED',
    admin_memo    VARCHAR(500)       NULL COMMENT '처리 메모 (반영 안 된 이유 등, 제보자에게 보임)',
    created_at    DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '제보일시',
    handled_at    DATETIME           NULL COMMENT '처리일시',
    handler_id    BIGINT             NULL COMMENT '처리자번호(관리자)',
    PRIMARY KEY (report_id),
    KEY idx_report_status (status),
    KEY idx_report_member (member_id, created_at),
    CONSTRAINT fk_report_member  FOREIGN KEY (member_id)  REFERENCES member (member_id),
    CONSTRAINT fk_report_handler FOREIGN KEY (handler_id) REFERENCES member (member_id)
) COMMENT '제보';

-- ④ 이동장벽
CREATE TABLE IF NOT EXISTS barrier (
    barrier_id    BIGINT         NOT NULL AUTO_INCREMENT COMMENT '장벽번호',
    type          VARCHAR(20)    NOT NULL COMMENT 'STAIRS / CURB / ELEVATOR / CONSTRUCTION / ETC',
    place_name    VARCHAR(100)       NULL COMMENT '장소명',
    latitude      DECIMAL(10,7)  NOT NULL COMMENT '위도(WGS84)',
    longitude     DECIMAL(10,7)  NOT NULL COMMENT '경도(WGS84)',
    detail         VARCHAR(500)      NULL COMMENT '상세내용',
    from_latitude  DECIMAL(10,7)     NULL COMMENT '선으로 된 장벽(계단 등)의 시작 위도',
    from_longitude DECIMAL(10,7)     NULL COMMENT '선으로 된 장벽의 시작 경도',
    to_latitude    DECIMAL(10,7)     NULL COMMENT '선으로 된 장벽의 끝 위도',
    to_longitude   DECIMAL(10,7)     NULL COMMENT '선으로 된 장벽의 끝 경도',
    available     BOOLEAN        NOT NULL DEFAULT TRUE COMMENT '이용가능여부',
    source        VARCHAR(20)    NOT NULL COMMENT 'PUBLIC_DATA / REPORT / OSM',
    report_id     BIGINT             NULL COMMENT '제보번호',
    updated_at    DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '수정일시',
    PRIMARY KEY (barrier_id),
    KEY idx_barrier_location (latitude, longitude),
    UNIQUE KEY uk_barrier_report (report_id),
    CONSTRAINT fk_barrier_report FOREIGN KEY (report_id) REFERENCES report (report_id)
) COMMENT '이동장벽';

-- 확인된 경사: 실측하거나 제보로 확인한 지점의 경사도. 경로 구간의 estimated=false 근거.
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

-- ⑤ 저장장소 (주소·좌표는 행안부 API 값만 저장)
CREATE TABLE IF NOT EXISTS saved_place (
    place_id      BIGINT         NOT NULL AUTO_INCREMENT COMMENT '저장장소번호',
    member_id     BIGINT         NOT NULL COMMENT '회원번호',
    alias         VARCHAR(30)    NOT NULL COMMENT '별칭',
    place_name    VARCHAR(100)       NULL COMMENT '장소명 (검색 결과 이름)',
    road_address  VARCHAR(200)   NOT NULL COMMENT '도로명주소',
    latitude      DECIMAL(10,7)  NOT NULL COMMENT '위도(WGS84)',
    longitude     DECIMAL(10,7)  NOT NULL COMMENT '경도(WGS84)',
    created_at    DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '저장일시',
    PRIMARY KEY (place_id),
    UNIQUE KEY uk_saved_place_address (member_id, road_address),
    CONSTRAINT fk_saved_place_member FOREIGN KEY (member_id) REFERENCES member (member_id) ON DELETE CASCADE
) COMMENT '저장장소';

-- ⑥ 최근경로 (회원별 최근 20개만 유지: 애플리케이션에서 처리)
CREATE TABLE IF NOT EXISTS recent_route (
    recent_id           BIGINT         NOT NULL AUTO_INCREMENT COMMENT '최근경로번호',
    member_id           BIGINT         NOT NULL COMMENT '회원번호',
    origin_name         VARCHAR(100)       NULL COMMENT '출발지 이름',
    origin_address      VARCHAR(200)   NOT NULL COMMENT '출발지주소',
    origin_lat          DECIMAL(10,7)  NOT NULL,
    origin_lng          DECIMAL(10,7)  NOT NULL,
    destination_name    VARCHAR(100)       NULL COMMENT '도착지 이름',
    destination_address VARCHAR(200)   NOT NULL COMMENT '도착지주소',
    destination_lat     DECIMAL(10,7)  NOT NULL,
    destination_lng     DECIMAL(10,7)  NOT NULL,
    searched_at         DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '검색일시',
    PRIMARY KEY (recent_id),
    KEY idx_recent_route_member (member_id, searched_at),
    CONSTRAINT fk_recent_route_member FOREIGN KEY (member_id) REFERENCES member (member_id) ON DELETE CASCADE
) COMMENT '최근경로';

-- ⑦ 저장경로 (경로 선은 저장하지 않고 불러올 때 다시 탐색)
CREATE TABLE IF NOT EXISTS saved_route (
    route_id            BIGINT         NOT NULL AUTO_INCREMENT COMMENT '저장경로번호',
    member_id           BIGINT         NOT NULL COMMENT '회원번호',
    name                VARCHAR(30)    NOT NULL COMMENT '경로이름',
    origin_name         VARCHAR(100)       NULL COMMENT '출발지 이름',
    origin_address      VARCHAR(200)   NOT NULL,
    origin_lat          DECIMAL(10,7)  NOT NULL,
    origin_lng          DECIMAL(10,7)  NOT NULL,
    destination_name    VARCHAR(100)       NULL COMMENT '도착지 이름',
    destination_address VARCHAR(200)   NOT NULL,
    destination_lat     DECIMAL(10,7)  NOT NULL,
    destination_lng     DECIMAL(10,7)  NOT NULL,
    max_slope_level     INT                NULL COMMENT '최대경사단계',
    distance_m          INT                NULL COMMENT '총거리(m)',
    duration_min        INT                NULL COMMENT '예상소요시간(분)',
    created_at          DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '저장일시',
    PRIMARY KEY (route_id),
    KEY idx_saved_route_member (member_id, created_at),
    CONSTRAINT fk_saved_route_member FOREIGN KEY (member_id) REFERENCES member (member_id) ON DELETE CASCADE,
    CONSTRAINT fk_saved_route_slope  FOREIGN KEY (max_slope_level) REFERENCES slope_level (level)
) COMMENT '저장경로';
