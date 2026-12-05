# 길친구 백엔드 MVP 작업 기록

> 작성일: 2026-12-05
> 범위: 1단계 — 프로젝트 뼈대 + 길 찾기 API
> 기준 자료: 기능 명세서, 데이터 명세서(11/26), API 결정 사항, [프론트엔드 저장소의 `docs/ui-ux-review.md`](https://github.com/anthonyko0627/gilchingu-frontend/blob/main/docs/ui-ux-review.md)

---

## 1. 한눈에 보기

| 항목 | 내용 |
|---|---|
| 프레임워크 | Spring Boot 3.3.5 |
| 언어 | Java 17 |
| 빌드 도구 | Gradle (wrapper 포함: `gradlew`, `gradlew.bat`) |
| DB | MySQL 8 + Spring Data JPA |
| 외부 API | 카카오 로컬(장소 검색), T맵 보행자 경로(도보 경로), Open-Meteo Elevation(고도) |
| 완성된 API | 경사 기준표, 장소 검색, 경로 검색 |
| 엔티티만 만든 것 | 회원, 이동조건, 이동장벽, 저장장소, 최근경로, 저장경로, 제보 |
| Lombok | 쓰지 않음 (getter를 직접 작성 → IDE 플러그인 설치 필요 없음) |

## 2. 폴더 구조

```
backend/
├── docs/                         이 문서
├── build.gradle                  의존성(라이브러리) 목록
├── .env.example                  키·비밀번호 예시 (.env 로 복사해서 사용)
└── src/
    ├── main/java/com/gilchingu/
    │   ├── GilchinguApplication.java   시작 파일
    │   ├── config/
    │   │   ├── GilchinguProperties.java application.yml 의 gilchingu.* 설정값
    │   │   └── WebConfig.java          CORS(프론트 주소 허용), RestClient 준비
    │   ├── common/
    │   │   ├── ApiException.java        화면에 보여줄 메시지 + 오류 코드
    │   │   └── GlobalExceptionHandler.java 모든 오류를 { code, message } 로 응답
    │   ├── slope/                      ③ 경사기준
    │   │   ├── SlopeLevel.java          엔티티
    │   │   ├── SlopeLevelRepository.java
    │   │   ├── SlopeLevelController.java GET /api/slope-levels
    │   │   ├── SlopeLevelResponse.java
    │   │   ├── SlopeRange.java          단계 하나의 % 범위
    │   │   └── SlopeClassifier.java     경사도(%) → 단계(1~5)
    │   ├── place/                      장소 검색
    │   │   ├── KakaoLocalClient.java    카카오 로컬 API 호출
    │   │   ├── PlaceController.java     GET /api/places/search
    │   │   └── PlaceResponse.java
    │   ├── route/                      경로 검색 (핵심)
    │   │   ├── RouteController.java     POST /api/routes
    │   │   ├── RouteService.java        전체 흐름
    │   │   ├── RouteRequest.java        요청 모양 (출발·도착·이동 조건)
    │   │   ├── RouteSearchResponse.java 응답 모양 (경로·구간·안내)
    │   │   ├── SlopeAnalyzer.java       고도로 구간별 경사 계산
    │   │   ├── GeoUtils.java            거리 계산, 25m 간격으로 점 다시 찍기
    │   │   ├── LatLng.java              위도·경도 한 점
    │   │   ├── tmap/TmapPedestrianClient.java  T맵 보행자 경로 API 호출
    │   │   ├── tmap/TmapRoute.java
    │   │   └── elevation/OpenMeteoElevationClient.java 고도 API 호출
    │   ├── member/  Member, MoveCondition (+ Repository)   ① 회원, ② 이동조건
    │   ├── barrier/ Barrier (+ Repository)                 ④ 이동장벽
    │   ├── saved/   SavedPlace, RecentRoute, SavedRoute    ⑤ ⑥ ⑦
    │   └── report/  Report (+ Repository)                  ⑧ 제보
    ├── main/resources/application.yml   서버 설정
    └── test/java/com/gilchingu/route/RouteLogicTest.java 경로 계산 규칙 테스트
```

DB를 만드는 SQL은 루트의 `db/schema.sql`(테이블 8개), `db/seed.sql`(경사 5단계 기준 데이터)에 있음.

## 3. API

| 방법 | 주소 | 설명 |
|---|---|---|
| GET | `/api/slope-levels` | 경사 5단계 기준표 (DB의 slope_level 테이블) |
| GET | `/api/places/search?query=&lat=&lng=` | 장소 검색. 안양시 범위 안에서만, 위치를 주면 가까운 순 |
| POST | `/api/routes` | 이동 조건에 맞는 경로 검색 |

### POST /api/routes

요청
```json
{
  "origin": { "name": "현재 위치", "lat": 37.3943, "lng": 126.9568 },
  "destination": { "name": "평촌중앙공원", "lat": 37.3895, "lng": 126.9622 },
  "condition": { "maxSlopeLevel": 3, "avoidStairs": true, "avoidCurb": true, "preferElevator": true }
}
```
`condition`을 안 보내면 기본값(경사 3단계, 계단·단차 피함, 엘리베이터 우선)을 씀.

응답 (주요 항목)

| 항목 | 뜻 |
|---|---|
| `noMatchingRoute` | `true`면 조건에 맞는 길이 하나도 없음 → 화면에서 "조건에 맞는 길이 없어요" |
| `routes[].label` | "조건에 맞는 길" / "가장 짧은 길" / "다른 길" / "다른 길 (조건 초과)" |
| `routes[].recommended` | 추천 경로인지 |
| `routes[].meetsCondition` | 이동 조건을 지키는지 |
| `routes[].distanceM`, `durationMin` | 거리(m), 예상 시간(분, T맵 값) |
| `routes[].maxSlopeLevel` | 가장 가파른 구간의 단계 |
| `routes[].stairsCount` | 계단 구간 수 |
| `routes[].warnings` | 예: "4단계 경사 포함 · 내 조건(3단계) 초과", "계단 1곳 포함" |
| `routes[].sections` | 경사 구간 목록 `{ level, distanceM, estimated }` |
| `routes[].path` | 경로 선 좌표 `[[위도, 경도], ...]` |
| `routes[].steps` | T맵 안내 문장 `{ description, distanceM, facility }` |

`estimated`는 고도 데이터로 추정한 경사인지 알려주는 값. 지금은 모두 `true`이고, 실측·제보로 확인된 구간을 `false`로 보내는 건 다음 단계(UI/UX 평가 P1 과제).

### 오류 응답

모든 오류는 `{ "code": "...", "message": "..." }` 모양. 프론트는 `code`로 화면을 나눔.

| code | HTTP | 뜻 |
|---|---|---|
| `OUT_OF_SERVICE_AREA` | 422 | 출발지나 도착지가 안양시 밖 |
| `ROUTE_NOT_FOUND` | 404 | 갈 수 있는 길이 없음 |
| `ROUTE_SEARCH_FAILED` | 502 | T맵 호출 실패 |
| `ELEVATION_FAILED` | 502 | 고도 API 호출 실패 |
| `PLACE_SEARCH_FAILED` | 502 | 카카오 장소 검색 실패 |
| `TMAP_KEY_MISSING`, `KAKAO_KEY_MISSING` | 503 | API 키를 아직 안 넣음 |
| `INVALID_INPUT` | 400 | 요청 값이 잘못됨 |
| `SERVER_ERROR` | 500 | 그 밖의 오류 (서버 로그에 기록) |

## 4. 경로 검색이 동작하는 순서 (`RouteService`)

1. **지원 지역 확인**: 출발지·도착지가 안양시 범위(`application.yml`의 `service-area`) 안인지 확인. 밖이면 `OUT_OF_SERVICE_AREA`.
2. **후보 경로 받기**: T맵 보행자 API를 옵션별로 불러 후보를 모음.
   - `0` 추천 경로
   - `30` 계단 제외 (계단 피함을 켰을 때만)
   - `10` 최단 경로
   - 거리와 좌표 수가 같은 경로는 하나만 남김.
3. **경사 계산**: 경로마다
   - 경로 선 위에 25m 간격으로 점을 다시 찍음 (`GeoUtils.resample`)
   - 그 점들의 고도를 Open-Meteo에서 받음 (한 번에 최대 100개씩 나눠 요청)
   - 이웃한 점 사이 경사도(%) = 높이 차이 ÷ 거리 × 100
   - DB 기준표로 단계(1~5)를 정하고, 같은 단계가 이어지면 한 구간으로 묶음 (`SlopeAnalyzer`)
   - 오르막·내리막은 같은 기준으로 봄 (절댓값)
4. **조건 판단**: 최대 경사 단계 ≤ 내 조건, 그리고 (계단 피함이면) 계단 0곳 → 조건 만족.
5. **추천**: 조건을 만족하는 길 중 가장 짧은 길을 "조건에 맞는 길"로 추천하고, 전체에서 가장 짧은 길도 "가장 짧은 길"로 함께 보여줌. 조건을 만족하는 길이 없으면 `noMatchingRoute: true`.

계단 판단은 T맵 응답의 `facilityType` 17(계단)을 셈.

## 5. DB 엔티티

데이터 명세서의 테이블 8개를 모두 엔티티로 만듦. 이번 단계에서 실제로 쓰는 건 `SlopeLevel`뿐이고, 나머지는 다음 단계(로그인·저장·제보)에서 씀.

| 테이블 | 엔티티 | 비고 |
|---|---|---|
| member | `Member` | 아이디·비밀번호 대신 `googleSub`(구글 계정 고유 번호) — Google 로그인 결정 반영 |
| move_condition | `MoveCondition` | 회원 1명당 1개 |
| slope_level | `SlopeLevel` | 경사 5단계 기준 |
| barrier | `Barrier` | 계단·단차·엘리베이터 등, 출처(공공데이터/제보) |
| saved_place | `SavedPlace` | 주소·좌표는 행안부 API 값만 저장 |
| recent_route | `RecentRoute` | 회원별 최근 20개 (지우는 처리는 다음 단계) |
| saved_route | `SavedRoute` | 경로 선은 저장 안 하고 불러올 때 다시 탐색 |
| report | `Report` | 처리상태 RECEIVED / CHECKING / APPLIED / REJECTED |

- 테이블은 `db/schema.sql`로 직접 만들고, JPA가 테이블을 바꾸지 않게 `ddl-auto: none`으로 둠.
- 가입일시·수정일시는 DB 기본값(CURRENT_TIMESTAMP)이 넣도록 `insertable = false`.

## 6. 설정

### application.yml 주요 값

| 설정 | 값 | 설명 |
|---|---|---|
| `server.port` | 8080 | 서버 포트 |
| `spring.config.import` | `optional:file:.env[.properties]` | `backend/.env` 파일이 있으면 읽음 |
| `gilchingu.frontend-origin` | `http://localhost:3000` | CORS 허용 주소 |
| `gilchingu.service-area` | 위도 37.355~37.445, 경도 126.885~127.000 | 안양시 대략 범위 (사각형) |
| `gilchingu.elevation.sample-interval-m` | 25 | 고도를 재는 간격(m) |

### .env (git에 안 올라감)

| 이름 | 설명 |
|---|---|
| `DB_USERNAME`, `DB_PASSWORD` | MySQL 계정 |
| `KAKAO_REST_API_KEY` | 카카오 디벨로퍼스 REST API 키 |
| `TMAP_APP_KEY` | SK open API의 TMAP 앱 키 |
| `FRONTEND_ORIGIN` | 프론트 주소 (기본 http://localhost:3000) |

## 7. 실행 방법

필요한 것: JDK 17 이상, MySQL 8

```bash
# 1. DB 만들기 (루트 폴더에서)
mysql -u root -p < db/schema.sql
mysql -u root -p < db/seed.sql

# 2. backend/.env.example 을 .env 로 복사하고 값 채우기

# 3. 실행
cd backend
gradlew.bat bootRun     # macOS/Linux: ./gradlew bootRun

# 테스트
gradlew.bat test
```

확인: 브라우저에서 http://localhost:8080/api/slope-levels 를 열면 경사 5단계가 JSON으로 나와야 함.

## 8. 확인한 것

| 확인 | 결과 |
|---|---|
| 컴파일 | 작업 환경에서 Spring 라이브러리를 내려받을 수 없어서, Spring 클래스 모양만 흉내 낸 대체 파일로 전체 코드를 컴파일함 → 통과 |
| 경로 계산 규칙 | 같은 내용을 `RouteLogicTest`(JUnit)로 남겨 둠. 작업 환경에서 같은 검사를 돌려 6개 모두 통과: 25m 다시 찍기, 경사 단계 나누기, 구간 묶기, T맵 응답에서 계단 세기, 조건에 맞는 길 추천, 조건에 맞는 길 없음 |

**확인 못 한 것**
- 실제 Spring·MySQL로 서버 띄우기 (PC에서 처음 `gradlew.bat bootRun` 할 때 확인 필요)
- 실제 카카오·T맵·Open-Meteo 호출 (키 없음 / 작업 환경 네트워크 제한)
- T맵 응답 형식은 공식 문서 기준으로 작성함. 실제 응답과 다르면 `TmapPedestrianClient.parse`를 고치면 됨

## 9. 알아둘 점

- **경사 정확도**: Open-Meteo 고도는 격자 단위 추정값이라 짧은 경사로나 보도 턱은 잘 안 잡힘. 그래서 모든 구간을 `estimated: true`로 보냄.
- **단차 피함·엘리베이터 우선**: 요청으로 받기는 하지만 아직 경로 계산에 반영하지 않음. 이동장벽(barrier) 테이블에 데이터가 쌓이면 경로 근처 장벽을 찾아 반영할 예정.
- **지원 지역**: 안양시 경계가 아니라 사각형 범위로 판단함. 경계 근처는 조금 넓거나 좁을 수 있음.
- **API 호출 수**: 경로 검색 한 번에 T맵 최대 3번 + Open-Meteo 경로당 1번 이상. 무료 사용량을 넘지 않게 나중에 캐시(같은 요청 결과 저장) 검토.
- **경사 5단계 수치**: `db/seed.sql`은 디자인 시안 기준 초안. 팀에서 확정하면 이 파일만 바꾸면 됨 (코드 수정 필요 없음).

## 10. 다음 할 일

- [ ] PC에서 `gradlew.bat bootRun`으로 실제 실행 확인
- [ ] 카카오·T맵 키 넣고 실제 API 응답 확인
- [ ] Google 로그인 (Spring Security OAuth2, 첫 로그인 시 회원 생성 + 약관 동의)
- [ ] 이동 조건 저장·불러오기 API (회원)
- [ ] 저장 장소·최근 경로·저장 경로 API (행안부 주소·좌표 API 연동, UTM-K → WGS84 변환)
- [ ] 이동장벽 API (계단·단차·엘리베이터 목록, 공공데이터 적재)
- [ ] 단차 회피·엘리베이터 우선을 경로 계산에 반영
- [ ] 제보 API + 관리자 처리 (반영 시 이동장벽 등록)
- [ ] 실측·제보로 확인된 구간은 `estimated: false`로 표시
