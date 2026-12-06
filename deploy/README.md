# 백엔드 배포 (Oracle Cloud 무료 서버)

구성: 화면 `https://gilchingu.vercel.app` (Vercel) → 백엔드 `https://<이름>.duckdns.org` (Oracle 무료 서버, Caddy 가 HTTPS) → TiDB (도쿄)

| 파일 | 하는 일 |
|---|---|
| `setup-server.sh` | 서버 첫 설정: 자바 17·Caddy 설치, 스왑, 폴더, systemd 서비스, 방화벽 80·443, HTTPS |
| `gilchingu.service` | 백엔드 자동 실행 (재부팅해도 켜짐). 키는 `/etc/gilchingu/env` 에서 읽음 |
| `Caddyfile` | `https://<이름>.duckdns.org` → `127.0.0.1:8080`, 인증서 자동 |
| `env.example` | 운영 설정 틀. 서버의 `/etc/gilchingu/env` 로 복사됨 (실제 값은 서버에서만) |
| `deploy.sh` | 내 PC 에서 빌드 → 서버에 올리고 다시 시작 |

## 1. Oracle 콘솔에서 서버 만들기

1. **Compute → Instances → Create instance**
   - Image: **Canonical Ubuntu 22.04** (또는 24.04)
   - Shape: **Ampere `VM.Standard.A1.Flex`** (Always Free). 자리가 없으면("Out of capacity for shape … AD-1", 도쿄는 AD 가 1개라 흔함)
     **Change shape → "Specialty and previous generation" → `VM.Standard.E2.1.Micro`** (1GB, Always Free. AMD 목록에는 없음)
   - Networking: 새 VCN·**새 공용 서브넷**. 이 화면에서 VCN 을 새로 만들면 "공용 IPv4 자동 할당" 스위치가 꺼진 채 잠겨 있을 수 있다 → 만든 뒤 4번에서 붙인다
   - SSH keys: **Generate a key pair for me → 비밀키(Private key) 저장**. 이 화면에서만 받을 수 있다
2. **보안 목록(Security List)에 80·443 열기**
   Networking → Virtual cloud networks → (VCN) → Subnet → Security list → **Add Ingress Rules**
   - Source CIDR `0.0.0.0/0`, TCP, Destination port `80,443`
3. 인스턴스 화면의 **Public IP** 를 적어 둔다.
4. Public IP 가 비어 있으면: 인스턴스 → **Networking → Attached VNICs → (VNIC) → IP administration → 사설 IP 줄 ⋯ → Edit → Ephemeral public IP**

지금 운영 서버: `ubuntu@161.33.167.77`, 키는 `~/.ssh/oracle.key/ssh-key-2026-12-06.key` (내 PC 에만 있음, 잃어버리면 접속 불가)

## 2. 무료 주소 (DuckDNS)

1. https://www.duckdns.org 에 로그인(깃허브 등) → 처음이면 reCaptcha 를 풀어야 domains 칸이 나온다 → 원하는 이름(예: `gilchingu`) 추가
2. **current ip** 칸에 Oracle 공개 IP 를 넣고 update ip
   (Oracle 공개 IP 는 인스턴스를 지우지 않는 한 그대로라 자동 갱신은 없어도 된다)

## 3. 서버 설정 + 첫 배포 (내 PC, Git Bash)

```bash
cd backend
# SSH 키 권한 (처음 한 번)
chmod 600 ~/.ssh/oracle.key
# 첫 설정 + 공개DEM 올리기 + 백엔드 올리기
bash deploy/deploy.sh ubuntu@<공개IP> ~/.ssh/oracle.key --setup <duckdns이름> --dem
```

이때는 설정 파일이 비어 있어서 마지막 "켜질 때까지 기다리기"가 실패하는 게 정상이다 (`'url' attribute is not specified`).

설정이 끝나면 서버의 설정 파일을 채운다. `JWT_SECRET` 은 서버에서 `openssl rand -base64 48` 로 만들고,
DB·카카오·T맵·행안부·Google 값은 내 PC `.env` 와 같다 (`FRONTEND_ORIGIN`·`DEV_LOGIN` 은 운영값 그대로).
nano 를 열어 둔 채 다른 곳에서 파일을 바꾸면 저장이 안 되니, 한 번에 하나만 고친다.

```bash
ssh -i ~/.ssh/oracle.key ubuntu@<공개IP>
sudo nano /etc/gilchingu/env      # DB·키·JWT_SECRET(openssl rand -base64 48)·ADMIN_EMAILS
sudo systemctl restart gilchingu
curl -s https://<이름>.duckdns.org/api/slope-levels
```

## 4. 다음부터 배포

```bash
bash deploy/deploy.sh ubuntu@<공개IP> ~/.ssh/oracle.key
```

## 5. 주소 등록 (백엔드 주소가 생긴 뒤)

- Vercel 환경 변수: `NEXT_PUBLIC_API_BASE_URL=https://<이름>.duckdns.org`, `NEXT_PUBLIC_USE_MOCK=false`, `NEXT_PUBLIC_GOOGLE_CLIENT_ID` → Redeploy
- 구글 OAuth 클라이언트: 승인된 JavaScript 원본에 `https://gilchingu.vercel.app` (로컬 개발은 `http://localhost:3000`)
- 구글 동의 화면 게시: **Google 인증 플랫폼 → 브랜딩**에 홈페이지 `https://gilchingu.vercel.app`, 개인정보처리방침 `…/terms/privacy`, 서비스 약관 `…/terms/service` 를 넣어야 **대상 → 앱 게시** 버튼이 켜진다. 로고는 올리지 않는다(올리면 Google 심사)
- 행안부: 운영용 승인키 신청 (시스템 URL: 백엔드 주소)
- TiDB: 접속 허용(IP Access List)을 쓰고 있다면 Oracle 공개 IP 추가

## 문제가 생기면

```bash
sudo journalctl -u gilchingu -n 100     # 백엔드 로그
sudo journalctl -u caddy -n 50          # HTTPS·인증서 로그
sudo systemctl status gilchingu caddy
```

- `https://` 가 안 열림: 보안 목록 80·443, DuckDNS IP, `sudo journalctl -u caddy` 확인
- 메모리 부족으로 꺼짐(1GB 서버): `free -h` 로 스왑 확인
