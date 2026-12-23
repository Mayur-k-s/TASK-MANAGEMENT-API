#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"
UNIQUE_TITLE="Idempotency Demo $(date +%s)"

echo "=== 1. Login as Alice ==="
TOKEN=$(curl -s -X POST "${BASE_URL}/api/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"username":"alice@example.com","password":"password123"}' \
  | python3 -c "import sys,json; print(json.load(sys.stdin)['accessToken'])")
echo "Token acquired."

KEY=$(uuidgen)
echo "Using Idempotency-Key: ${KEY}"
echo "Using Title: ${UNIQUE_TITLE}"
echo ""

echo "=== 2. First POST (expect HTTP 201) ==="
curl -s -w "\nHTTP %{http_code}\n\n" -X POST "${BASE_URL}/api/tasks" \
  -H "Authorization: Bearer ${TOKEN}" \
  -H "Idempotency-Key: ${KEY}" \
  -H "Content-Type: application/json" \
  -d "{\"title\":\"${UNIQUE_TITLE}\",\"userId\":1}"

sleep 0.4

echo "=== 3. Retry with SAME key and SAME body (expect HTTP 201, SAME task id) ==="
curl -s -w "\nHTTP %{http_code}\n\n" -X POST "${BASE_URL}/api/tasks" \
  -H "Authorization: Bearer ${TOKEN}" \
  -H "Idempotency-Key: ${KEY}" \
  -H "Content-Type: application/json" \
  -d "{\"title\":\"${UNIQUE_TITLE}\",\"userId\":1}"

sleep 0.4

echo "=== 4. Retry with SAME key and DIFFERENT body (expect HTTP 422) ==="
curl -s -w "\nHTTP %{http_code}\n\n" -X POST "${BASE_URL}/api/tasks" \
  -H "Authorization: Bearer ${TOKEN}" \
  -H "Idempotency-Key: ${KEY}" \
  -H "Content-Type: application/json" \
  -d "{\"title\":\"Different Title\",\"userId\":1}"

sleep 0.4

echo "=== 5. Duplicate active title with NEW key (expect HTTP 409) ==="
NEW_KEY=$(uuidgen)
curl -s -w "\nHTTP %{http_code}\n\n" -X POST "${BASE_URL}/api/tasks" \
  -H "Authorization: Bearer ${TOKEN}" \
  -H "Idempotency-Key: ${NEW_KEY}" \
  -H "Content-Type: application/json" \
  -d "{\"title\":\"${UNIQUE_TITLE}\",\"userId\":1}"
