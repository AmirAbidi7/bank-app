"""Tests for the LightGBM model scorer and its metadata contract."""

import json
import math
from pathlib import Path

import pytest

from app.model import FEATURE_LABELS, ModelScorer
from app.schemas import ScoreRequest

MODEL_DIR = Path(__file__).resolve().parents[1] / "model"

REQUIRED_METADATA_KEYS = {
    "model_version",
    "threshold",
    "features",
    "metrics",
    "trained_at",
    "dataset_rows",
    "dataset",
}

REQUIRED_METRIC_KEYS = {"auc", "precision", "recall", "f1"}


@pytest.fixture(scope="module")
def metadata() -> dict:
    with (MODEL_DIR / "metadata.json").open() as handle:
        return json.load(handle)


@pytest.fixture(scope="module")
def scorer() -> ModelScorer:
    return ModelScorer.load(
        str(MODEL_DIR / "model.txt"), str(MODEL_DIR / "metadata.json")
    )


def make_request(**overrides) -> ScoreRequest:
    """A small, low-risk transfer that triggers no rule."""
    defaults = dict(
        transfer_id="11111111-1111-1111-1111-111111111111",
        sender_account_id="22222222-2222-2222-2222-222222222222",
        recipient_account_id="33333333-3333-3333-3333-333333333333",
        amount=50.0,
        sender_balance=5000.0,
        sender_account_age_days=400,
        hour_of_day=14,
        day_of_week=2,
        tx_count_last_24h=1,
        distinct_recipients_last_24h=1,
        avg_amount_last_30d=120.0,
        is_new_recipient=False,
        recipient_balance=250.0,
    )
    defaults.update(overrides)
    return ScoreRequest(**defaults)


HIGH_RISK = dict(
    amount=9500.0,
    sender_balance=9600.0,
    sender_account_age_days=1,
    hour_of_day=2,
    day_of_week=0,
    tx_count_last_24h=12,
    distinct_recipients_last_24h=9,
    avg_amount_last_30d=20.0,
    is_new_recipient=True,
    recipient_balance=0.0,
)


def test_metadata_describes_a_paysim_trained_model(metadata):
    assert REQUIRED_METADATA_KEYS <= set(metadata)
    assert metadata["dataset"] == "paysim"
    assert metadata["dataset_rows"] > 100_000
    assert metadata["source_rows"] > 1_000_000
    assert REQUIRED_METRIC_KEYS <= set(metadata["metrics"])


def test_scorer_loads_metadata_and_feature_order(metadata, scorer):
    assert scorer.model_version == metadata["model_version"]
    assert scorer.threshold == metadata["threshold"]
    assert scorer.features == metadata["features"]
    assert set(FEATURE_LABELS) == set(scorer.features)


@pytest.mark.parametrize("overrides", [{}, HIGH_RISK])
def test_score_is_a_probability_in_the_unit_interval(scorer, overrides):
    prediction = scorer.score(make_request(**overrides))
    assert 0.0 <= prediction.score <= 1.0
    assert math.isfinite(prediction.score)


def test_missing_average_amount_uses_safe_defaults(scorer):
    request = make_request(avg_amount_last_30d=None)
    features = scorer.build_features(request)
    assert all(math.isfinite(value) for value in features)

    by_name = dict(zip(scorer.features, features))
    assert by_name["has_history"] == 0.0
    assert by_name["amount_to_avg_ratio"] == 1.0


def test_zero_sender_balance_does_not_produce_infinities(scorer):
    request = make_request(amount=900.0, sender_balance=0.0)
    features = scorer.build_features(request)
    assert all(math.isfinite(value) for value in features)


def test_high_risk_vector_scores_above_low_risk(scorer):
    low = scorer.score(make_request())
    high = scorer.score(make_request(**HIGH_RISK))
    assert high.score > low.score


def test_high_risk_vector_produces_positive_top_features(scorer):
    prediction = scorer.score(make_request(**HIGH_RISK))
    assert prediction.top_features
    assert len(prediction.top_features) <= 3
    names = [name for name, _ in prediction.top_features]
    assert set(names) <= set(scorer.features)
    contributions = [contribution for _, contribution in prediction.top_features]
    assert all(contribution > 0.0 for contribution in contributions)
    assert contributions == sorted(contributions, reverse=True)


def test_high_risk_vector_crosses_the_tuned_threshold(scorer):
    prediction = scorer.score(make_request(**HIGH_RISK))
    assert prediction.score >= scorer.threshold
