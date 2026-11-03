"""Tests for the deterministic fraud rules."""

import pytest

from app.config import RuleConfig
from app.rules import evaluate_rules
from app.schemas import ScoreRequest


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


CFG = RuleConfig()


def codes(reasons):
    return [r.code for r in reasons]


def test_small_normal_transfer_has_no_reasons():
    reasons = evaluate_rules(make_request(), CFG)
    assert reasons == []


def test_absolute_cap_triggers_at_or_above_10000():
    reasons = evaluate_rules(make_request(amount=10000.0), CFG)
    assert "ABSOLUTE_CAP" in codes(reasons)
    assert "10000" in reasons[0].message


def test_absolute_cap_not_triggered_below_10000():
    reasons = evaluate_rules(make_request(amount=9999.0), CFG)
    assert "ABSOLUTE_CAP" not in codes(reasons)


def test_balance_drain_triggers_at_80_percent_above_1000():
    # 80% of a 5,000 TND balance is 4,000 TND.
    reasons = evaluate_rules(make_request(amount=4000.0), CFG)
    assert "BALANCE_DRAIN" in codes(reasons)
    assert "4000" in reasons[0].message


def test_balance_drain_not_triggered_below_80_percent_or_under_1000():
    # 79% of 5,000 TND is 3,950 TND: no rule.
    assert "BALANCE_DRAIN" not in codes(evaluate_rules(make_request(amount=3950.0), CFG))
    # Drains 100% of a tiny balance but the amount is under the 1,000 TND floor.
    assert "BALANCE_DRAIN" not in codes(
        evaluate_rules(make_request(amount=500.0, sender_balance=500.0), CFG)
    )


def test_balance_drain_never_divides_by_zero_on_zero_balance():
    reasons = evaluate_rules(make_request(amount=900.0, sender_balance=0.0), CFG)
    assert "BALANCE_DRAIN" not in codes(reasons)


@pytest.mark.parametrize(
    "prior_count",
    [4, 7],
)
def test_velocity_triggers_at_4_transactions_in_24h(prior_count):
    reasons = evaluate_rules(
        make_request(tx_count_last_24h=prior_count), CFG
    )
    assert "VELOCITY" in codes(reasons)
    assert str(prior_count) in reasons[0].message


def test_velocity_not_triggered_at_3_transactions():
    reasons = evaluate_rules(make_request(tx_count_last_24h=3), CFG)
    assert "VELOCITY" not in codes(reasons)


def test_distinct_recipients_triggers_at_4_in_24h():
    reasons = evaluate_rules(make_request(distinct_recipients_last_24h=4), CFG)
    assert "DISTINCT_RECIPIENTS" in codes(reasons)
    assert "4" in reasons[0].message


def test_distinct_recipients_not_triggered_at_3():
    reasons = evaluate_rules(make_request(distinct_recipients_last_24h=3), CFG)
    assert "DISTINCT_RECIPIENTS" not in codes(reasons)


def test_new_recipient_triggers_at_3000():
    reasons = evaluate_rules(
        make_request(is_new_recipient=True, amount=3000.0), CFG
    )
    assert "NEW_RECIPIENT_LARGE" in codes(reasons)
    assert "3000" in reasons[0].message


def test_new_recipient_not_triggered_below_3000_or_known_recipient():
    assert "NEW_RECIPIENT_LARGE" not in codes(
        evaluate_rules(make_request(is_new_recipient=True, amount=2999.0), CFG)
    )
    assert "NEW_RECIPIENT_LARGE" not in codes(
        evaluate_rules(make_request(is_new_recipient=False, amount=5000.0), CFG)
    )


@pytest.mark.parametrize("hour", [0, 3, 5])
def test_odd_hours_triggers_between_00_and_05_above_2000(hour):
    reasons = evaluate_rules(
        make_request(hour_of_day=hour, amount=2000.0), CFG
    )
    assert "ODD_HOURS_LARGE" in codes(reasons)


def test_odd_hours_not_triggered_outside_window_or_below_2000():
    # Hour 6 is outside 00-05.
    assert "ODD_HOURS_LARGE" not in codes(
        evaluate_rules(make_request(hour_of_day=6, amount=5000.0), CFG)
    )
    # Night, but a small amount.
    assert "ODD_HOURS_LARGE" not in codes(
        evaluate_rules(make_request(hour_of_day=2, amount=1999.0), CFG)
    )


def test_new_account_triggers_within_7_days_above_2000():
    reasons = evaluate_rules(
        make_request(sender_account_age_days=7, amount=2000.0), CFG
    )
    assert "NEW_ACCOUNT_LARGE" in codes(reasons)


def test_new_account_not_triggered_after_7_days_or_below_2000():
    assert "NEW_ACCOUNT_LARGE" not in codes(
        evaluate_rules(make_request(sender_account_age_days=8, amount=5000.0), CFG)
    )
    assert "NEW_ACCOUNT_LARGE" not in codes(
        evaluate_rules(make_request(sender_account_age_days=2, amount=1999.0), CFG)
    )


def test_multiple_rules_can_fire_together():
    reasons = evaluate_rules(
        make_request(amount=15000.0, tx_count_last_24h=6), CFG
    )
    assert "ABSOLUTE_CAP" in codes(reasons)
    assert "VELOCITY" in codes(reasons)
