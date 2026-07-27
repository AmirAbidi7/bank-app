#!/usr/bin/env python3
"""Seed bank-app with realistic data via REST API, producing Kafka messages naturally."""

import json
import sys
import time
import uuid
from urllib.request import Request, urlopen, HTTPError
from urllib.parse import urljoin

GATEWAY = "http://localhost:8080/api"
CREDENTIALS_FILE = "credentials.txt"

USERS = [
    {"email": "alice.johnson@email.com",  "firstName": "Alice", "lastName": "Johnson",  "password": "password123"},
    {"email": "bob.smith@email.com",      "firstName": "Bob",   "lastName": "Smith",    "password": "password123"},
    {"email": "carol.williams@email.com", "firstName": "Carol", "lastName": "Williams", "password": "password123"},
    {"email": "david.brown@email.com",    "firstName": "David", "lastName": "Brown",    "password": "password123"},
    {"email": "eva.martinez@email.com",   "firstName": "Eva",   "lastName": "Martinez", "password": "password123"},
]

ACCOUNTS = [
    {"email": "alice.johnson@email.com",  "name": "Main Checking",  "card": "4532123456789012", "month": 5,  "year": 28},
    {"email": "alice.johnson@email.com",  "name": "Savings",        "card": "4532123456789013", "month": 8,  "year": 29},
    {"email": "bob.smith@email.com",      "name": "Primary Account","card": "4916123456789014", "month": 3,  "year": 27},
    {"email": "carol.williams@email.com", "name": "Everyday Account","card": "4716123456789015","month": 11, "year": 28},
    {"email": "david.brown@email.com",    "name": "Personal Account","card": "5213123456789016","month": 6,  "year": 30},
    {"email": "eva.martinez@email.com",   "name": "Checking",       "card": "5489123456789017","month": 2,  "year": 27},
    {"email": "eva.martinez@email.com",   "name": "Joint Account",  "card": "5489123456789018","month": 9,  "year": 29},
]

DEPOSITS = [
    {"email": "alice.johnson@email.com",  "account": "Main Checking",  "amount": 5000.00},
    {"email": "bob.smith@email.com",      "account": "Primary Account","amount": 2500.00},
    {"email": "carol.williams@email.com", "account": "Everyday Account","amount": 10000.00},
    {"email": "david.brown@email.com",    "account": "Personal Account","amount": 1200.00},
    {"email": "eva.martinez@email.com",   "account": "Checking",       "amount": 3500.00},
    {"email": "alice.johnson@email.com",  "account": "Savings",        "amount": 3000.00},
]

WITHDRAWALS = [
    {"email": "bob.smith@email.com",      "account": "Primary Account","amount": 400.00},
    {"email": "eva.martinez@email.com",   "account": "Checking",       "amount": 600.00},
    {"email": "alice.johnson@email.com",  "account": "Main Checking",  "amount": 200.00},
]

TRANSFERS = [
    {"from_email": "alice.johnson@email.com",  "from_account": "Main Checking",
     "to_email": "bob.smith@email.com",        "to_account": "Primary Account",   "amount": 50.00},
    {"from_email": "bob.smith@email.com",      "from_account": "Primary Account",
     "to_email": "carol.williams@email.com",   "to_account": "Everyday Account",  "amount": 200.00},
    {"from_email": "carol.williams@email.com", "from_account": "Everyday Account",
     "to_email": "david.brown@email.com",      "to_account": "Personal Account",  "amount": 350.00},
    {"from_email": "eva.martinez@email.com",   "from_account": "Checking",
     "to_email": "alice.johnson@email.com",    "to_account": "Main Checking",     "amount": 1200.00},
    {"from_email": "alice.johnson@email.com",  "from_account": "Main Checking",
     "to_email": "eva.martinez@email.com",     "to_account": "Joint Account",     "amount": 75.00},
    {"from_email": "david.brown@email.com",    "from_account": "Personal Account",
     "to_email": "bob.smith@email.com",        "to_account": "Primary Account",   "amount": 100.00},
]

tokens = {}
user_ids = {}
full_names = {}
account_ids = {}


def api(method, path, body=None, token=None):
    url = urljoin(GATEWAY + "/", path.lstrip("/"))
    data = json.dumps(body).encode("utf-8") if body is not None else None
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    req = Request(url, data=data, headers=headers, method=method)
    try:
        with urlopen(req) as resp:
            raw = resp.read().decode("utf-8")
            if raw:
                return {"status": resp.status, "body": json.loads(raw)}
            return {"status": resp.status, "body": None}
    except HTTPError as e:
        raw = e.read().decode("utf-8")
        try:
            body = json.loads(raw)
        except (json.JSONDecodeError, ValueError):
            body = raw
        return {"status": e.code, "body": body, "_error": True}
    except Exception as e:
        return {"status": 0, "body": str(e), "_error": True}


def post(path, body=None, token=None):
    return api("POST", path, body, token)


def get(path, token=None):
    return api("GET", path, None, token)


def phase(msg):
    print(f"\n{'=' * 70}")
    print(f"  {msg}")
    print(f"{'=' * 70}")


