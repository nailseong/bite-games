#!/bin/bash
# launchd가 5분마다 실행한다. main에 새 서버 코드가 있으면 받아서 다시 설치하고, 없으면 조용히 끝난다.
# 새 서버가 켜지지 않으면 install-mac.sh가 이전 버전으로 되돌리고, 같은 버전은 다시 시도하지 않는다.
set -uo pipefail

main() { # 받는 동안 이 파일이 바뀌어도 안전하도록 전부 읽은 뒤 실행한다
  export GIT_TERMINAL_PROMPT=0
  local dir="$HOME/Library/Application Support/bite-server" want new
  cd "$(dirname "$0")/.." || exit 1

  git fetch -q https://github.com/nailseong/bite-games main 2>/dev/null || exit 0 # 인터넷이 없으면 다음에
  new="$(git rev-parse FETCH_HEAD)"
  if ! git merge -q --ff-only FETCH_HEAD >/dev/null 2>&1; then
    # 폴더 안의 파일을 직접 고쳤을 때. 같은 내용을 5분마다 남기지 않는다
    if [ "$(cat "$dir/blocked" 2>/dev/null)" != "$new" ]; then
      echo "$(date '+%F %T') 새 버전을 받지 못했습니다. 이 폴더에 고친 파일이 있는지 보세요: $PWD"
      echo "$new" > "$dir/blocked"
    fi
    exit 0
  fi

  want="$(server/install-mac.sh --version)"
  [ "$want" = "$(cat "$dir/deployed" 2>/dev/null)" ] && exit 0
  [ "$want" = "$(cat "$dir/failed" 2>/dev/null)" ] && exit 0

  echo "$(date '+%F %T') 새 서버 설치: $(git log -1 --format='%h %s')"
  [ -f "$dir/bite.db" ] && sqlite3 "$dir/bite.db" ".backup '$dir/bite.backup.db'"
  if BITE_AUTO=1 server/install-mac.sh; then
    echo "$(date '+%F %T') 끝"
  else
    echo "$want" > "$dir/failed"
    echo "$(date '+%F %T') 실패. 다음 버전이 나올 때까지 다시 시도하지 않습니다."
  fi
}
main "$@"
exit
