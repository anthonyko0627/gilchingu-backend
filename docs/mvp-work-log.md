# 길친구 백엔드 MVP 작업 기록

> 작성일: 2026-12-05
> 범위: 1단계 — 프로젝트 뼈대 + 길 찾기 API / 2단계 — 로그인·저장·이동장벽·제보·관리자·경로 반영 (11장)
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
- 가입일시·수정일시는 2단계부터 Hibernate가 넣음(`@CreationTimestamp`, `@UpdateTimestamp`). 테스트용 메모리 DB에서도 같은 값이 들어가게 하려고 바꿈.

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

- **경사 정확도**: Open-Meteo 고도는 격자 단위 추정값이라 짧은 경사로나 보도 턱은 잘 안 잡힘. 그래서 고도로 계산한 구간은 `estimated: true`로 보냄 (2단계부터 확인된 경사가 있는 구간은 `false`).
- **단차 피함·엘리베이터 우선**: 2단계에서 경로 계산에 반영함 (11-5).
- **지원 지역**: 안양시 경계가 아니라 사각형 범위로 판단함. 경계 근처는 조금 넓거나 좁을 수 있음.
- **API 호출 수**: 경로 검색 한 번에 T맵 최대 3번 + Open-Meteo 경로당 1번 이상. 2단계에서 캐시를 넣음 (11-6).
- **경사 5단계 수치**: `db/seed.sql`은 디자인 시안 기준 초안. 팀에서 확정하면 이 파일만 바꾸면 됨 (코드 수정 필요 없음).

## 10. 다음 할 일

- [x] PC에서 `gradlew.bat bootRun`으로 실제 실행 확인 (2단계에서 MySQL 8 로 확인)
- [ ] 카카오·T맵 키 넣고 실제 API 응답 확인
- [x] Google 로그인 (Spring Security OAuth2, 첫 로그인 시 회원 생성 + 약관 동의)
- [x] 이동 조건 저장·불러오기 API (회원)
- [x] 저장 장소·최근 경로·저장 경로 API (행안부 주소·좌표 API 연동, UTM-K → WGS84 변환)
- [x] 이동장벽 API (계단·단차·엘리베이터 목록, 공공데이터 적재)
- [x] 단차 회피·엘리베이터 우선을 경로 계산에 반영
- [x] 제보 API + 관리자 처리 (반영 시 이동장벽 등록)
- [x] 실측·제보로 확인된 구간은 `estimated: false`로 표시

---

## 11. 2단계 작업 (2026-12-05)

10장의 할 일을 모두 만들었다. 실제 외부 키(T맵·카카오·구글·행안부)는 아직 없어서, 외부 호출 부분은 가짜로 바꾼 테스트와 문서 기준 코드로 확인했다.

### 11-1. 로그인 (`auth/`)

| 단계 | 내용 |
|---|---|
| 1 | 프론트엔드가 구글 로그인 버튼(Google Identity Services)으로 **ID 토큰**을 받아 `POST /api/auth/google`로 보냄 |
| 2 | 서버가 구글 공개키로 서명 확인 + 발급자(accounts.google.com)·대상(`GOOGLE_CLIENT_ID`)·만료·이메일 확인 여부 검사 (`GoogleIdTokenVerifier`) |
| 3 | 처음 온 사람: 약관 동의 없이 오면 `signupRequired: true`와 구글 이름·이메일만 돌려줌 → 화면에서 동의 받고 `agreeTerms: true`로 다시 → 회원·기본 이동 조건 생성 |
| 4 | 우리 서버 토큰(JWT, HS256, 14일) 발급. `sub` = 회원번호, `roles` = `[MEMBER]` 또는 `[MEMBER, ADMIN]` |
| 5 | 이후 요청은 `Authorization: Bearer {토큰}`. 서버는 로그인 상태를 저장하지 않음 (세션 없음) |

- **왜 이 방식인가**: 프론트(3000)와 서버(8080) 주소가 달라서 쿠키·리다이렉트 방식(Spring OAuth2 Login)은 설정이 복잡하다. ID 토큰을 받아 확인하는 방식이 단순하고, 나중에 앱(PWA)에서도 그대로 쓸 수 있다.
- **관리자**: `ADMIN_EMAILS`에 있는 이메일로 로그인하면 관리자. 로그인할 때마다 다시 확인한다.
- **개발용 로그인**: `DEV_LOGIN=true`일 때만 `POST /api/auth/dev-login {email, name}`이 생긴다. 키 없이 화면을 붙여 볼 때 쓴다. 운영에서는 끈다.
- **권한** (`SecurityConfig`): 누구나 — 로그인·경사 기준표·장소 검색·경로 검색·장벽 목록 / 회원 — `/api/me/**`, `/api/reports/**` / 관리자 — `/api/admin/**` / 나머지 주소는 모두 막음.
- CORS도 여기서 설정한다 (`FRONTEND_ORIGIN`, 쉼표로 여러 개 가능). 원래 있던 `WebConfig`는 지웠다.

