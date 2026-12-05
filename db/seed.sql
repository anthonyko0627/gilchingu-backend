-- 길친구 기준 데이터
-- 경사 5단계 수치는 디자인 시안 기준 초안이다. 팀에서 확정하면 이 값만 바꾸면 된다.
USE gilchingu;

INSERT INTO slope_level (level, name, min_percent, max_percent, color, description) VALUES
(1, '평지',       0.00,  2.00, '#6CC4A4', '누구나 편하게 이동할 수 있어요'),
(2, '완만',       2.00,  5.00, '#F2C94C', '휠체어 혼자 이동할 수 있어요'),
(3, '보통',       5.00,  8.33, '#F2994A', '휠체어 경사로 기준(1/12) 안이에요'),
(4, '가파름',     8.33, 12.00, '#C9463F', '보호자와 함께 가는 걸 권해요'),
(5, '매우 가파름', 12.00, NULL, '#7A1F3D', '다른 길로 돌아가는 걸 추천해요')
ON DUPLICATE KEY UPDATE
  name = VALUES(name), min_percent = VALUES(min_percent), max_percent = VALUES(max_percent),
  color = VALUES(color), description = VALUES(description);
