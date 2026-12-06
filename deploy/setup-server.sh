#!/usr/bin/env bash
# 길친구 백엔드 서버 첫 설정 (Oracle Cloud Ubuntu 22.04/24.04, ARM·AMD 모두)
#
# 서버에서 한 번만 실행:  sudo bash setup-server.sh <duckdns-이름>
#   예) sudo bash setup-server.sh gilchingu   →  https://gilchingu.duckdns.org
#
# 하는 일
#   1. 자바 17, Caddy(HTTPS 자동) 설치
#   2. 메모리가 2GB 보다 작으면 스왑 2GB 추가 (작은 무료 서버에서 자바가 죽지 않게)
#   3. 폴더 만들기: /opt/gilchingu/{app,data/dem,uploads}, 설정 파일 /etc/gilchingu/env
#   4. systemd 서비스 등록 (재부팅해도 자동 실행)
#   5. 서버 방화벽(iptables)에서 80·443 열기 (Oracle Ubuntu 이미지는 기본으로 막혀 있음)
#   6. Caddy 설정: https://<이름>.duckdns.org → 백엔드(127.0.0.1:8080)
#
# 키·비밀번호는 이 스크립트에 넣지 않는다. 끝난 뒤 /etc/gilchingu/env 를 직접 채운다.
set -euo pipefail

NAME="${1:-}"
if [[ -z "$NAME" ]]; then
  echo "사용법: sudo bash setup-server.sh <duckdns-이름>" >&2
  exit 1
fi
if [[ $EUID -ne 0 ]]; then
  echo "sudo 로 실행해 주세요." >&2
  exit 1
fi
DOMAIN="${NAME}.duckdns.org"

echo "== 1. 패키지 설치"
apt-get update -y
apt-get install -y openjdk-17-jre-headless curl debian-keyring debian-archive-keyring apt-transport-https \
  iptables-persistent
if ! command -v caddy >/dev/null; then
  curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/gpg.key' | gpg --dearmor -o /usr/share/keyrings/caddy-stable-archive-keyring.gpg
  curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/debian.deb.txt' > /etc/apt/sources.list.d/caddy-stable.list
  apt-get update -y
  apt-get install -y caddy
fi

echo "== 2. 스왑 (메모리 2GB 미만일 때)"
MEM_MB=$(awk '/MemTotal/ {print int($2/1024)}' /proc/meminfo)
if (( MEM_MB < 2000 )) && ! swapon --show | grep -q /swapfile; then
  fallocate -l 2G /swapfile
  chmod 600 /swapfile
  mkswap /swapfile
  swapon /swapfile
  echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi

echo "== 3. 사용자·폴더"
id gilchingu >/dev/null 2>&1 || useradd --system --home /opt/gilchingu --shell /usr/sbin/nologin gilchingu
mkdir -p /opt/gilchingu/app /opt/gilchingu/data/dem /opt/gilchingu/uploads /etc/gilchingu
chown -R gilchingu:gilchingu /opt/gilchingu
if [[ ! -f /etc/gilchingu/env ]]; then
  cp "$(dirname "$0")/env.example" /etc/gilchingu/env
fi
chown root:gilchingu /etc/gilchingu/env
chmod 640 /etc/gilchingu/env

echo "== 4. systemd 서비스"
# 메모리에 맞춰 자바 최대 메모리 정하기 (전체의 절반, 최대 2GB)
HEAP_MB=$(( MEM_MB / 2 )); (( HEAP_MB > 2048 )) && HEAP_MB=2048; (( HEAP_MB < 384 )) && HEAP_MB=384
sed "s/__HEAP_MB__/${HEAP_MB}/" "$(dirname "$0")/gilchingu.service" > /etc/systemd/system/gilchingu.service
systemctl daemon-reload
systemctl enable gilchingu

echo "== 5. 방화벽 80·443"
for port in 80 443; do
  iptables -C INPUT -p tcp --dport "$port" -j ACCEPT 2>/dev/null || iptables -I INPUT -p tcp --dport "$port" -j ACCEPT
done
netfilter-persistent save

echo "== 6. Caddy (HTTPS)"
sed "s/__DOMAIN__/${DOMAIN}/" "$(dirname "$0")/Caddyfile" > /etc/caddy/Caddyfile
systemctl enable caddy
systemctl reload caddy || systemctl restart caddy

echo
echo "끝났어요. 다음 순서:"
echo "  1) sudo nano /etc/gilchingu/env  → 키·비밀번호 채우기"
echo "  2) 공개DEM 파일을 /opt/gilchingu/data/dem/ 에 올리기"
echo "  3) 내 PC 에서 deploy/deploy.sh 로 백엔드 올리기"
echo "  4) https://${DOMAIN}/api/slope-levels 로 확인 (자바 메모리 ${HEAP_MB}MB)"