### 11-2. 내 정보·이동 조건 (`member/`)

- `GET /api/me`: 회원 + 설정(`fontSize`, `notify`) + 이동 방식(`mobility`) + 이동 조건. 프론트 `lib/store.js`의 `settings`, `condition`, `mobility`와 같은 이름.
- `PATCH /api/me/settings`: 보낸 값만 바뀜. `fontSize`는 `NORMAL / LARGE / XLARGE` (DB 값을 화면에 맞춤).
- `GET/PUT /api/me/condition`: 경사 1~5단계, 계단·단차 피함, 엘리베이터 우선.
- 경로 검색에서 로그인한 회원이 `condition`을 안 보내면 저장한 조건을 쓴다.

### 11-3. 저장 장소·저장 경로·최근 경로 (`saved/`, `address/`)

| 데이터 | 규칙 |
|---|---|
| 저장 장소 | 받은 주소로 **행안부 검색 API** → 표준 도로명주소, **좌표제공 API** → 출입구 좌표(UTM-K) → `UtmK`로 WGS84 변환해서 저장. 같은 도로명주소는 `409 DUPLICATE_PLACE`. 주소를 못 찾으면 `422 ADDRESS_NOT_FOUND` |
| 저장 경로 | 출발·도착(이름·주소·좌표)과 요약(최대 경사, 거리, 시간)만 저장. 경로 선은 불러올 때 다시 검색 (명세) |
| 최근 경로 | 같은 출발·도착(주소가 같거나 좌표 10m 안)이면 새로 만들지 않고 맨 위로. 20개가 넘으면 오래된 것부터 지움 |
| 기기 데이터 옮기기 | `POST /api/me/import`: 로그인 전 localStorage 데이터를 한 번에. 중복·주소 못 찾은 장소는 건너뛰고 `placesSkipped`로 알려줌 |

- 행안부 키가 없으면(개발 중) 받은 주소·좌표를 그대로 저장한다. 키를 넣으면 코드 수정 없이 행안부 값으로 바뀐다.
- UTM-K 변환은 proj4j 라이브러리 사용: 원점 위도 38°, 경도 127.5°, 축척 0.9996, 가산값 X 1,000,000 / Y 2,000,000, GRS80.
- "현재 위치"처럼 주소가 없는 곳은 DB 주소 칸(빈칸 불가)에 이름을 넣고, 응답에서는 `roadAddress: ""`로 돌려준다.

### 11-4. 제보·관리자·이동장벽 (`report/`, `barrier/`, `slope/`)

**제보**
- `POST /api/reports`: JSON 또는 form-data(`report` JSON + `photo`). 안양시 밖은 `OUT_OF_SERVICE_AREA`.
- 사진: 10MB까지, 파일 앞부분(매직 바이트)으로 JPG·PNG·WEBP·HEIC인지 확인. 파일 이름은 새로 만들어 `UPLOAD_DIR/reports/`에 저장. 제보한 사람과 관리자만 볼 수 있음.

**관리자 처리** (`PATCH /api/admin/reports/{id}`)

| 제보 종류 | 반영(APPLIED)하면 |
|---|---|
| 계단, 단차 | 이동장벽 STAIRS / CURB 등록 |
| 엘리베이터 고장 | 이동장벽 ELEVATOR, **이용 불가**로 등록 |
| 공사 | 이동장벽 CONSTRUCTION, **이용 불가(막힘)**로 등록 |
| 경사 | 현장에서 잰 경사도(`slopePercent`) 필수 → 확인된 경사(`verified_slope`) 등록 |
| 기타 | 이동장벽 ETC |

- 반영·반영 안 함이 끝난 제보는 다시 처리할 수 없음 (`409 REPORT_ALREADY_HANDLED`). `memo`는 제보자의 "내 제보"에 보인다.
- 등록할 때 `barrier` 값으로 종류·이름·설명·이용 가능 여부를 고칠 수 있다.

