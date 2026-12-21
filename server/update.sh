#!/bin/bash
# 최신 코드를 받아 서버를 다시 설치한다. 기록은 그대로 남는다.
set -euo pipefail
cd "$(dirname "$0")/.."
git pull --ff-only
exec server/install-mac.sh
