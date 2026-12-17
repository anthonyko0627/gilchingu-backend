#!/usr/bin/env bash
# 내 PC(Git Bash) 에서 실행: 백엔드를 빌드해서 서버에 올리고 다시 시작한다.
#
#   bash deploy/deploy.sh <서버주소> [ssh키파일]
#   예) bash deploy/deploy.sh ubuntu@123.45.67.89 ~/.ssh/oracle.key
#
# 처음 한 번은 --setup 을 붙이면 설정 파일도 올리고 setup-server.sh 를 실행한다.
#   bash deploy/deploy.sh ubuntu@123.45.67.89 ~/.ssh/oracle.key --setup gilchingu
# 공개DEM 도 같이 올리려면 --dem (data/dem/*.img)
#   1:5,000 지도로 만든 .asc 는 일부러 올리지 않는다 (국외 반출 확인 전. docs/elevation-precision-plan.md)
set -euo pipefail
cd "$(dirname "$0")/.."

HOST="${1:?서버주소(ubuntu@IP)를 넣어 주세요}"
shift
KEY=""
if [[ $# -gt 0 && "$1" != --* ]]; then KEY="$1"; shift; fi
SSH_OPTS=(-o StrictHostKeyChecking=accept-new)
[[ -n "$KEY" ]] && SSH_OPTS+=(-i "$KEY")

SETUP_NAME=""
UPLOAD_DEM=false
while [[ $# -gt 0 ]]; do
  case "$1" in
    --setup) SETUP_NAME="${2:?--setup 뒤에 duckdns 이름}"; shift 2 ;;
    --dem) UPLOAD_DEM=true; shift ;;
    *) echo "모르는 옵션: $1" >&2; exit 1 ;;
  esac
done

if [[ -n "$SETUP_NAME" ]]; then
  echo "== 서버 첫 설정"
  scp "${SSH_OPTS[@]}" deploy/setup-server.sh deploy/gilchingu.service deploy/Caddyfile deploy/env.example "$HOST:/tmp/"
  ssh "${SSH_OPTS[@]}" "$HOST" "sudo bash /tmp/setup-server.sh $SETUP_NAME"
fi

if $UPLOAD_DEM; then
  echo "== 공개DEM 올리기"
  scp "${SSH_OPTS[@]}" data/dem/*.img "$HOST:/tmp/"
  ssh "${SSH_OPTS[@]}" "$HOST" 'sudo mv /tmp/*.img /opt/gilchingu/data/dem/ && sudo chown gilchingu:gilchingu /opt/gilchingu/data/dem/*.img'
fi

echo "== 빌드"
./gradlew -q bootJar
JAR=$(ls -t build/libs/*.jar | grep -v plain | head -1)

echo "== 올리기 ($JAR)"
scp "${SSH_OPTS[@]}" "$JAR" "$HOST:/tmp/gilchingu.jar"
ssh "${SSH_OPTS[@]}" "$HOST" 'sudo install -o gilchingu -g gilchingu -m 644 /tmp/gilchingu.jar /opt/gilchingu/app/gilchingu.jar && sudo systemctl restart gilchingu'

echo "== 켜질 때까지 기다리기"
for i in $(seq 1 40); do
  if ssh "${SSH_OPTS[@]}" "$HOST" 'curl -sf -o /dev/null http://127.0.0.1:8080/api/slope-levels'; then
    echo "켜졌어요."
    exit 0
  fi
  sleep 3
done
echo "2분 안에 켜지지 않았어요. 서버에서 확인: sudo journalctl -u gilchingu -n 80" >&2
exit 1