**이동장벽**
- `GET /api/barriers`: 누구나. 종류로 거르기, 위치를 주면 반경 안을 가까운 순으로. 프론트 `mockBarriers`와 같은 모양.
- 관리자: 등록·고치기(엘리베이터 고장 → 수리 등)·삭제, 공공데이터 CSV 올리기.

**공공데이터 CSV**

```
type,place_name,latitude,longitude,detail,available
ELEVATOR,평촌역 1번 출구 엘리베이터,37.3943,126.9637,지상 ↔ 대합실,true
STAIRS,"안양시청 후문 계단",37.3949,126.9575,계단 14칸,true
```

- 공공데이터포털의 원본 파일은 기관마다 칸 이름이 달라서, 위 6칸으로 정리해서 올린다 (엑셀에서 "CSV UTF-8"로 저장).
- 잘못된 줄·안양시 밖 줄은 건너뛰고 줄 번호와 이유를 돌려준다. `replace=true`면 기존 공공데이터 장벽만 지우고 새로 넣는다 (제보로 생긴 장벽은 그대로).

**확인된 경사** (`verified_slope`, 새 테이블)
- 실측(MEASURED, 관리자가 `/api/admin/verified-slopes`로 등록) 또는 경사 제보 반영(REPORT).

### 11-5. 경로 검색에 반영 (`RouteService`, `RouteBarrierAnalyzer`, `SlopeAnalyzer`)

후보 경로 전체를 감싸는 범위(+60m)의 장벽·확인된 경사를 DB에서 한 번에 꺼낸 뒤 경로마다 살핀다.

| 항목 | 규칙 | 조건 위반 |
|---|---|---|
| 경로 위 장벽 | 경로 선에서 15m 안 (`near-route-m`) | |
| 계단 | T맵 계단 + 경로 위 계단 장벽. T맵 계단과 20m 안이면 같은 계단으로 보고 한 번만 셈 | 계단 피함일 때 |
| 단차 | 경로 위 단차 장벽 | 단차 피함일 때 |
| 막힌 공사 | 이용 불가 공사 장벽 | 누구에게나 |
| 지나갈 수 있는 공사·기타 | 안내 문구만 | |
| 육교·지하보도 | T맵 facilityType 12·14 구간 가운데에서 40m 안 엘리베이터를 찾음 (`elevator-search-m`). 고장 난 엘리베이터는 안내 | |
| 엘리베이터 우선 | 쓸 수 있는 엘리베이터가 없는 육교·지하보도 하나당 **300m 벌점** → 추천 순서만 뒤로 | 위반은 아님 |
| 확인된 경사 | 25m 구간에서 15m 안에 확인된 경사가 있으면 그 값으로 단계를 정하고 `estimated: false` | 경사 조건으로 판단 |

- 추천: 조건에 맞는 길 중 **거리 + 벌점**이 가장 작은 길. "가장 짧은 길"은 지금처럼 거리만으로.
- 응답에 더한 값: `curbCount`, `barriers`(경로 위 장벽 + 육교·지하보도 옆 엘리베이터, 지도 표시용). 벌점은 응답에 넣지 않음.
- 경사 구간은 같은 단계라도 추정·확인이 다르면 나눈다.

### 11-6. 외부 API 캐시

| 대상 | 방법 |
|---|---|
| T맵 | 출발·도착 좌표(소수 5자리 ≈ 1m)와 옵션이 같으면 30분 동안 다시 묻지 않음 (`tmap.cache-minutes`) |
| Open-Meteo 고도 | 좌표(소수 6자리)별로 30일 기억. 처음 보는 좌표만 100개씩 묶어서 물음 |

메모리 캐시(Caffeine)라서 서버를 다시 켜면 비어진다.

### 11-7. DB 바뀐 점

- `schema.sql`: 회원 `mobility`·`terms_agreed_at`, 글자 크기 값, 제보 `place_name`·`admin_memo`, 저장장소 `place_name`, 최근·저장경로 `origin_name`·`destination_name`, 새 테이블 `verified_slope`, 조회용 인덱스 2개.
- 이미 v1으로 만든 DB는 `db/migration/V2__login_saved_report.sql`로 올린다 (글자 크기 `SMALL`은 `NORMAL`로 바꿈).

### 11-8. 확인한 것

