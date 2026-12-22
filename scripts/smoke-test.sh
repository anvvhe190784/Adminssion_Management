#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost}"
MAX_WAIT_SECONDS="${MAX_WAIT_SECONDS:-90}"
ELAPSED=0

echo "Running smoke tests against ${BASE_URL}..."

until curl -fsS "${BASE_URL}/health" > /dev/null 2>&1; do
  if [ "${ELAPSED}" -ge "${MAX_WAIT_SECONDS}" ]; then
    echo "FAIL: ${BASE_URL}/health did not return HTTP 200 within ${MAX_WAIT_SECONDS}s"
    exit 1
  fi
  sleep 3
  ELAPSED=$((ELAPSED + 3))
done
echo "PASS: /health returned HTTP 200"

# Verify public catalog endpoint returns 200 and echoes X-Correlation-Id
CORR_ID="smoke-$(date +%s)"
HEADERS="$(curl -sS -D - -o /dev/null -H "X-Correlation-Id: ${CORR_ID}" "${BASE_URL}/api/v1/programs")"
HTTP_STATUS="$(echo "${HEADERS}" | awk 'NR==1{print $2}')"
if [ "${HTTP_STATUS}" != "200" ]; then
  echo "FAIL: GET /api/v1/programs returned HTTP ${HTTP_STATUS} (expected 200)"
  exit 1
fi
if ! echo "${HEADERS}" | grep -iq "X-Correlation-Id: ${CORR_ID}"; then
  echo "FAIL: X-Correlation-Id header was not echoed by API Gateway"
  exit 1
fi
echo "PASS: GET /api/v1/programs returned 200 with echoed X-Correlation-Id"

# Verify protected endpoint enforces JWT validation (401 without token)
PROTECTED_STATUS="$(curl -sS -o /dev/null -w "%{http_code}" "${BASE_URL}/api/v1/applications")"
if [ "${PROTECTED_STATUS}" != "401" ]; then
  echo "FAIL: GET /api/v1/applications without token returned HTTP ${PROTECTED_STATUS} (expected 401)"
  exit 1
fi
echo "PASS: Protected endpoint rejected unauthenticated request with HTTP 401"
echo "All smoke tests PASSED."
