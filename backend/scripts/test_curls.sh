#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"
APP_URL="${APP_URL:-http://localhost:8081}"

echo "=== 1. Health check (open, no token) ==="
curl -s -i "${APP_URL}/actuator/health"
echo ""

echo "=== 2. Missing token -> 401 JSON ==="
curl -s -i "${BASE_URL}/api/tasks"
echo ""

echo "=== 3. Invalid token -> 401 JSON ==="
curl -s -i -H "Authorization: Bearer invalid.jwt.token" "${BASE_URL}/api/tasks"
echo ""

echo "=== 4. Login as User A (Alice) ==="
ALICE_TOKEN=$(curl -s -X POST "${BASE_URL}/api/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"username":"alice@example.com","password":"password123"}' \
  | python3 -c "import sys,json; print(json.load(sys.stdin)['accessToken'])")
echo "Alice token acquired (first 32 chars): ${ALICE_TOKEN:0:32}..."

echo "=== 5. Login as User B (Bob) ==="
BOB_TOKEN=$(curl -s -X POST "${BASE_URL}/api/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"username":"bob@example.com","password":"password123"}' \
  | python3 -c "import sys,json; print(json.load(sys.stdin)['accessToken'])")
echo "Bob token acquired (first 32 chars): ${BOB_TOKEN:0:32}..."

echo "=== 6. GET /api/tasks/1 with fresh token -> 200 ==="
curl -s -w "\nHTTP %{http_code}\n" -H "Authorization: Bearer ${ALICE_TOKEN}" "${BASE_URL}/api/tasks/1"

echo "=== 7. Cursor pagination (limit=2) ==="
curl -s -w "\nHTTP %{http_code}\n" -H "Authorization: Bearer ${ALICE_TOKEN}" "${BASE_URL}/api/tasks?limit=2"

echo "=== 8. Idempotent POST /api/tasks (same key twice -> same task id) ==="
sleep 1
KEY=$(uuidgen)
curl -s -w "\nHTTP %{http_code}\n" -X POST "${BASE_URL}/api/tasks" \
  -H "Authorization: Bearer ${ALICE_TOKEN}" \
  -H "Idempotency-Key: ${KEY}" \
  -H "Content-Type: application/json" \
  -d '{"title":"Curl Idempotent Task","description":"Created via test_curls.sh","userId":1}'

sleep 0.3
curl -s -w "\nHTTP %{http_code}\n" -X POST "${BASE_URL}/api/tasks" \
  -H "Authorization: Bearer ${ALICE_TOKEN}" \
  -H "Idempotency-Key: ${KEY}" \
  -H "Content-Type: application/json" \
  -d '{"title":"Curl Idempotent Task","description":"Created via test_curls.sh","userId":1}'

echo "=== 9. Same Idempotency-Key with different body -> 422 ==="
sleep 0.3
curl -s -w "\nHTTP %{http_code}\n" -X POST "${BASE_URL}/api/tasks" \
  -H "Authorization: Bearer ${ALICE_TOKEN}" \
  -H "Idempotency-Key: ${KEY}" \
  -H "Content-Type: application/json" \
  -d '{"title":"Different Body","description":"Should return 422","userId":1}'

echo "=== 10. Ownership check: Bob tries to DELETE Alice's task #1 -> 403 ==="
sleep 0.3
curl -s -w "\nHTTP %{http_code}\n" -X DELETE \
  -H "Authorization: Bearer ${BOB_TOKEN}" \
  "${BASE_URL}/api/tasks/1"

echo "=== 11. Admin outbox jobs list ==="
sleep 0.3
curl -s -w "\nHTTP %{http_code}\n" -H "Authorization: Bearer ${ALICE_TOKEN}" "${BASE_URL}/api/admin/jobs"

echo "=== 12. Admin dead-letter jobs filter ==="
sleep 0.3
curl -s -w "\nHTTP %{http_code}\n" -H "Authorization: Bearer ${ALICE_TOKEN}" "${BASE_URL}/api/admin/jobs?status=DEAD"
