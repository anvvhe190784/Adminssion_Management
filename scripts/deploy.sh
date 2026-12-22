#!/usr/bin/env bash
set -euo pipefail

NEW_TAG="${1:-}"
ENV_FILE="${ENV_FILE:-.env}"
PREV_FILE=".previous_image_tag"

if [ -z "${NEW_TAG}" ]; then
  echo "Usage: ./scripts/deploy.sh <immutable_image_tag>"
  exit 1
fi

if [ ! -f "${ENV_FILE}" ]; then
  echo "ERROR: ${ENV_FILE} not found. Copy .env.example to .env and fill real secrets."
  exit 1
fi

CURRENT_TAG="$(grep -E '^IMAGE_TAG=' "${ENV_FILE}" | cut -d'=' -f2- || true)"
if [ -n "${CURRENT_TAG}" ]; then
  echo "${CURRENT_TAG}" > "${PREV_FILE}"
  echo "Saved previous tag: ${CURRENT_TAG}"
fi

if grep -qE '^IMAGE_TAG=' "${ENV_FILE}"; then
  sed -i.bak "s/^IMAGE_TAG=.*/IMAGE_TAG=${NEW_TAG}/" "${ENV_FILE}" && rm -f "${ENV_FILE}.bak"
else
  echo "IMAGE_TAG=${NEW_TAG}" >> "${ENV_FILE}"
fi

echo "Deploying IMAGE_TAG=${NEW_TAG}..."
docker compose --env-file "${ENV_FILE}" pull
docker compose --env-file "${ENV_FILE}" up -d --remove-orphans

if ./scripts/smoke-test.sh; then
  echo "Deployment of ${NEW_TAG} succeeded and passed smoke tests."
else
  echo "Smoke test FAILED for ${NEW_TAG}! Triggering automatic rollback..."
  ./scripts/rollback.sh "${CURRENT_TAG}"
  exit 1
fi
