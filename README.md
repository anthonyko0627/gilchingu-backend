# 길친구 백엔드 (교통약자 맞춤형 경로 안내)

경사와 계단을 피해서, 내 조건에 맞는 길을 찾아주는 서비스의 서버예요. MVP 지원 지역은 경기도 안양시예요.

- 프론트엔드 저장소: [gilchingu-frontend](https://github.com/anthonyko0627/gilchingu-frontend)

## 운영 중인 주소 (2026-12-07)

| 구분 | 주소 | 어디서 |
|---|---|---|
| 화면 | https://gilchingu.vercel.app | Vercel (Hobby, 무료) |
| 백엔드 | https://gilchingu.duckdns.org | Oracle Cloud 무료 서버 (도쿄, `VM.Standard.E2.1.Micro`, Ubuntu 22.04) + Caddy(HTTPS 자동) + DuckDNS(무료 주소) |
| DB | TiDB Cloud Starter (도쿄) | 무료, 지출 한도 $0 |

비상업용(광고·유료 기능 없음)으로 운영해요. 서버 설정·배포 방법은 [`deploy/README.md`](deploy/README.md).

| 역할 | 사용하는 것 |
|---|---|
| 서버 | Spring Boot 3 (Java 17), Spring Data JPA, Spring Security |
| DB | MySQL 8 (`db/schema.sql`, `db/seed.sql`) |
| 로그인 | Google 로그인 (구글 ID 토큰 확인 → 우리 서버 토큰(JWT) 발급) |
| 장소 검색 | 카카오 로컬 API (실시간 호출, 저장하지 않음) |
| 도보 경로 | T맵 보행자 경로 API |
| 경사 계산 | 국토지리정보원 공개DEM(서버에 둔 파일)으로 경로 위 25m마다 고도를 재고 앞뒤 90m 평균으로 계산 + 실측·제보로 확인된 경사 |
| 저장용 주소·좌표 | 행정안전부 도로명주소 검색 API + 좌표제공 API (UTM-K → WGS84 변환) |

## 폴더 구조

```
├── db/
│   ├── schema.sql      MySQL 테이블 (새로 만들 때)
│   ├── seed.sql        경사 5단계 기준 데이터
│   └── migration/      이미 만든 DB를 새 버전으로 올리는 SQL
├── docs/               작업 기록
├── src/                서버 코드 (com.gilchingu)
├── build.gradle
└── .env.example        키·비밀번호 예시
```

## 실행하기

### 1. DB 만들기

MySQL 8이 필요해요.

```bash
mysql -u root -p < db/schema.sql
mysql -u root -p < db/seed.sql
```

이미 만든 DB는 `db/migration/`의 SQL을 차례로 실행해서 올려요.

```bash
mysql -u root -p < db/migration/V2__login_saved_report.sql   # v1 → v2
mysql -u root -p < db/migration/V3__member_withdrawal.sql    # v2 → v3 (회원 탈퇴)
mysql -u root -p < db/migration/V4__barrier_line.sql          # v3 → v4 (계단을 선으로 저장)
```

테스트 배포 DB는 TiDB Cloud Starter(무료, 도쿄)를 써요. 접속 정보는 `.env`의 `DB_URL`·`DB_USERNAME`·`DB_PASSWORD`에 넣어요. 연결 풀은 TiDB가 오래된 연결을 끊는 것에 맞춰 `application.yml`에 설정해 뒀어요.

### 2. 서버 실행

JDK 17 이상이 필요해요.

1. `.env.example`을 복사해서 `.env`로 이름을 바꾸고 값을 채워요. (`.env`는 git에 올라가지 않아요)
2. 실행해요.

```bash
./gradlew bootRun        # Windows: gradlew.bat bootRun
./gradlew test           # 테스트 (MySQL 없이 메모리 DB로 돌아가요)
```

IntelliJ에서는 이 폴더를 열고 `GilchinguApplication`을 실행해도 돼요.

### 고도 데이터 (공개DEM)

경사는 국토지리정보원 **공개DEM**(90m 격자, 고도는 소수점까지 있는 실수)으로 계산해요. 원본 파일은 git에 올리지 않으니 직접 받아서 넣어요.

1. [국토정보플랫폼](https://map.ngii.go.kr)에 로그인 → 국토정보맵 → 간편지도 검색 → **간편선택 → DEM** → 행정구역(경기도 / 안양시 만안구 또는 동안구) → `2025 안양` 체크 → 다운로드 (처음이면 대용량 전송 프로그램 설치)
2. 받은 zip 안의 `37612.img`를 `data/dem/`에 넣어요. 다른 폴더를 쓰려면 `.env`에 `DEM_DIR=폴더`
3. 서버를 켜면 로그에 `공개DEM 37612.img 을 읽었어요: 254x316 칸, 90.0m 격자`가 나와요. 파일이 없으면 경사를 계산하지 못해요 (개발 중에는 `OPEN_METEO_FALLBACK=true` 로 Open-Meteo 를 쓸 수 있어요).

화면에는 출처 "고도 데이터: 국토지리정보원"을 표시해요.

1:5,000 지도로 만든 10m 격자(`.asc`)도 같은 폴더에 넣으면 읽어요. 안양시 안은 촘촘한 격자를, 밖은 90m를 써요. 만드는 법과 **서버에 올리기 전에 확인할 것**은 `docs/elevation-precision-plan.md`를 봐요.

### 지원 지역 경계

안양시 실제 행정 경계(`src/main/resources/geo/anyang-boundary.geojson`, © OpenStreetMap 기여자, ODbL)로 경로·제보·장소 검색·장벽 가져오기의 지역을 판단해요. 경계 바깥 50m(`gilchingu.service-area.edge-margin-m`)까지는 안으로 봐요. 파일을 못 읽으면 `application.yml`의 사각형으로 판단해요.

### 계단·엘리베이터 데이터 (OpenStreetMap)

관리자가 `POST /api/admin/barriers/import-osm` 을 부르면 안양 범위의 계단(선)·엘리베이터·높은 턱을 가져와 이동장벽(`source: OSM`)으로 넣어요.

- 계단은 시작·끝 좌표까지 저장해서, **양 끝이 모두 경로 가까이 있고 경로와 나란할 때만** 경로 위 계단으로 세요. 다리·둑길에서 옆으로 내려가는 계단은 세지 않아요.
- 다시 가져오면 OSM 장벽은 새 값으로 바뀌어요. 관리자가 고친 내용은 사라지니, 틀린 곳은 OpenStreetMap 에서 고쳐요.
- OSM 에는 이름 없는 곳이 많아서, 엘리베이터와 계단에는 주변 시설로 이름을 붙여요 (예: "자유공원 계단", "명학로 근처 계단"). 실제 이름이 아니라 어디쯤인지 알려 주는 말이에요.
- **출처 표시 의무(ODbL)**: 지도나 장벽 정보를 보여 주는 화면에 "© OpenStreetMap 기여자"를 표시해요.

### 키·설정 받는 곳 (`.env`)

| 이름 | 받는 곳 | 없으면 |
|---|---|---|
| `KAKAO_REST_API_KEY` | 카카오 디벨로퍼스 > 내 애플리케이션 > 앱 키 > REST API 키 | 장소 검색이 `KAKAO_KEY_MISSING` |
| `TMAP_APP_KEY` | SK open API(openapi.sk.com) > 앱 만들기 > TMAP 사용 신청 | 경로 검색이 `TMAP_KEY_MISSING` |
| `GOOGLE_CLIENT_ID` | 구글 클라우드 콘솔 > API 및 서비스 > 사용자 인증 정보 > OAuth 클라이언트 ID (웹). 승인된 자바스크립트 원본에 프론트 주소 등록 | 구글 로그인이 `GOOGLE_CLIENT_ID_MISSING` |
| `JWT_SECRET` | 32자 이상 아무 문자열 (직접 만들기) | 켤 때마다 임시 키 → 서버를 다시 켜면 모두 다시 로그인 |
| `ADMIN_EMAILS` | 관리자 이메일 (쉼표로 구분) | 관리자 없음 |
| `JUSO_SEARCH_KEY`, `JUSO_COORD_KEY` | business.juso.go.kr > API 신청 > 도로명주소 검색 API, 좌표제공 검색 API (키 2개). 개발용은 약 90일, 운영은 서버 주소로 운영용 신청 | 저장 장소·경로에 카카오 검색 결과를 그대로 저장 (**운영에서는 안 됨**, 아래 참고) |
| `DEM_DIR` | 공개DEM(.img) 폴더 (기본 `data/dem`) | 경사 계산 불가 (`ELEVATION_UNAVAILABLE`) |
| `OPEN_METEO_FALLBACK` | `true`면 공개DEM 이 없는 곳을 Open-Meteo 로 채워요. 무료는 비상업용만이라 **개발 PC에서만** | 꺼짐 |
| `DEV_LOGIN` | `true`면 구글 없이 로그인하는 `POST /api/auth/dev-login`을 열어요. **개발 PC에서만** | 꺼짐 |

### 배포할 때 꼭 확인

실제 배포 순서는 [`deploy/README.md`](deploy/README.md) 에 있어요.

- **카카오 검색 결과는 DB 에 저장하면 안 돼요** (카카오 운영정책: 장소 ID·URL 만 저장 가능). 저장 장소·저장 경로·최근 경로는 행안부 도로명주소·출입구 좌표·건물명으로 바꿔 저장해요. 그래서 운영에는 `JUSO_*` 키가 꼭 있어야 해요. 행안부에서 못 찾은 곳은 이름·주소 없이 좌표만 남겨요.
- **공개DEM 파일을 서버에 넣어요.** `data/` 는 git 에 없어요. `OPEN_METEO_FALLBACK` 은 끈 채로 둬요.
- **출처 표시**: 화면 아래와 지도 위에 TMAP·카카오·행정안전부·국토지리정보원·© OpenStreetMap 기여자(ODbL)를 표시해요.
- **사용량**: 경로 검색 1번에 TMAP 을 2~3번 불러요 (무료 1,000건/일 → 하루 약 330~500번 검색). 카카오 무료 쿼터는 계정의 첫 번째 카카오맵 앱에만 있어요.
- `FRONTEND_ORIGIN` 은 배포 주소로, `DEV_LOGIN` 은 false, `JWT_SECRET`·`ADMIN_EMAILS` 는 꼭 채워요. 카카오 JavaScript SDK 도메인과 구글 OAuth 승인된 원본에 배포 주소를 추가하고, 구글 동의 화면은 "프로덕션"으로 게시해요.

## API

로그인이 필요한 API는 `Authorization: Bearer {accessToken}` 헤더를 보내요. 오류는 모두 `{ "code": "...", "message": "..." }` 모양이에요.

### 누구나

| 방법 | 주소 | 설명 |
|---|---|---|
| POST | `/api/auth/google` | 구글 로그인. `{ idToken, agreeTerms }` → 처음이면 `signupRequired: true` (약관 동의 후 `agreeTerms: true`로 다시) |
| GET | `/api/slope-levels` | 경사 5단계 기준표 |
| GET | `/api/places/search?query=평촌&lat=&lng=` | 장소 검색 (안양시 범위) |
| POST | `/api/routes` | 이동 조건에 맞는 경로 검색. 로그인했고 `condition`을 안 보내면 저장한 조건을 써요 |
| GET | `/api/barriers?type=&lat=&lng=&radiusM=` | 이동장벽 목록 (계단·단차·엘리베이터·공사) |

### 로그인한 회원

| 방법 | 주소 | 설명 |
|---|---|---|
| GET | `/api/me` | 내 정보 + 설정 + 이동 조건 |
| DELETE | `/api/me` | 회원 탈퇴 (204). 이동 조건·저장 장소·경로·최근 경로와 반영 안 된 제보는 지우고, 반영된 제보는 누가 보냈는지·사진을 지운 뒤 남겨요 |
| PATCH | `/api/me/settings` | `{ fontSize: NORMAL/LARGE/XLARGE, notify, mobility }` (보낸 값만 바뀜) |
| GET · PUT | `/api/me/condition` | 이동 조건 `{ maxSlopeLevel, avoidStairs, avoidCurb, preferElevator }` |
| GET · POST | `/api/me/places` | 저장 장소. 주소·좌표는 행안부 값으로 바꿔 저장, 같은 도로명주소는 `DUPLICATE_PLACE` |
| PATCH · DELETE | `/api/me/places/{id}` | 별칭 바꾸기 `{ alias }` · 삭제 |
| GET · POST | `/api/me/routes` | 저장 경로 (경로 선은 저장하지 않고 불러올 때 다시 검색) |
| PATCH · DELETE | `/api/me/routes/{id}` | 이름 바꾸기 `{ name }` · 삭제 |
| GET · POST · DELETE | `/api/me/recent-routes` | 최근 경로 (20개까지, 같은 출발·도착은 맨 위로) · 전체 지우기 |
| DELETE | `/api/me/recent-routes/{id}` | 최근 경로 한 개 지우기 |
| POST | `/api/me/import` | 로그인 전 이 기기(localStorage)에 쌓은 조건·설정·장소·경로·최근 경로를 계정으로 옮기기 |
| POST | `/api/reports` | 불편 구간 제보. JSON, 또는 사진이 있으면 form-data(`report` JSON + `photo`, 10MB까지) |
| GET | `/api/me/reports` | 내 제보와 처리 상태 |
| GET | `/api/reports/{id}/photo` | 제보 사진 (제보한 사람·관리자만) |

### 관리자 (`ADMIN_EMAILS`)

| 방법 | 주소 | 설명 |
|---|---|---|
| GET | `/api/admin/reports?status=` | 제보 목록 (상태를 주면 오래된 순). 한 건: `{ report, memberId, reporterName, reporterEmail, handlerId, handlerName, barrierId, verifiedSlopeId }` (탈퇴한 제보자는 `null`) |
| PATCH | `/api/admin/reports/{id}` | 처리 `{ status: CHECKING/APPLIED/REJECTED, memo, barrier, slopePercent }`. 반영하면 이동장벽 또는 확인된 경사로 등록 |
| POST · PATCH · DELETE | `/api/admin/barriers`, `/api/admin/barriers/{id}` | 이동장벽 등록 · 고치기(이용 가능 여부 등) · 삭제 |
| POST | `/api/admin/barriers/import?replace=` | 공공데이터 CSV 올리기 (form-data `file`) |
| POST | `/api/admin/barriers/import-osm` | OpenStreetMap 에서 안양 범위의 계단·엘리베이터·턱 가져오기. 결과 `{ stairs, elevators, curbs, deletedBefore }`. 전에 가져온 OSM 장벽만 새로 바뀜. 공용 서버가 붐비면 502 `OSM_FETCH_FAILED` (잠시 뒤 다시) |
| GET · POST · DELETE | `/api/admin/verified-slopes` | 현장에서 잰 경사 |

육교의 승강기·경사로 유무는 `src/main/resources/geo/anyang-footbridges.csv`(안양시 육교정보, 공공데이터포털 15025444)에서 읽어요. 반기마다 새 파일이 나오면 이 파일만 바꿔요.
OpenStreetMap 에 없는 육교 엘리베이터 6곳은 `db/anyang-footbridge-elevators.csv` 를 관리자 CSV 올리기(`/api/admin/barriers/import`)로 넣어요.

공공데이터 CSV 첫 줄은 `type,place_name,latitude,longitude,detail,available` 이에요. 자세한 내용은 작업 기록 11장을 봐요.

### 경로 검색 응답에서 알아둘 것

- 조건에 맞는 길이 하나도 없으면 오류가 아니라 `noMatchingRoute: true`예요.
- `routes[].stairsCount`, `curbCount`, `barriers`(경로 위 장벽), `warnings`(예: "단차(턱) 1곳 포함")를 보내요.
- `sections[].estimated`가 `false`면 실측·제보로 확인된 경사가 들어간 구간이에요.
- `sections[].level`은 앞뒤 90m 평균 경사로 정해요(`gilchingu.elevation.slope-window-m`). 고도 자료가 90m 격자라, 더 짧게 재면 언덕 옆 평지가 급경사로 나와요.
- `sections[].caution`이 `true`면 평균은 내 조건에 맞지만 25m로 재면 조건보다 가파른 구간이에요. 화면에서 "짧은 급경사가 있을 수 있어요"로 알려요.

| code | 뜻 |
|---|---|
| `OUT_OF_SERVICE_AREA` | 안양시 밖 (실제 행정 경계 기준, 경계 바깥 50m까지는 안으로 봐요) |
| `TOO_CLOSE` | 출발지와 도착지가 직선 20m 안 (T맵을 부르지 않음) |
| `ROUTE_NOT_FOUND` | 갈 수 있는 길이 없음 |
| `LOGIN_REQUIRED` / `FORBIDDEN` | 로그인 필요 / 권한 없음 |
| `TMAP_KEY_MISSING`, `KAKAO_KEY_MISSING`, `GOOGLE_CLIENT_ID_MISSING` | 키를 아직 안 넣음 |

## 명세서와 달라진 점

- 회원: 아이디·비밀번호 대신 `google_sub`(구글 계정 고유 번호). 이동 방식(`mobility`)과 약관 동의 일시(`terms_agreed_at`)를 더했어요.
- 글자 크기: `SMALL / NORMAL / LARGE` → 화면과 같은 `NORMAL / LARGE / XLARGE`.
- 제보: 장소명(`place_name`), 처리 메모(`admin_memo`)를 더했어요. 회원이 탈퇴하면 반영된 제보만 남기 때문에 `member_id`는 비울 수 있어요(V3).
- 저장장소·최근경로·저장경로: 검색 결과 이름(`place_name`, `origin_name`, `destination_name`)을 더했어요.
- 새 테이블 `verified_slope`: 실측·제보로 확인한 경사. 경로 구간의 `estimated: false` 근거예요.
- 경사 5단계 수치(`db/seed.sql`)는 디자인 시안 기준 초안이에요. 팀에서 확정하면 이 파일만 바꾸면 돼요.

## 진행 상황 (2026-12-17)

**끝난 것**
- [x] 길 찾기·장소 검색·로그인·저장·제보·관리자 API, 회원 탈퇴
- [x] 경사: 공개DEM 고도, 교량·터널·육교 구간 보정, 확인된 경사
- [x] 지원 지역을 안양시 실제 행정 경계로 판단
- [x] OpenStreetMap 계단·엘리베이터·턱 가져오기 (관리자 버튼, Overpass 서버 3곳 차례로)
- [x] 운영 정책 맞추기: 카카오 검색 결과 DB 저장 안 함, Open-Meteo 끔, 출처 표시
- [x] 실제 키로 확인: T맵 경로, 카카오 검색 (운영 서버에서)
- [x] 배포: Oracle 무료 서버 + HTTPS, Vercel 연결, Google 동의 화면 프로덕션 게시
- [x] 행안부 키로 저장 흐름 확인: 검색·좌표제공 API 모두 **운영용** 승인키(시스템 URL `https://gilchingu.duckdns.org`)를 내 PC `.env` 와 서버 `/etc/gilchingu/env` 에 넣음. 내 PC와 운영 사이트에서 장소 저장 → 행안부 건물명·도로명주소로 바뀌는 것 확인 (예: 카카오 "평촌역 4호선" → "평촌역", "경기도 안양시 동안구 부림로 지하123 (관양동)")
- [x] 운영 사이트에서 실제 Google 로그인 → 가입 → 관리자 배지·`/admin` 확인 (`ADMIN_EMAILS` 1명)
- [x] 기기 위치(GPS) 안 쓰기: 출발지는 검색·저장한 장소에서 고르기, 제보도 검색으로만 (프론트엔드 #23)
- [x] 정식 개인정보처리방침 `/terms/privacy` (2026-12-17 시행), 가입 동의 정리: 만 14세 이상·서비스 이용약관·개인정보 수집·이용(필수), 알림(선택). 위치기반서비스 약관 삭제 (프론트엔드 #30)
- [x] 가입할 때 고른 알림 수신 동의로 회원 만들기 (#2, 운영 배포 완료)
- [x] 안양시 육교정보 27곳 반영, 엘리베이터 이름 보강 (#5)
- [x] 운영 DB 의 행안부 확인용 테스트 계정, 예전 "현재 위치" 최근 경로·저장 경로 삭제 (2026-12-17)
- [x] 출발지·도착지가 거의 같을 때 "너무 가까워요" 안내 (#4, 운영 배포 완료)

**남은 일**
- [ ] 새 Google 계정으로 알림을 끈 채 가입 → 마이페이지에서 알림이 꺼져 있는지 확인 (#2 실제 확인)
- [ ] 언덕길 경사 현장 실측 (#6 의 지점 목록), 육교 경사로의 경사도 실측
- [ ] 모바일 화면 점검
- [ ] 사용량 확인: 카카오 쿼터, T맵 하루 1,000건, T맵 상업 이용 조건
- [ ] 제보 사진 저장소 (지금은 서버 폴더 `/opt/gilchingu/uploads`, 백업 없음)
- [ ] 무료 Ampere(A1) 자리가 나면 더 큰 서버로 옮기기 (지금 1GB, 켜지는 데 약 50초)
- [ ] 나중에: 자체 도메인
- [ ] 화면 작은 정리
  - 관리자 메뉴로 가는 링크 (지금은 `/admin` 주소를 직접 입력)
  - 출발지만 정했을 때도 안내 문구 보여주기
  - 예전 최근 경로의 "현재 위치 → …" 표시
  - 저장한 장소를 고르면 칸에 별칭 대신 장소 이름이 보임
  - 프론트엔드 `docs/web-ui-guide.md` 의 "위치 권한 꺼짐" 화면, "약관 전문 화면은 아직 없음" 같은 옛 문구
  - `TERMS_VERSION.label` 안 쓰임, `signup-page.jsx` 주석의 "필수 3개"
- [ ] 처리방침 내용이 바뀌면 시행일·변경 이력 고치기 (Vercel 이 남기는 기록 범위, 카카오 지도·Google 로그인의 제3자 쿠키는 아직 확인 안 함)

자세한 내용은 [`docs/mvp-work-log.md`](docs/mvp-work-log.md)에 있어요.