def step(msg):
    print(f"  → {msg}", end="", flush=True)


def ok(msg=""):
    s = f" {msg}" if msg else ""
    print(f" ✓{s}")


def fail(msg=""):
    s = f" {msg}" if msg else ""
    print(f" ✗{s}")


def register_users():
    phase("Phase 1: Registering Users")
    with open(CREDENTIALS_FILE, "w") as f:
        f.write("┌─────────────────────────────────────────────────────────────┐\n")
        f.write("│                    Bank App Credentials                    │\n")
        f.write("└─────────────────────────────────────────────────────────────┘\n\n")

    for u in USERS:
        step(f"Registering {u['firstName']} {u['lastName']} ({u['email']})...")
        resp = post("/auth/register", {
            "email": u["email"],
            "firstName": u["firstName"],
            "lastName": u["lastName"],
            "password": u["password"],
        })

        if resp.get("_error") and resp["status"] == 400:
            ok("already exists — logging in")
            resp = post("/auth/login", {
                "email": u["email"],
                "password": u["password"],
            })
            if resp.get("_error"):
                fail(f"login failed: HTTP {resp['status']}: {resp['body']}")
                continue
        elif resp.get("_error"):
            fail(f"HTTP {resp['status']}: {resp['body']}")
            continue
        else:
            ok()

        body = resp["body"]
        email = u["email"]
        tokens[email] = body["accessToken"]
        user_ids[email] = body["userId"]
        fname = f"{body.get('firstName', u['firstName'])} {body.get('lastName', u['lastName'])}"
        full_names[email] = fname

        with open(CREDENTIALS_FILE, "a") as f:
            f.write(f"User: {fname}\n")
            f.write(f"  Email:    {email}\n")
            f.write(f"  Password: {u['password']}\n")
            f.write(f"  User ID:  {body['userId']}\n\n")

    ok(f"{len(USERS)} users registered / logged in")


def create_accounts():
    phase("Phase 2: Creating Accounts")
    for a in ACCOUNTS:
        email = a["email"]
        if email not in tokens:
            fail(f"No token for {email}, skipping account")
            continue
        step(f"Creating '{a['name']}' for {email}...")
        resp = post("/accounts", {
            "name": a["name"],
            "cardNumber": a["card"],
            "expiryMonth": a["month"],
            "expiryYear": a["year"],
            "initialBalance": 0,
        }, token=tokens[email])
        if resp.get("_error"):
            fail(f"HTTP {resp['status']}: {resp['body']}")
            continue
        ok()
        aid = resp["body"]["id"]
        account_ids[(email, a["name"])] = aid

        with open(CREDENTIALS_FILE, "a") as f:
            f.write(f"    Account: {a['name']} (ID: {aid})\n")

    ok(f"{len(ACCOUNTS)} accounts created")


def make_deposits():
    phase("Phase 3: Deposits (→ cash-deposited Kafka events)")
    for d in DEPOSITS:
        email = d["email"]
        key = (email, d["account"])
        if key not in account_ids:
            fail(f"Account '{d['account']}' for {email} not found")
            continue
        aid = account_ids[key]
        step(f"Depositing ${d['amount']:,.2f} into {d['account']} ({email})...")
        resp = post(f"/accounts/{aid}/deposit", {
            "amount": d["amount"],
            "idempotencyKey": str(uuid.uuid4()),
        }, token=tokens[email])
        if resp.get("_error"):
            fail(f"HTTP {resp['status']}: {resp['body']}")
            continue
        ok(resp["body"].get("status", ""))
        time.sleep(0.3)

    ok(f"{len(DEPOSITS)} deposits completed")


def make_withdrawals():
    phase("Phase 4: Withdrawals (→ cash-withdrawn Kafka events)")
    for w in WITHDRAWALS:
        email = w["email"]
        key = (email, w["account"])
        if key not in account_ids:
            fail(f"Account '{w['account']}' for {email} not found")
            continue
        aid = account_ids[key]
        step(f"Withdrawing ${w['amount']:,.2f} from {w['account']} ({email})...")
        resp = post(f"/accounts/{aid}/withdraw", {
            "amount": w["amount"],
            "idempotencyKey": str(uuid.uuid4()),
        }, token=tokens[email])
        if resp.get("_error"):
            fail(f"HTTP {resp['status']}: {resp['body']}")
            continue
        ok(resp["body"].get("status", ""))
        time.sleep(0.3)

    ok(f"{len(WITHDRAWALS)} withdrawals completed")


