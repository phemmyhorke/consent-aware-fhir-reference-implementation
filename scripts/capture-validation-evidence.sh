#!/usr/bin/env bash

set -Eeuo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
REPOSITORY_ROOT="$(cd -- "$SCRIPT_DIR/.." && pwd)"
FRONTEND_DIR="$REPOSITORY_ROOT/frontend"
ARTIFACT_ROOT="$REPOSITORY_ROOT/artifacts/validation-evidence"
COMPOSE_FILE="$REPOSITORY_ROOT/docker-compose.yml"
COMPOSE_PROJECT="${VALIDATION_COMPOSE_PROJECT:-consent-aware-validation-evidence}"
MODE="${1:-capture}"
STACK_STARTED=0

log() {
  printf '[validation-capture] %s
' "$*"
}

fail() {
  printf '[validation-capture] ERROR: %s
' "$*" >&2
  exit 1
}

compose() {
  docker compose --project-name "$COMPOSE_PROJECT" --file "$COMPOSE_FILE" "$@"
}

cleanup() {
  local status=$?
  trap - EXIT
  if (( status != 0 )) && (( STACK_STARTED == 1 )); then
    mkdir -p "$ARTIFACT_ROOT"
    compose logs --no-color --tail=300 > "$ARTIFACT_ROOT/compose-failure.log" 2>&1 || true
    printf '[validation-capture] Compose failure log: %s
' "$ARTIFACT_ROOT/compose-failure.log" >&2
  fi
  if (( STACK_STARTED == 1 )) && [[ "${VALIDATION_KEEP_STACK:-0}" != "1" ]]; then
    compose down --volumes --remove-orphans >/dev/null 2>&1 || true
  fi
  exit "$status"
}

trap cleanup EXIT

case "$MODE" in
  --list|list)
    cd "$FRONTEND_DIR"
    npm run test:validation:list
    exit 0
    ;;
  --verify|verify)
    cd "$REPOSITORY_ROOT"
    node scripts/validation-evidence-manifest.mjs --verify
    exit 0
    ;;
  capture)
    ;;
  *)
    fail "Usage: scripts/capture-validation-evidence.sh [capture|--list|--verify]"
    ;;
esac

[[ "${VALIDATION_CAPTURE_CONFIRMED:-0}" == "1" ]]   || fail "Set VALIDATION_CAPTURE_CONFIRMED=1 only after frontend/backend integration is confirmed."

for dependency in docker curl openssl node npm; do
  command -v "$dependency" >/dev/null 2>&1 || fail "$dependency is required"
done
docker compose version >/dev/null 2>&1 || fail "Docker Compose v2 is required"

export POSTGRES_DB="${VALIDATION_POSTGRES_DB:-validation_evidence}"
export DB_USERNAME="${VALIDATION_DB_USERNAME:-validation_evidence}"
export DB_PASSWORD="${VALIDATION_DB_PASSWORD:-$(openssl rand -hex 24)}"
export JWT_SECRET="${VALIDATION_JWT_SECRET:-$(openssl rand -base64 48 | tr -d '
')}"
export APP_MASTER_KEY="${VALIDATION_APP_MASTER_KEY:-$(openssl rand -base64 32 | tr -d '
')}"
export POSTGRES_PORT="${VALIDATION_POSTGRES_PORT:-15432}"
export BACKEND_PORT="${VALIDATION_BACKEND_PORT:-18080}"
export FRONTEND_PORT="${VALIDATION_FRONTEND_PORT:-15173}"
export DB_URL="jdbc:postgresql://postgres:5432/${POSTGRES_DB}"
export CORS_ALLOWED_ORIGINS="http://127.0.0.1:${FRONTEND_PORT},http://localhost:${FRONTEND_PORT}"
export VITE_API_URL="/api"
export VALIDATION_BASE_URL="http://127.0.0.1:${FRONTEND_PORT}"
export TZ="UTC"
export LANG="en_US.UTF-8"
export LC_ALL="en_US.UTF-8"

log "Resetting isolated Compose project $COMPOSE_PROJECT"
rm -f "$ARTIFACT_ROOT/SCREENSHOT_MANIFEST.json" "$ARTIFACT_ROOT/compose-failure.log"
compose down --volumes --remove-orphans >/dev/null 2>&1 || true
STACK_STARTED=1
compose up --detach --build postgres backend frontend

log "Waiting for backend migrations and frontend health checks"
for attempt in $(seq 1 120); do
  if curl --fail --silent --show-error "http://127.0.0.1:${BACKEND_PORT}/actuator/health" >/dev/null 2>&1     && curl --fail --silent --show-error "http://127.0.0.1:${FRONTEND_PORT}/health" >/dev/null 2>&1; then
    break
  fi
  if (( attempt == 120 )); then
    fail "The isolated application stack did not become healthy within 240 seconds."
  fi
  sleep 2
done

cd "$FRONTEND_DIR"
if [[ "${VALIDATION_SKIP_NPM_CI:-0}" != "1" ]]; then
  log "Installing the locked frontend test runtime"
  npm ci
fi
if [[ "${VALIDATION_SKIP_BROWSER_INSTALL:-0}" != "1" ]]; then
  log "Ensuring the matching Chromium runtime is installed"
  npx playwright install chromium
fi

log "Capturing 19 lossless validation screenshots and running role-flow axe checks"
npm run test:validation

cd "$REPOSITORY_ROOT"
node scripts/validation-evidence-manifest.mjs --verify
log "Screenshots: $ARTIFACT_ROOT/hd"
log "Manifest: $ARTIFACT_ROOT/SCREENSHOT_MANIFEST.json"
log "Axe records: $ARTIFACT_ROOT/axe-results.json"
