# 점수 서버

게임 점수, 총점, 좋아요와 싫어요(누른 때의 점수), 공유 횟수를 모으고 상위 몇 %인지 알려주는 Spring Boot 서버입니다. 기록은 SQLite 파일 하나에 저장합니다.

## 맥에 설치

```sh
git clone https://github.com/nailseong/bite-games ~/Documents/bite-games
~/Documents/bite-games/server/install-mac.sh
```

Java 17~24와 [Tailscale](https://tailscale.com)이 필요합니다. 로그인하면 자동으로 켜지고, 꺼지면 다시 켜집니다.

- 현황: `http://localhost:8787/admin` (이 컴퓨터에서만 열림)
- 기록과 로그: `~/Library/Application Support/bite-server/`
- 갱신: 5분마다 `main`을 확인해 서버 코드가 바뀌었으면 알아서 다시 설치합니다. 새 서버가 켜지지 않으면 이전 버전으로 되돌립니다.
  - 바로 갱신: `~/Documents/bite-games/server/update.sh`
  - 갱신 기록: `~/Library/Application Support/bite-server/update.log`
  - 자동 갱신 끄기: `launchctl bootout gui/$(id -u)/games.bite.update; rm ~/Library/LaunchAgents/games.bite.update.plist`
- 공개 중지: `tailscale funnel --https=443 off`
- 서버 중지: `launchctl bootout gui/$(id -u)/games.bite.server`

## 개발

```sh
./gradlew test
./gradlew bootRun
```

점수 계산 방식을 바꾸면 게임의 `VER`를 올립니다. 순위는 같은 `ver`끼리만 비교합니다.
