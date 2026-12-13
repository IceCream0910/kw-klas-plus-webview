#!/usr/bin/env bash
# 서버의 /opt/stacks/kw-klas-plus-notice에서 실행합니다:  ./deploy/deploy.sh <image-tag>
# 서버에 있는 태그로 컨테이너를 바꾸고, healthy가 될 때까지 기다린 뒤 .deployed-tag에 남깁니다.
# 서버에 남아 있는 이전 태그로 다시 실행하면 롤백입니다.
set -euo pipefail
cd "$(dirname "$0")/.."

tag=${1:?usage: deploy.sh <image-tag>}
docker image inspect "kw-klas-plus-notice:$tag" >/dev/null

mkdir -p data
chmod 700 data
[ ! -e secrets.env ] || chmod 600 secrets.env

# Compose와 Dockge 모두 .env를 읽습니다.
printf 'IMAGE_TAG=%s\nAPP_UID=%s\nAPP_GID=%s\n' "$tag" "$(id -u)" "$(id -g)" >.env
docker compose up -d --remove-orphans --wait --wait-timeout 1200
echo "$tag" >.deployed-tag
echo "deployed $tag"
