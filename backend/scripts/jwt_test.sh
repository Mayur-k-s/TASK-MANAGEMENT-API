#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"

echo "=== 1. Missing token (expect HTTP 401) ==="
curl -s -w "\nHTTP %{http_code}\n\n" "${BASE_URL}/api/tasks/1"
sleep 0.4

echo "=== 2. Invalid token (expect HTTP 401) ==="
curl -s -w "\nHTTP %{http_code}\n\n" -H "Authorization: Bearer invalid.jwt.token" "${BASE_URL}/api/tasks/1"
sleep 0.4

echo "=== 3. Login as Alice (User A) & decode RS256 JWT ==="
TOKEN=$(curl -s -X POST "${BASE_URL}/api/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"username":"alice@example.com","password":"password123"}' \
  | python3 -c "import sys,json; print(json.load(sys.stdin)['accessToken'])")
echo "Token (first 40 chars): ${TOKEN:0:40}..."
echo "${TOKEN}" | python3 -c "
import sys, base64, json
parts = sys.stdin.read().strip().split('.')
def dec(s):
    return json.loads(base64.urlsafe_b64decode(s + '=' * (-len(s) % 4)))
print('Header :', json.dumps(dec(parts[0])))
payload = dec(parts[1])
print('Payload:', json.dumps(payload, indent=2))
print('TTL (seconds):', payload['exp'] - payload['iat'])
"
echo ""
sleep 0.4

echo "=== 4. Valid Alice token -> GET /api/tasks/1 (expect HTTP 200) ==="
curl -s -w "\nHTTP %{http_code}\n\n" -H "Authorization: Bearer ${TOKEN}" "${BASE_URL}/api/tasks/1"
sleep 0.4

echo "=== 5. Login as Bob (User B) & try DELETE Alice's task #1 (expect HTTP 403) ==="
BOB_TOKEN=$(curl -s -X POST "${BASE_URL}/api/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"username":"bob@example.com","password":"password123"}' \
  | python3 -c "import sys,json; print(json.load(sys.stdin)['accessToken'])")
sleep 0.4
curl -s -w "\nHTTP %{http_code}\n\n" -X DELETE -H "Authorization: Bearer ${BOB_TOKEN}" "${BASE_URL}/api/tasks/1"

echo "=== 6. Automated test: expired & wrong-issuer tokens (expect BUILD SUCCESS) ==="
cd "$(dirname "$0")/.."
./mvnw -q test -Dtest=TaskManagementIntegrationTest#shouldEnforceJwtAuthStatelessnessAndTaskOwnership
echo "PASSED: expired token (401), wrong-issuer token (401), statelessness, 403 ownership, register, /me"
