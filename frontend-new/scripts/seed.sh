#!/usr/bin/env bash
# Crea 6 utenti di prova sul backend. Richiede il backend in esecuzione:
#   cd backend && docker compose up -d && ./mvnw spring-boot:run
set -euo pipefail

BASE="${BASE:-http://localhost:9090}"
PASSWORD="Lupus123!"

for user in anna bob carl dan eve fred; do
  jar="$(mktemp)"
  # il backend imposta il cookie XSRF-TOKEN su ogni GET
  curl -s -c "$jar" -b "$jar" "$BASE/game/live" >/dev/null
  token="$(awk '$6=="XSRF-TOKEN"{print $7}' "$jar")"
  # 201 = creato, 409 = esiste gia'
  code="$(curl -s -o /dev/null -w "%{http_code}" -c "$jar" -b "$jar" \
    -H "Content-Type: application/json" -H "X-XSRF-TOKEN: $token" \
    -d "{\"username\":\"$user\",\"email\":\"$user@example.com\",\"password\":\"$PASSWORD\"}" \
    "$BASE/signup")"
  echo "$user: $code"
  rm -f "$jar"
done
