#!/bin/sh
set -e

# Default API URL and feature flags if not provided
TARGET_API_URL="${API_BASE_URL:-http://localhost:8080}"
TARGET_GOOGLE_CLIENT_ID="${GOOGLE_CLIENT_ID:-}"
TARGET_URL_SCAN="${FEATURE_URL_SCAN:-false}"

# Generate runtime config.json for the Angular application
cat <<EOF > /usr/share/nginx/html/config.json
{
  "apiBaseUrl": "${TARGET_API_URL}",
  "googleClientId": "${TARGET_GOOGLE_CLIENT_ID}",
  "features": {
    "urlScan": ${TARGET_URL_SCAN}
  }
}
EOF

# Substitute API origin into Nginx Content-Security-Policy
if [ -f /etc/nginx/conf.d/default.conf ]; then
  sed -i "s|__API_CONNECT_SRC__|${TARGET_API_URL}|g" /etc/nginx/conf.d/default.conf
fi

# Execute container command (Nginx)
exec "$@"
