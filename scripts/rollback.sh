#!/usr/bin/env bash
set -euo pipefail

ENV_FILE="${ENV_FILE:-.env}"
PREV_FILE=".previous_image_tag"
TARGET_TAG="${1:-}"

if [ -z "${TARGET_TAG}" ] && [ -f "${PREV_FILE}" ]; then
  TARGET_TAG="$(cat "${PREV_FILE}" | tr -d '[:space:]')"
fi

if [ -z "${TARGET_TAG}" ]; then
  echo "ERROR: No target rollback tag supplied and ${PREV_FILE} is missing."
  exit 1
fi

echo "Rolling back to IMAGE_TAG=${TARGET_TAG}..."
if grep -qE '^IMAGE_TAG=' "${ENV_FILE}"; then
  sed -i.bak "s/^IMAGE_TAG=.*/IMAGE_TAG=${TARGET_TAG}/" "${ENV_FILE}" && rm -f "${ENV_FILE}.bak"
else
  echo "IMAGE_TAG=${TARGET_TAG}" >> "${ENV_FILE}"
fi

docker compose --env-file "${ENV_FILE}" pull
docker compose --env-file "${ENV_FILE}" up -d --remove-orphans

./scripts/smoke-test.sh
echo "Rollback to ${TARGET_TAG} completed and verified."
