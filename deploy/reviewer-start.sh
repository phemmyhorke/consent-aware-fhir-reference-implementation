#!/usr/bin/env bash
set -euo pipefail
umask 077
: "${DATABASE_URL:?Render private database connection required}"
: "${DB_USERNAME:?Required}"
: "${DB_PASSWORD:?Required}"
: "${JWT_SECRET:?Required}"
: "${APP_MASTER_KEY:?Required}"
: "${REVIEW_ACCESS_CODE:?Required}"
: "${RENDER_EXTERNAL_URL:?Render external HTTPS URL required}"
[[ "$DATABASE_URL" == postgresql://* && "$DATABASE_URL" == *@* ]] || exit 1
[[ "$RENDER_EXTERNAL_URL" =~ ^https://[A-Za-z0-9.-]+$ ]] || exit 1
external_host="${RENDER_EXTERNAL_URL#https://}"
[[ "$REVIEW_ACCESS_CODE" =~ ^[A-Za-z0-9+/=]{32,}$ ]] || exit 1
export DB_URL="jdbc:postgresql://${DATABASE_URL##*@}"
export SERVER_ADDRESS=127.0.0.1 SERVER_PORT=8080
export CORS_ALLOWED_ORIGINS="$RENDER_EXTERNAL_URL"
export SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE=3 SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE=1
export SERVER_TOMCAT_THREADS_MAX=12 SERVER_TOMCAT_THREADS_MIN_SPARE=2
export JWT_TTL=PT1H
heap="${REVIEWER_JAVA_HEAP_MB:-300}"
[[ "$heap" == 300 || "$heap" == 1536 ]] || exit 1
port="${PORT:-10000}"
[[ "$port" =~ ^[0-9]{2,5}$ ]] || exit 1
cookie="$(openssl rand -hex 32)"
printf 'reviewer:%s\n' "$(printf '%s' "$REVIEW_ACCESS_CODE" | openssl passwd -apr1 -stdin)" > /etc/nginx/reviewer.htpasswd
chown root:www-data /etc/nginx/reviewer.htpasswd
chmod 0640 /etc/nginx/reviewer.htpasswd
sed -e "s/__REVIEWER_COOKIE__/$cookie/g" -e "s/__RENDER_PORT__/$port/g" -e "s|__REVIEWER_EXTERNAL_ORIGIN__|$RENDER_EXTERNAL_URL|g" -e "s|__REVIEWER_EXTERNAL_HOST__|$external_host|g" /app/nginx.conf.template > /etc/nginx/conf.d/reviewer.conf
chmod 0640 /etc/nginx/conf.d/reviewer.conf
nginx -t
# The Java port is ONLY on loopback. Only the gated nginx listener is public.
# Do not pass the reviewer code to the JVM process.
env -u REVIEW_ACCESS_CODE -u DATABASE_URL setpriv --reuid=10001 --regid=10001 --clear-groups java -Xms64m -Xmx"${heap}m" -Xss512k -XX:+UseSerialGC -XX:ReservedCodeCacheSize=32m -XX:TieredStopAtLevel=1 -XX:ActiveProcessorCount=1 -XX:+ExitOnOutOfMemoryError -jar /app/app.jar &
java_pid=$!
nginx -g 'daemon off;' &
proxy_pid=$!
cleanup(){ kill "$java_pid" "$proxy_pid" 2>/dev/null || true; wait || true; }
trap cleanup TERM INT EXIT
wait -n "$java_pid" "$proxy_pid"
