-- v3 DB를 v4로 올린다: 계단처럼 선으로 된 장벽의 시작·끝 좌표를 저장한다.
-- (경로와 나란히 겹치는 계단만 "경로 위 계단"으로 세고, 옆으로 빠지는 계단은 세지 않기 위해)
-- 실행: mysql ... < db/migration/V4__barrier_line.sql  (TiDB 는 웹 SQL Editor 에 붙여 넣어도 된다)
USE gilchingu;

ALTER TABLE barrier ADD COLUMN from_latitude  DECIMAL(10,7) NULL COMMENT '선으로 된 장벽(계단 등)의 시작 위도' AFTER detail;
ALTER TABLE barrier ADD COLUMN from_longitude DECIMAL(10,7) NULL COMMENT '선으로 된 장벽의 시작 경도' AFTER from_latitude;
ALTER TABLE barrier ADD COLUMN to_latitude    DECIMAL(10,7) NULL COMMENT '선으로 된 장벽의 끝 위도' AFTER from_longitude;
ALTER TABLE barrier ADD COLUMN to_longitude   DECIMAL(10,7) NULL COMMENT '선으로 된 장벽의 끝 경도' AFTER to_latitude;
