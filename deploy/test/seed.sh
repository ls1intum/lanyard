#!/bin/sh
# Loads sample data into the database of the running local test stack. Start the stack first:
#   ./deploy/test/prepare.sh
#   docker compose -f deploy/compose.test.yaml up -d --build --wait
# Running it again adds nothing that is already there.
set -eu
cd "$(dirname "$0")"
docker compose -f ../compose.test.yaml exec -T db \
  psql --quiet -v ON_ERROR_STOP=1 -U lanyard -d lanyard < seed.sql
