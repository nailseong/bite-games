# 한입 게임

몇 초짜리 미니게임 35개가 이어지는 웹 게임(PWA)입니다. 빌드 과정 없는 정적 사이트입니다.

## 실행

```sh
python3 -m http.server 8000
```

`http://localhost:8000`에서 열립니다.

## 배포

저장소의 Settings → Pages → Source를 `Deploy from a branch`, 브랜치를 `main` / `/ (root)`로 지정합니다. 이후 `main`에 푸시하면 반영됩니다.

## 구조

- `index.html` 게임 전체. `GAMES` 배열의 항목 하나가 게임 하나입니다.
- `sw.js` 오프라인 저장. 글꼴이나 아이콘을 바꾸면 `V`를 올립니다.
- `fonts/jua.woff2` 배달의민족 주아체 ([SIL Open Font License](fonts/OFL.txt))
