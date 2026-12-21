#!/bin/bash
# 맥에 점수 서버를 설치한다. 다시 실행하면 최신 코드로 갱신한다. 기록(bite.db)은 지우지 않는다.
set -euo pipefail
cd "$(dirname "$0")"

LABEL=games.bite.server
HOME_DIR="$HOME/Library/Application Support/bite-server"
PLIST="$HOME/Library/LaunchAgents/$LABEL.plist"

if ! JAVA_HOME="$(/usr/libexec/java_home -v 17+ 2>/dev/null)"; then
  echo "Java 17 이상이 필요합니다. 설치 후 다시 실행하세요: brew install --cask temurin"
  exit 1
fi
export JAVA_HOME

echo "1/4 빌드"
./gradlew -q bootJar

echo "2/4 설치 (Java: $JAVA_HOME)"
mkdir -p "$HOME_DIR" "$(dirname "$PLIST")"
launchctl bootout "gui/$(id -u)/$LABEL" 2>/dev/null || true
cp build/libs/bite-server.jar "$HOME_DIR/bite-server.jar"
cat > "$PLIST" <<PLIST_END
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
  <key>Label</key><string>$LABEL</string>
  <key>ProgramArguments</key><array>
    <string>$JAVA_HOME/bin/java</string><string>-Xmx256m</string>
    <string>-jar</string><string>bite-server.jar</string>
  </array>
  <key>WorkingDirectory</key><string>$HOME_DIR</string>
  <key>RunAtLoad</key><true/>
  <key>KeepAlive</key><true/>
  <key>ThrottleInterval</key><integer>15</integer>
  <key>StandardOutPath</key><string>$HOME_DIR/server.log</string>
  <key>StandardErrorPath</key><string>$HOME_DIR/server.log</string>
</dict></plist>
PLIST_END
for _ in 1 2 3 4 5; do
  launchctl bootstrap "gui/$(id -u)" "$PLIST" 2>/dev/null && break
  sleep 1
done

echo "3/4 켜지는지 확인"
ok=
for _ in $(seq 30); do
  if curl -sf http://127.0.0.1:8787/api/health >/dev/null; then ok=1; break; fi
  sleep 1
done
if [ -z "$ok" ]; then
  echo "서버가 켜지지 않았습니다. 마지막 기록:"
  tail -n 30 "$HOME_DIR/server.log" || true
  exit 1
fi
echo "    서버가 켜졌습니다. 현황: http://localhost:8787/admin"

echo "4/4 밖에서 접속할 주소 만들기"
TS="$(command -v tailscale || true)"
[ -z "$TS" ] && [ -x /Applications/Tailscale.app/Contents/MacOS/Tailscale ] && TS=/Applications/Tailscale.app/Contents/MacOS/Tailscale
if [ -z "$TS" ]; then
  echo "    Tailscale이 없습니다. 설치하고 로그인한 뒤 이 스크립트를 다시 실행하세요."
  echo "    brew install --cask tailscale-app && open -a Tailscale"
  exit 0
fi
# /api만 공개한다. 처음에는 허용 화면 주소가 나올 수 있다
"$TS" funnel --bg --set-path /api http://127.0.0.1:8787/api
"$TS" funnel status
echo
echo "위에 나온 https://….ts.net 주소를 게임에 연결하면 끝입니다."
