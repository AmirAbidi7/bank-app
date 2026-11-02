"""Tests for the rules-only Fraud Service API."""

from fastapi.testclient import TestClient

from app.main import app


client = TestClient(app)


def score_payload(**overrides) -> dict:
    """A small, low-risk transfer that triggers no rule."""
    payload = {
        "transfer_id": "11111111-1111-1111-1111-111111111111",
        "sender_account_id": "22222222-2222-2222-2222-222222222222",
        "recipient_account_id": "33333333-3333-3333-3333-333333333333",
        "amount": 50.0,
        "sender_balance": 5000.0,
        "sender_account_age_days": 400,
        "hour_of_day": 14,
        "day_of_week": 2,
        "tx_count_last_24h": 1,
        "distinct_recipients_last_24h": 1,
        "avg_amount_last_30d": 120.0,
        "is_new_recipient": False,
        "recipient_balance": 250.0,
    }
    payload.update(overrides)
    return payload


def test_health_returns_ok_with_rules_only_version():
    response = client.get("/health")
    assert response.status_code == 200
    assert response.json() == {"status": "ok", "model_version": "rules-only"}


def test_score_allows_small_normal_transfer():
    response = client.post("/score", json=score_payload())
    assert response.status_code == 200
    body = response.json()
    assert body["decision"] == "ALLOW"
    assert body["score"] == 0.0
    assert body["reasons"] == []
    assert body["model_version"] == "rules-only"
    assert isinstance(body["threshold"], float)


def test_score_blocks_over_the_absolute_cap_and_returns_reasons():
    response = client.post("/score", json=score_payload(amount=15000.0))
    assert response.status_code == 200
    body = response.json()
    assert body["decision"] == "BLOCK"
    assert len(body["reasons"]) >= 1
    first = body["reasons"][0]
    assert set(first.keys()) == {"code", "message"}
    assert any("10000" in r["message"] for r in body["reasons"])


def test_score_rejects_a_body_missing_required_fields():
    response = client.post("/score", json={"transfer_id": "abc"})
    assert response.status_code == 422


def test_score_accepts_null_average_amount():
    """A sender with no 30-day history means avg_amount_last_30d is null."""
    response = client.post("/score", json=score_payload(avg_amount_last_30d=None))
    assert response.status_code == 200
    assert response.json()["decision"] == "ALLOW"
