# Fraud Detection

## Overview

Transfers are screened by the `fraud-service` (FastAPI + LightGBM) before a debit is applied.
The transaction service aggregates a `FraudFeatures` payload from account history and calls
`POST /score` on the fraud service. Any triggered reason (deterministic rule or model) results in
a `FRAUD_BLOCKED` transaction and an account flagged `UNDER_REVIEW`.

- Fraud service: `http://localhost:8085` (internal; not exposed through the gateway)
- Transaction service fallback: local absolute-cap check (`fraud.fallback.absolute-cap`) when the
  fraud service is unreachable

## Setup

1. Start the stack: `docker compose up --build -d` (from the repository root; includes the fraud
   service with a healthcheck).
2. The transaction service is configured with:
   - `FRAUD_SERVICE_URL=http://fraud-service:8085`
   - `ACCOUNT_SERVICE_URL=http://account-service:8081`
   - `ACCOUNT_SERVICE_API_KEY=${ACCOUNT_API_KEY:-dev-account-api-key}`

## Model

- Model: `paysim-lgbm-20261102T183100Z` (LightGBM trained on the PAYSIM synthetic dataset,
  532,909 transactions; AUC 0.9995, F1 0.994).
- Decision threshold: tuned on validation data.
- Artifacts live in `backend/fraud-service/model/` (`model.txt`, `metadata.json`, `metrics.json`).

To retrain, download the PAYSIM dataset from Kaggle and run the training entrypoint used for the
committed artifact (the `--synthetic` flag keeps CI independent of the download).

## Administration

- Admin credentials are seeded at startup: `ADMIN_EMAIL=admin@bank.local`,
  `ADMIN_PASSWORD=ChangeMe123!` (override via `ADMIN_EMAIL` / `ADMIN_PASSWORD` env vars).

## Demo

Run the end-to-end demo:

```bash
bash backend/scripts/fraud-demo.sh
```

The script registers a user, opens two accounts, submits a small (benign) transfer that completes,
then a 15,000 TND transfer that is blocked, asserts the account is flagged `UNDER_REVIEW`, and lets
the admin clear the review.
