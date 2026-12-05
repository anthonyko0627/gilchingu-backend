# 길친구 백엔드 (교통약자 맞춤형 경로 안내)

경사와 계단을 피해서, 내 조건에 맞는 길을 찾아주는 서비스의 서버예요. MVP 지원 지역은 경기도 안양시예요.

- 프론트엔드 저장소: [gilchingu-frontend](https://github.com/anthonyko0627/gilchingu-frontend)

| 역할 | 사용하는 것 |
|---|---|
| 서버 | Spring Boot 3 (Java 17), Spring Data JPA |
| DB | MySQL 8 (`db/schema.sql`, `db/seed.sql`) |
| 장소 검색 | 카카오 로컬 API (실시간 호출, 저장하지 않음) |
| 도보 경로 | T맵 보행자 경로 API |
| 경사 계산 | Open-Meteo Elevation API (경로 위 25m마다 고도를 재서 계산) |
| 저장용 주소·좌표 | 행정안전부 주소·좌표 API (다음 단계) |
| 로그인 | Google 로그인 (다음 단계) |

## 폴더 구조

```
├── db/            MySQL 스키마(schema.sql)와 기준 데이터(seed.sql)
├── docs/          작업 기록
├── src/           서버 코드 (com.gilchingu)
├── build.gradle
└── .env.example   키·비밀번호 예시
```

## 실행하기

### 1. DB 만들기

MySQL 8이 필요해요.

```bash
mysql -u root -p < db/schema.sql
mysql -u root -p < db/seed.sql
```

### 2. 서버 실행

JDK 17 이상이 필요해요.

1. `.env.example`을 복사해서 `.env`로 이름을 바꾸고 DB 비밀번호와 API 키를 채워요. (`.env`는 git에 올라가지 않아요)
2. 실행해요.

```bash
./gradlew bootRun        # Windows: gradlew.bat bootRun
```

IntelliJ에서는 이 폴더를 열고 `GilchinguApplication`을 실행해도 돼요.

### API 키 받는 곳

| 키 | 받는 곳 |
|---|---|
| `KAKAO_REST_API_KEY` | 카카오 디벨로퍼스 > 내 애플리케이션 > 앱 키 > REST API 키 |
| `TMAP_APP_KEY` | SK open API(openapi.sk.com) > 앱 만들기 > TMAP 사용 신청 |

## API

| 방법 | 주소 | 설명 |
|---|---|---|
| GET | `/api/slope-levels` | 경사 5단계 기준표 |
| GET | `/api/places/search?query=평촌&lat=&lng=` | 장소 검색 (안양시 범위) |
| POST | `/api/routes` | 이동 조건에 맞는 경로 검색 |

`POST /api/routes` 요청 예시:

```json
{
  "origin": { "name": "현재 위치", "lat": 37.3943, "lng": 126.9568 },
  "destination": { "name": "평촌중앙공원", "lat": 37.3895, "lng": 126.9622 },
  "condition": { "maxSlopeLevel": 3, "avoidStairs": true, "avoidCurb": true, "preferElevator": true }
}
```

오류는 `{ "code": "...", "message": "..." }` 모양으로 보내요. 화면은 `code`로 나눠요.

| code | 뜻 |
|---|---|
| `OUT_OF_SERVICE_AREA` | 안양시 밖 → "아직 이 지역은 안내하지 못해요" 화면 |
| `ROUTE_NOT_FOUND` | 갈 수 있는 길이 없음 |
| `TMAP_KEY_MISSING`, `KAKAO_KEY_MISSING` | 키를 아직 안 넣음 |

조건에 맞는 길이 하나도 없으면 오류가 아니라 `noMatchingRoute: true`로 보내요.

## 명세서와 달라진 점

- 회원 테이블: Google 로그인을 쓰기로 해서 아이디·비밀번호 대신 `google_sub`(구글 계정 고유 번호)를 넣었어요.
- 경사 5단계 수치(`db/seed.sql`)는 디자인 시안 기준 초안이에요. 팀에서 확정하면 이 파일만 바꾸면 돼요.

## 남은 일

- [ ] Google 로그인
- [ ] 저장 API (장소·경로·최근 경로), 이동 조건 API
- [ ] 제보 API, 이동장벽 목록 API (`GET /api/barriers`), 관리자
- [ ] 단차 회피·엘리베이터 우선을 경로 계산에 반영 (이동장벽 테이블 데이터 필요)
- [ ] `member.font_size` 값을 프론트와 맞추기 (`NORMAL / LARGE / XLARGE`)

자세한 내용은 [`docs/mvp-work-log.md`](docs/mvp-work-log.md)에 있어요.