def make_transfers():
    phase("Phase 5: Transfers (→ full Kafka saga)")
    for idx, t in enumerate(TRANSFERS, 1):
        from_key = (t["from_email"], t["from_account"])
        to_key = (t["to_email"], t["to_account"])
        if from_key not in account_ids:
            fail(f"Sender account '{t['from_account']}' not found")
            continue
        if to_key not in account_ids:
            fail(f"Recipient account '{t['to_account']}' not found")
            continue
        sender_id = account_ids[from_key]
        recipient_id = account_ids[to_key]
        step(f"[{idx}] ${t['amount']:,.2f}: {t['from_email']} → {t['to_email']}...")
        resp = post("/transfers", {
            "senderAccountId": sender_id,
            "recipientAccountId": recipient_id,
            "amount": t["amount"],
            "idempotencyKey": str(uuid.uuid4()),
        }, token=tokens[t["from_email"]])
        if resp.get("_error"):
            fail(f"HTTP {resp['status']}: {resp['body']}")
            continue
        tid = resp["body"]["id"]
        ok(f"PENDING (ID: {tid[:8]}…)")

        if resp["body"]["status"] == "PENDING":
            step(f"    Waiting for completion...")
            for _ in range(30):
                time.sleep(1)
                tr = get(f"/transfers/{tid}", token=tokens[t["from_email"]])
                if tr.get("_error"):
                    continue
                s = tr["body"]["status"]
                if s in ("COMPLETED", "FAILED"):
                    ok(s)
                    break
            else:
                fail("timeout (may still be processing)")

    ok(f"{len(TRANSFERS)} transfers processed")


def failed_operations():
    phase("Phase 6: Failed Operations (→ debit-failed & transfer-failed)")
    david_email = "david.brown@email.com"
    alice_email = "alice.johnson@email.com"
    david_acct = account_ids.get((david_email, "Personal Account"))
    alice_main = account_ids.get((alice_email, "Main Checking"))

    if david_acct and alice_main:
        step("Transfer $9,999 from David (balance ~$850) → should fail with insufficient funds...")
        resp = post("/transfers", {
            "senderAccountId": david_acct,
            "recipientAccountId": alice_main,
            "amount": 9999.00,
            "idempotencyKey": str(uuid.uuid4()),
        }, token=tokens[david_email])
        if resp.get("_error"):
            fail(f"HTTP {resp['status']}: {resp['body']}")
        else:
            tid = resp["body"]["id"]
            ok("initiated")
            for _ in range(30):
                time.sleep(1)
                tr = get(f"/transfers/{tid}", token=tokens[david_email])
                if tr.get("_error"):
                    continue
                s = tr["body"]["status"]
                if s in ("COMPLETED", "FAILED"):
                    ok(f"Final status: {s}")
                    break
            else:
                fail("timeout")

    step("Attempting withdrawal of $999,999 from Bob (balance ~$1,700) → should fail...")
    bob_email = "bob.smith@email.com"
    bob_acct = account_ids.get((bob_email, "Primary Account"))
    if bob_acct:
        resp = post(f"/accounts/{bob_acct}/withdraw", {
            "amount": 999999.00,
            "idempotencyKey": str(uuid.uuid4()),
        }, token=tokens[bob_email])
        if resp.get("_error"):
            ok(f"correctly rejected with HTTP {resp['status']}")
        else:
            ok(f"unexpectedly {resp['body'].get('status', '')}")

    ok("Failure scenarios tested")


def summary():
    phase("Phase 7: Summary")
    print(f"  Users registered:        {len(USERS)}")
    print(f"  Accounts created:        {len(ACCOUNTS)}")
    print(f"  Deposits made:           {len(DEPOSITS)}")
    print(f"  Withdrawals made:        {len(WITHDRAWALS)}")
    print(f"  Transfers attempted:     {len(TRANSFERS) + 1}")
    print(f"  Total API calls:         ~{len(USERS) + len(ACCOUNTS) + len(DEPOSITS) + len(WITHDRAWALS) + len(TRANSFERS) + 4}")
    print()

    print(f"  Final Balances:")
    for email in sorted(full_names):
        name = full_names[email]
        for (e, acct_name), aid in sorted(account_ids.items()):
            if e == email:
                resp = get(f"/accounts/{aid}/balance", token=tokens[email])
                if not resp.get("_error"):
                    bal = resp["body"]["balance"]
                    status_r = get(f"/accounts/{aid}", token=tokens[email])
                    status = status_r["body"]["status"] if not status_r.get("_error") else "?"
                    print(f"    {name:20s}  {acct_name:20s}  ${bal:>8,.2f}  [{status}]")

    print()
    print(f"  Credentials saved to: {CREDENTIALS_FILE}")
    print(f"  Check Kafka topics & Mailhog (http://localhost:8025) for all events!")


def health_check():
    step("Checking gateway connectivity...")
    try:
        resp = post("/auth/login", {"email": "health@check.test", "password": "nope"})
        if resp.get("_error"):
            if resp["status"] in (400, 401, 403):
                ok("gateway is up")
                return True
            fail(f"gateway returned HTTP {resp['status']}")
            return False
        ok("gateway is up")
        return True
    except Exception as e:
        fail(f"cannot reach gateway at {GATEWAY}: {e}")
        return False


def main():
    print("┌─────────────────────────────────────────────────────────────┐")
    print("│              Bank App — Database Seeder                     │")
    print("│  Calls REST API → produces real Kafka messages             │")
    print("└─────────────────────────────────────────────────────────────┘")
    print(f"  Gateway: {GATEWAY}")
    print()

    if not health_check():
        sys.exit(1)

    register_users()
    create_accounts()
    make_deposits()
    make_withdrawals()
    make_transfers()
    failed_operations()
    summary()


if __name__ == "__main__":
    main()
