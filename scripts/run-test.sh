#!/usr/bin/env bash
set -euo pipefail

ENV_FILE=".env.test"

if [ ! -f "$ENV_FILE" ]; then
  echo "Missing $ENV_FILE"
  echo "Copy .env.example to $ENV_FILE and fill test values."
  exit 1
fi

set -a
source "$ENV_FILE"
set +a

source scripts/jwt-local-secret-env.sh
ensure_jwt_local_secret PABAL_TEST_JWT_INTERNAL_ISSUER_SIGNING_MATERIAL "$ENV_FILE"

./gradlew test
