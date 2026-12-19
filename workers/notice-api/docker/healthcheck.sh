#!/bin/sh
# 수집 루프가 1분마다 STATE_DIR/last-run에 남기는 시각(epoch 초)이 45분 넘게 지나면 unhealthy입니다.
# 이미지에 HTTP 클라이언트가 없어도 되도록 파일로 확인합니다. 같은 기준을 HTTP로는 GET /health가 돌려줍니다.
last=$(cat "${STATE_DIR:-/data}/last-run" 2>/dev/null) || exit 1
[ $(( $(date +%s) - last )) -le 2700 ]
