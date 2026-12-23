#!/bin/bash
# 맥에 점수 서버를 설치한다. 다시 실행하면 최신 코드로 갱신한다. 기록(bite.db)은 지우지 않는다.
set -euo pipefail
cd "$(dirname "$0")"

LABEL=games.bite.server
HOME_DIR="$HOME/Library/Application Support/bite-server"
PLIST="$HOME/Library/LaunchAgents/$LABEL.plist"

# 서버를 다시 설치해야 하는지 견줄 때 쓰는 값. 게임 화면만 바뀌면 그대로다
VERSION="$(git ls-files -s src build.gradle settings.gradle gradle gradlew install-mac.sh | shasum | cut -d' ' -f1)"
if [ "${1:-}" = --version ]; then echo "$VERSION"; exit 0; fi

# 빌드 도구(Gradle 8.14)가 Java 25부터는 실행되지 않아 24 이하에서 고른다
JAVA_HOME=
for v in 21 17 24 23 22 20 19 18; do
  JAVA_HOME="$(/usr/libexec/java_home -F -v "$v" 2>/dev/null)" && break
done
if [ -z "$JAVA_HOME" ]; then
  echo "Java 17~24가 필요합니다. 설치 후 다시 실행하세요: brew install --cask temurin@21"
  exit 1
fi
export JAVA_HOME

echo "1/4 빌드"
./gradlew -q bootJar

echo "2/4 설치 (Java: $JAVA_HOME)"
mkdir -p "$HOME_DIR" "$(dirname "$PLIST")"
launchctl bootout "gui/$(id -u)/$LABEL" 2>/dev/null || true
[ -f "$HOME_DIR/bite-server.jar" ] && cp "$HOME_DIR/bite-server.jar" "$HOME_DIR/bite-server.old.jar"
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
start() { # 서버를 켜고 응답할 때까지 기다린다
  for _ in 1 2 3 4 5; do
    launchctl bootstrap "gui/$(id -u)" "$PLIST" 2>/dev/null && break
    sleep 1
  done
  for _ in $(seq 30); do
    curl -sf http://127.0.0.1:8787/api/health >/dev/null && return 0
    sleep 1
  done
  return 1
}

echo "3/4 켜지는지 확인"
if ! start; then
  echo "새 서버가 켜지지 않았습니다. 마지막 기록:"
  tail -n 30 "$HOME_DIR/server.log" || true
  if [ -f "$HOME_DIR/bite-server.old.jar" ]; then
    launchctl bootout "gui/$(id -u)/$LABEL" 2>/dev/null || true
    cp "$HOME_DIR/bite-server.old.jar" "$HOME_DIR/bite-server.jar"
    if start; then echo "이전 버전으로 되돌려 켰습니다."; else echo "이전 버전도 켜지지 않았습니다."; fi
  fi
  exit 1
fi
echo "$VERSION" > "$HOME_DIR/deployed"
rm -f "$HOME_DIR/failed"
echo "    서버가 켜졌습니다. 현황: http://localhost:8787/admin"

# 자동 갱신이 부른 경우 여기까지. 아래는 직접 실행했을 때만 한다
[ -n "${BITE_AUTO:-}" ] && exit 0

UPDATE_PLIST="$HOME/Library/LaunchAgents/games.bite.update.plist"
# 백그라운드 작업은 문서 폴더를 읽을 수 없다. 자동 갱신은 따로 둔 사본에서 돌려서, 이 폴더는 어디에 있어도 된다
COPY="$HOME_DIR/repo"
[ -d "$COPY/.git" ] || git clone -q "${BITE_REPO:-https://github.com/nailseong/bite-games}" "$COPY"
cat > "$UPDATE_PLIST" <<PLIST_END
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
  <key>Label</key><string>games.bite.update</string>
  <key>ProgramArguments</key><array><string>/bin/bash</string><string>$COPY/server/auto-update.sh</string></array>
  <key>RunAtLoad</key><true/>
  <key>StartInterval</key><integer>300</integer>
  <key>StandardOutPath</key><string>$HOME_DIR/update.log</string>
  <key>StandardErrorPath</key><string>$HOME_DIR/update.log</string>
</dict></plist>
PLIST_END
launchctl bootout "gui/$(id -u)/games.bite.update" 2>/dev/null || true
for _ in 1 2 3 4 5; do
  launchctl bootstrap "gui/$(id -u)" "$UPDATE_PLIST" 2>/dev/null && break
  sleep 1
done
launchctl print "gui/$(id -u)/games.bite.update" >/dev/null
echo "    자동 갱신을 켰습니다. 5분마다 새 버전을 확인합니다."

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
