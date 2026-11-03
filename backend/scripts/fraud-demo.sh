#!/usr/bin/env bash
# Fraud detection demo: register -> two accounts -> normal transfer -> 15,000 TND
# transfer blocked -> account flagged UNDER_REVIEW -> admin clears the review.
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"
ADMIN_EMAIL="${ADMIN_EMAIL:-admin@bank.local}"
ADMIN_PASSWORD="${ADMIN_PASSWORD:-ChangeMe123!}"
USER_EMAIL="fraud-demo-$(date +%s)@bank.local"
USER_PASSWORD="Demo1234!"
SENDER_CARD="61$(printf '%014d' $((RANDOM % 100000000000000)))"
RECIPIENT_CARD="62$(printf '%014d' $((RANDOM % 100000000000000)))"

json() { jq -n "$@"; }

register_user() {
  curl -sS -X POST "$BASE_URL/api/auth/register" \
    -H 'Content-Type: application/json' \
    -d "$(json --arg email "$USER_EMAIL" --arg pw "$USER_PASSWORD" --arg fn "Demo" --arg ln "User" \
      '{firstName: $fn, lastName: $ln, email: $email, password: $pw, passwordConfirm: $pw}')"
}

login() {
  local email="$1"
  local password="$2"
  curl -sS -X POST "$BASE_URL/api/auth/login" \
    -H 'Content-Type: application/json' \
    -d "$(json --arg email "$email" --arg pw "$password" '{email: $email, password: $pw}')"
}

create_account() {
  local name="$1"
  local card="$2"
  local balance="$3"
  curl -sS -X POST "$BASE_URL/api/accounts" \
    -H "Authorization: Bearer $USER_ACCESS" \
    -H 'Content-Type: application/json' \
    -d "$(json --arg name "$name" --arg card "$card" --argjson expMonth 12 --argjson expYear 29 --argjson bal "$balance" \
      '{name: $name, cardNumber: $card, expiryMonth: $expMonth, expiryYear: $expYear, initialBalance: $bal}')"
}

assert_status() {
  local actual="$1"
  local expected="$2"
  if [ "$actual" != "$expected" ]; then
    echo "Expected status $expected but got $actual" >&2
    exit 1
  fi
}

USER_RESP=$(register_user)
USER_ACCESS="$(echo "$USER_RESP" | jq -r .accessToken)"

SENDER=$(create_account "Fraud Demo Sender" "$SENDER_CARD" 5000)
SENDER_ID="$(echo "$SENDER" | jq -r .id)"

RECIPIENT=$(create_account "Fraud Demo Recipient" "$RECIPIENT_CARD" 5000)
RECIPIENT_ID="$(echo "$RECIPIENT" | jq -r .id)"

NORMAL=$(curl -sS -X POST "$BASE_URL/api/transfers" \
  -H "Authorization: Bearer $USER_ACCESS" \
  -H 'Content-Type: application/json' \
  -d "$(json --arg s "$SENDER_ID" --arg r "$RECIPIENT_ID" --argjson amt 100 \
    '{senderAccountId: $s, recipientAccountId: $r, amount: $amt, idempotencyKey: "fraud-demo-normal-1"}')")
echo "Normal transfer: $(echo "$NORMAL" | jq -r .status)"
TRANSFER_ID="$(echo "$NORMAL" | jq -r .id)"
NORMAL_STATUS="$(echo "$NORMAL" | jq -r .status)"
for _ in $(seq 1 30); do
  NORMAL_STATUS="$(curl -sS -H "Authorization: Bearer $USER_ACCESS" "$BASE_URL/api/transfers/$TRANSFER_ID" | jq -r .status)"
  if [ "$NORMAL_STATUS" = "COMPLETED" ]; then break; fi
  sleep 1
done
assert_status "$NORMAL_STATUS" "COMPLETED"

BLOCKED=$(curl -sS -X POST "$BASE_URL/api/transfers" \
  -H "Authorization: Bearer $USER_ACCESS" \
  -H 'Content-Type: application/json' \
  -d "$(json --arg s "$SENDER_ID" --arg r "$RECIPIENT_ID" --argjson amt 15000 \
    '{senderAccountId: $s, recipientAccountId: $r, amount: $amt, idempotencyKey: "fraud-demo-block-1"}')")
echo "Blocked transfer: $(echo "$BLOCKED" | jq -r .status)"
assert_status "$(echo "$BLOCKED" | jq -r .status)" "FRAUD_BLOCKED"

ADMIN_LOGIN=$(login "$ADMIN_EMAIL" "$ADMIN_PASSWORD")
ADMIN_ACCESS="$(echo "$ADMIN_LOGIN" | jq -r .accessToken)"

ADMIN_ACCOUNT=$(curl -sS -H "Authorization: Bearer $ADMIN_ACCESS" \
  "$BASE_URL/api/admin/accounts/$SENDER_ID")
echo "Account status: $(echo "$ADMIN_ACCOUNT" | jq -r .status)"
assert_status "$(echo "$ADMIN_ACCOUNT" | jq -r .status)" "UNDER_REVIEW"

ADMIN_CLEAR=$(curl -sS -X POST -H "Authorization: Bearer $ADMIN_ACCESS" \
  "$BASE_URL/api/admin/accounts/$SENDER_ID/clear-review")
echo "Admin cleared review: $(echo "$ADMIN_CLEAR" | jq -r .status)"

echo "Fraud demo completed successfully."