| 확인 | 결과 |
|---|---|
| 테스트 (`gradlew.bat test`) | 29개 모두 통과. 순수 규칙 18개 + 메모리 DB(H2)로 서버 전체를 띄워서 API 흐름 11개 |
| API 흐름 테스트 | 약관 동의 가입 → 토큰 없음·틀림 401 → 설정·조건 저장 → 장소 저장·중복 409·다른 회원 접근 404 → 최근 경로 20개·맨 위로 → 기기 데이터 옮기기 → 사진 제보·사진 권한 → 일반 회원의 관리자 주소 403 → 단차 제보 반영 후 경로 검색이 "조건에 맞는 길 없음"으로 바뀜 → 저장한 조건으로 다시 검색 → 경사 제보 반영 후 `estimated: false` → 가짜 사진·안양시 밖·잘못된 종류 거절 → CSV 넣기·바꿔 넣기 |
| 실제 MySQL 8 | 임시 MySQL에 `schema.sql`·`seed.sql`을 넣고 `ddl-auto=validate`로 서버를 띄움 → 엔티티와 테이블이 모두 맞음. 개발용 로그인으로 실제 요청을 보내 회원·장소·경로·최근 경로·사진 제보·관리자 반영·CSV·확인된 경사가 DB에 바르게 들어가는 것, CORS 응답 확인 |
| 마이그레이션 | v1 스키마로 만든 DB에 `V2__...sql`을 실행 → 9개 테이블의 칸이 새 `schema.sql`로 만든 DB와 똑같음 |

**확인 못 한 것**
- 실제 구글 로그인, T맵·카카오·행안부 실제 응답 (키 없음). 행안부 응답 칸 이름(`roadAddr`, `admCd`, `entX` 등)은 공식 문서 기준.
- 안양시 실제 공공데이터 (CSV 형식만 정해 둠).

### 11-9. 남은 일

- [ ] 키 넣고 실제 응답 확인 (T맵·카카오·구글·행안부)
- [ ] 안양시 공공데이터를 CSV로 정리해서 넣기
- [ ] 지원 지역을 사각형 대신 안양시 실제 경계(다각형)로 판단
- [x] 회원 탈퇴 (12장)
- [ ] 프론트엔드: 구글 로그인 버튼, `lib/store.js`를 API 호출로 바꾸기, 첫 로그인 때 `/api/me/import`

## 12. 3단계 작업 (2026-12-06) — TiDB 배포 DB, 회원 탈퇴, 관리자 제보자 이름

### 배포용 DB: TiDB Cloud Starter
- 무료 플랜, 도쿄(ap-northeast-1), 지출 한도 $0 (카드 등록 없음 → 무료 한도를 넘으면 요금 대신 느려지거나 연결 거절)
- 무료 한도: 데이터베이스 1개당 저장공간 5 GiB, 한 달 5천만 RU, 동시 연결 400개
- `schema.sql`·`seed.sql`을 넣고 `ddl-auto=validate`로 엔티티와 테이블이 맞는 것 확인 (외래키·`ON UPDATE CURRENT_TIMESTAMP`·`COMMENT`·`CHECK` 모두 그대로 됨)
- TiDB는 30분 넘은 연결, 340초 쉰 연결을 끊어서 연결 풀(HikariCP)을 맞춤: `max-lifetime` 5분, `idle-timeout` 4분, `keepalive-time` 2분, `minimum-idle` 1, `maximum-pool-size` 5
- 접속 정보는 `.env`(`DB_URL`에 `sslMode=VERIFY_IDENTITY`)

### 회원 탈퇴 `DELETE /api/me` (204)
- 지움: 이동 조건, 저장 장소, 저장 경로, 최근 경로, 회원
- 제보: 이동장벽·확인된 경사의 근거가 된 제보는 `member_id`·사진을 지우고 남김. 그 밖의 제보(접수·확인 중·반영 안 함)는 지움
- 이 회원이 관리자로 처리한 제보는 `handler_id`만 비움
- 사진 파일은 DB 변경이 커밋된 뒤에 지움 (중간에 실패해도 사진만 사라지는 일 없게)
- 탈퇴한 회원의 토큰: 모든 회원 API가 `401 LOGIN_REQUIRED`. 저장·제보 처리·이동 조건 읽기 전에 회원이 있는지 먼저 확인해서 남은 토큰으로 새 데이터가 생기지 않음
- 같은 구글 계정으로 다시 오면 처음 온 사람처럼 약관부터
- DB: `report.member_id`를 비울 수 있게 바꿈 → `db/migration/V3__member_withdrawal.sql` (TiDB에도 반영함)

### 관리자 제보 목록에 제보자 이름
- `GET /api/admin/reports`, `PATCH /api/admin/reports/{id}` 응답에 `reporterName`, `reporterEmail`, `handlerName` 추가 (탈퇴한 사람은 `null`)

