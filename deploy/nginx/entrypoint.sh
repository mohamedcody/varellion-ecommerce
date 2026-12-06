#!/bin/sh
set -eu

DOMAIN="${DOMAIN:-localhost}"
API_DOMAIN="${API_DOMAIN:-api.${DOMAIN}}"
export DOMAIN API_DOMAIN

CERT_DIR="/etc/letsencrypt/live/${DOMAIN}"
TEMPLATE_DIR="/etc/nginx/custom-templates"
TARGET_CONF="/etc/nginx/conf.d/default.conf"

if [ -f "${CERT_DIR}/fullchain.pem" ] && [ -f "${CERT_DIR}/privkey.pem" ]; then
  echo "[varellion-proxy] TLS certificates found for ${DOMAIN}; enabling HTTPS mode."
  envsubst '${DOMAIN} ${API_DOMAIN}' < "${TEMPLATE_DIR}/https.conf.template" > "${TARGET_CONF}"
else
  echo "[varellion-proxy] No TLS certificates found in ${CERT_DIR}; starting in HTTP bootstrap mode (port 80)."
  echo "[varellion-proxy] Run ./deploy/init-ssl.sh once DNS points to this VPS to enable HTTPS automatically."
  envsubst '${DOMAIN} ${API_DOMAIN}' < "${TEMPLATE_DIR}/http-bootstrap.conf.template" > "${TARGET_CONF}"
fi

nginx -t
exec nginx -g "daemon off;"
