"""Tunable rule thresholds with sane production defaults."""

from pydantic import BaseModel


class RuleConfig(BaseModel):
    """Thresholds for the deterministic fraud rules.

    A rule fires when its condition holds for a transfer; any fired rule
    means the transfer is blocked.
    """

    # Hard cap: any transfer at or above this amount is blocked outright.
    absolute_cap: float = 10_000.0
    # Balance drain: amount >= drain_ratio * balance AND >= drain_min_amount.
    # The minimum amount keeps the rule from firing on pennies drained
    # from an empty account (including a zero balance).
    drain_ratio: float = 0.8
    drain_min_amount: float = 1_000.0
    # Velocity: this is at least the nth transfer in a rolling 24h window.
    velocity_max_count: int = 4
    # Breadth: at least this many distinct recipients in the last 24h.
    distinct_recipients_max: int = 4
    # New recipient: large transfer to someone never paid before.
    new_recipient_min_amount: float = 3_000.0
    # Odd hours: 00:00-05:59 window with a large transfer.
    odd_hour_start: int = 0
    odd_hour_end_inclusive: int = 5
    odd_hours_min_amount: float = 2_000.0
    # New account: young account sending a large transfer.
    new_account_max_age_days: int = 7
    new_account_min_amount: float = 2_000.0
    # Score threshold reported while no ML model is loaded.
    score_threshold: float = 0.5
