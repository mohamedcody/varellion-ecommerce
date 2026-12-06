#!/usr/bin/env bash
set -euo pipefail

# Issues or renews Let's Encrypt TLS certificates for DOMAIN, www.DOMAIN, and API_DOMAIN
# using the Nginx ACME webroot already served by compose.prod.yml.

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
ENV_FILE="${ROOT_DIR}/.env"

if [[ ! -f "${ENV_FILE}" ]]; then
  echo "Error: ${ENV_FILE} not found. Run: cp .env.production.example .env" >&2
  exit 1
fi

set -a
# shellcheck disable=SC1090
source "${ENV_FILE}"
set +a

if [[ -z "${DOMAIN:-}" || "${DOMAIN}" == *"<"* ]]; then
  echo "Error: Set a real DOMAIN in ${ENV_FILE} before running init-ssl.sh." >&2
  exit 1
fi

API_DOMAIN="${API_DOMAIN:-api.${DOMAIN}}"
CERTBOT_EMAIL="${CERTBOT_EMAIL:-${ADMIN_EMAILS%%,*}}"

if [[ -z "${CERTBOT_EMAIL:-}" || "${CERTBOT_EMAIL}" == *"<"* ]]; then
  echo "Error: Set CERTBOT_EMAIL (or ADMIN_EMAILS) in ${ENV_FILE}." >&2
  exit 1
fi

mkdir -p "${ROOT_DIR}/deploy/certbot/www"

echo "Ensuring stack is running in HTTP bootstrap mode..."
docker compose -f "${ROOT_DIR}/compose.prod.yml" up -d

if [[ "${EUID}" -ne 0 ]]; then
  CERTBOT_CMD=(sudo certbot)
else
  CERTBOT_CMD=(certbot)
fi

echo "Requesting Let's Encrypt certificate for ${DOMAIN}, www.${DOMAIN}, ${API_DOMAIN}..."
"${CERTBOT_CMD[@]}" certonly \
  --webroot \
  -w "${ROOT_DIR}/deploy/certbot/www" \
  -d "${DOMAIN}" \
  -d "www.${DOMAIN}" \
  -d "${API_DOMAIN}" \
  --email "${CERTBOT_EMAIL}" \
  --agree-tos \
  --no-eff-email \
  --non-interactive

echo "Restarting Nginx proxy to activate HTTPS..."
docker compose -f "${ROOT_DIR}/compose.prod.yml" restart proxy

echo "HTTPS is now active for https://${DOMAIN} and https://${API_DOMAIN}"