### 확인한 것
- 테스트 31개 통과 (탈퇴 흐름 2개 추가: 데이터·사진 지움, 반영된 제보만 이름 없이 남음, 남은 토큰 401, 처리한 관리자 탈퇴)
- 실제 TiDB에서 개발용 로그인 → 장소·조건·제보 저장 → 탈퇴 → 남은 토큰 401, 모든 테이블이 비워진 것 확인

## 13. 4단계 작업 (2026-12-06 ~ 12-07) — 실제 데이터·운영 정책·배포

### 경사·이동장벽 데이터
- 고도를 국토지리정보원 공개DEM(서버의 `.img` 파일)으로 계산. 교량·터널·고가·육교·지하보도 구간은 땅 높이 대신 앞뒤를 곧게 이어 계산 (자세한 내용: [`elevation-precision-plan.md`](elevation-precision-plan.md))
- OpenStreetMap 계단·엘리베이터·턱 가져오기 (`POST /api/admin/barriers/import-osm`, 관리자 화면 버튼). 계단은 선으로 저장해 경로와 나란할 때만 "경로 위"로 판단
- Overpass 서버가 붐비면(502) 다음 서버로: overpass-api.de → maps.mail.ru → overpass.private.coffee (`gilchingu.osm.overpass-urls`)
- 이름 없는 장벽은 "이름 없는 계단/엘리베이터/턱". 다시 가져온 결과: 계단 123개, 엘리베이터 17개

### 지원 지역
- 사각형 대신 OSM 안양시 행정 경계(relation 2409161, `resources/geo/anyang-boundary.geojson`, ODbL) 안에 있는지로 판단. 경계에서 50m 여유
- 군포는 빠지고 석수동은 들어가는 것 확인. 경계 파일이 없으면 예전 사각형으로

### 운영 정책 맞추기
- **카카오 검색 결과는 DB에 저장하지 않음** (카카오 운영정책: 장소 ID·URL만). 저장 장소·저장 경로·최근 경로는 행안부 도로명주소·건물명(`bdNm`)·출입구 좌표로 바꿔 저장, 행안부에서 못 찾으면 좌표만
- 장소 검색은 정확도순 (위치는 거리 표시용). 결과는 안양시 경계 안만
- **Open-Meteo 끔** (무료는 비상업용만, `OPEN_METEO_FALLBACK=false`). 공개DEM 밖이면 `503 ELEVATION_UNAVAILABLE`
- 출처 표시: 화면 아래·지도 위에 TMAP·카카오·행정안전부·국토지리정보원·© OpenStreetMap 기여자

### 배포 (2026-12-07)
| 구분 | 내용 |
|---|---|
| 화면 | Vercel `https://gilchingu.vercel.app` |
| 백엔드 | Oracle Cloud Always Free, 도쿄, `VM.Standard.E2.1.Micro`(1GB, A1 은 자리 없음), Ubuntu 22.04 |
| HTTPS | Caddy 가 Let's Encrypt 인증서 자동 발급·갱신, `https://gilchingu.duckdns.org` → `127.0.0.1:8080` |
| 실행 | systemd `gilchingu` (재부팅해도 켜짐), 자바 최대 메모리 478MB + 스왑 2GB, 켜지는 데 약 50초 |
| 설정 | `/etc/gilchingu/env` (권한 640, git 에 없음), 공개DEM `/opt/gilchingu/data/dem` |
| 배포 | 내 PC 에서 `bash deploy/deploy.sh ubuntu@161.33.167.77 <키>` |

### 확인한 것
- 테스트 58개 통과
- 운영 서버: TiDB 연결, 공개DEM 읽기, `https://gilchingu.duckdns.org/api/slope-levels` 200, `gilchingu.vercel.app` 에서 부르는 CORS 허용
- 운영 사이트에서 장소 검색("안양시청"), 경로 API(평촌역 → 안양시청, 경로 4개)
- Google 동의 화면 프로덕션 게시, 서버·프론트·Vercel 배포본의 Google 클라이언트 ID 일치

### 알게 된 것
- 출발지와 도착지가 거의 같으면 T맵이 거절해 `502 ROUTE_SEARCH_FAILED` ("경로를 찾지 못했어요"). 위치 권한이 없으면 현재 위치가 안양시청 좌표라, 도착지를 안양시청으로 고르면 생김
- Google OAuth 승인된 원본에 로컬이 `https://localhost:3000` 으로 들어가 있음 → `http://localhost:3000` 으로 고쳐야 로컬 로그인 가능

### 남은 일
README 의 [진행 상황](../README.md#진행-상황-2026-12-07) 참고.
