#!/bin/sh
# 실행이 끝날 때마다 STATE_DIR/last-run에 남기는 시각(epoch 초)이 45분 넘게 지나면 unhealthy입니다.
last=$(cat "${STATE_DIR:-/data}/last-run" 2>/dev/null) || exit 1
[ $(( $(date +%s) - last )) -le 2700 ]
