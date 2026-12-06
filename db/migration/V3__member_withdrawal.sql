-- v2 DB를 v3로 올린다: 회원 탈퇴(DELETE /api/me) 때 반영된 제보는 누가 보냈는지 지우고 남긴다.
-- 실행: mysql ... < db/migration/V3__member_withdrawal.sql  (TiDB 는 웹 SQL Editor 에 붙여 넣어도 된다)
USE gilchingu;

ALTER TABLE report
    MODIFY COLUMN member_id BIGINT NULL COMMENT '회원번호 (탈퇴하면 비움: 반영된 제보만 남음)';
