#!/usr/bin/env bash
# Start the isolated synthetic sandbox within a GitHub Codespace only.
set -euo pipefail
umask 077
: "${CODESPACE_NAME:?Run only in an authorized GitHub Codespace}"
: "${GITHUB_CODESPACES_PORT_FORWARDING_DOMAIN:?Codespaces forwarding domain required}"
cd "$(dirname "$0")/.."
config="$HOME/.config/consent-fhir-reviewer"
mkdir -p "$config"
envfile="$config/credentials.env"
if [[ ! -f "$envfile" ]]; then
  {
    printf 'DB_PASSWORD=%s\n' "$(openssl rand -hex 32)"
    printf 'JWT_SECRET=%s\n' "$(openssl rand -hex 32)"
    printf 'APP_MASTER_KEY=%s\n' "$(openssl rand -base64 32)"
    printf 'REVIEW_ACCESS_CODE=%s\n' "$(openssl rand -base64 32)"
    printf 'RENDER_EXTERNAL_URL=https://%s-10000.%s\n' "$CODESPACE_NAME" "$GITHUB_CODESPACES_PORT_FORWARDING_DOMAIN"
  } > "$envfile"
fi
docker compose --project-name consent-fhir-reviewer --env-file "$envfile" -f compose.reviewer-codespaces.yml up -d --build --wait --wait-timeout 300
printf 'Synthetic sandbox started.\n'
printf 'URL: https://%s-10000.%s/\n' "$CODESPACE_NAME" "$GITHUB_CODESPACES_PORT_FORWARDING_DOMAIN"
printf 'The gateway is intended for invited reviewers only; PostgreSQL and the Java API have no direct public ports.\n'
printf 'Keep each session within included Codespaces usage; stop the Codespace when a review ends.\n'
