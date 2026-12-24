#!/usr/bin/env bash
# Sincroniza a URL atual do quick tunnel (*.trycloudflare.com) com o Worker
# proxy fixo no Cloudflare (POST /_internal/update-tunnel), para o APK apontar
# sempre para https://xau-gw-proxy.rickjax123.workers.dev.
#
# Chamado automaticamente pelo servico systemd xau-quick-tunnel a cada nova URL.
set -u

ENV_FILE="${XAU_WORKER_ENV:-/home/ubuntu/.config/xau/worker_update.env}"
URL_FILE="/home/ubuntu/xau_quick_tunnel_url.txt"

if [ ! -f "$ENV_FILE" ]; then
  echo "[SYNC] $ENV_FILE ausente" >&2
  exit 1
fi

# shellcheck disable=SC1090
. "$ENV_FILE"

if [ -z "${WORKER_ENDPOINT:-}" ] || [ -z "${UPDATE_SECRET:-}" ]; then
  echo "[SYNC] configuracao incompleta em $ENV_FILE" >&2
  exit 1
fi

if [ ! -f "$URL_FILE" ]; then
  echo "[SYNC] $URL_FILE ainda nao existe" >&2
  exit 1
fi

CURRENT_URL=$(tr -d '[:space:]' < "$URL_FILE")
case "$CURRENT_URL" in
  https://*.trycloudflare.com) ;;
  *)
    echo "[SYNC] URL invalida: $CURRENT_URL" >&2
    exit 1
    ;;
esac

UPDATE_URL="${WORKER_ENDPOINT%/}/_internal/update-tunnel"

for attempt in 1 2 3 4 5; do
  body=$(printf '{"tunnel_url":"%s"}' "$CURRENT_URL")
  http=$(curl -s -o /tmp/xau_sync_resp.$$ -w '%{http_code}' --max-time 25 \
    -X POST "$UPDATE_URL" \
    -H "Content-Type: application/json" \
    -H "X-Sync-Secret: $UPDATE_SECRET" \
    --data "$body" || true)
  resp=$(cat /tmp/xau_sync_resp.$$ 2>/dev/null || true)
  rm -f /tmp/xau_sync_resp.$$
  echo "[SYNC] tentativa $attempt -> HTTP $http $resp"
  if [ "$http" = "200" ]; then
    echo "[SYNC] Worker atualizado com $CURRENT_URL"
    exit 0
  fi
  sleep 5
done

echo "[SYNC] falha ao atualizar Worker" >&2
exit 1
