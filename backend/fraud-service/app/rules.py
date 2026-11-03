"""Deterministic fraud rules evaluated before (and alongside) the model."""

from app.config import RuleConfig
from app.schemas import Reason, ScoreRequest


def _fmt(value: float) -> str:
    """Format a monetary value without trailing .0 noise."""
    if float(value).is_integer():
        return str(int(value))
    return f"{value:,.2f}"


def evaluate_rules(req: ScoreRequest, cfg: RuleConfig) -> list[Reason]:
    """Return one Reason per triggered rule, in evaluation order."""
    reasons: list[Reason] = []

    if req.amount >= cfg.absolute_cap:
        reasons.append(
            Reason(
                code="ABSOLUTE_CAP",
                message=(
                    f"Transfer amount {_fmt(req.amount)} TND reaches the "
                    f"absolute cap of {_fmt(cfg.absolute_cap)} TND."
                ),
            )
        )

    if (
        req.sender_balance > 0
        and req.amount >= cfg.drain_ratio * req.sender_balance
        and req.amount >= cfg.drain_min_amount
    ):
        reasons.append(
            Reason(
                code="BALANCE_DRAIN",
                message=(
                    f"Transfer amount {_fmt(req.amount)} TND drains at least "
                    f"{cfg.drain_ratio:.0%} of the sender balance "
                    f"{_fmt(req.sender_balance)} TND."
                ),
            )
        )

    if req.tx_count_last_24h >= cfg.velocity_max_count:
        reasons.append(
            Reason(
                code="VELOCITY",
                message=(
                    f"Sender has {req.tx_count_last_24h} transfers in the last "
                    f"24h (limit {cfg.velocity_max_count})."
                ),
            )
        )

    if req.distinct_recipients_last_24h >= cfg.distinct_recipients_max:
        reasons.append(
            Reason(
                code="DISTINCT_RECIPIENTS",
                message=(
                    f"Sender paid {req.distinct_recipients_last_24h} distinct "
                    f"recipients in the last 24h "
                    f"(limit {cfg.distinct_recipients_max})."
                ),
            )
        )

    if req.is_new_recipient and req.amount >= cfg.new_recipient_min_amount:
        reasons.append(
            Reason(
                code="NEW_RECIPIENT_LARGE",
                message=(
                    f"Transfer of {_fmt(req.amount)} TND to a first-time "
                    f"recipient (limit {_fmt(cfg.new_recipient_min_amount)} TND)."
                ),
            )
        )

    if (
        cfg.odd_hour_start <= req.hour_of_day <= cfg.odd_hour_end_inclusive
        and req.amount >= cfg.odd_hours_min_amount
    ):
        reasons.append(
            Reason(
                code="ODD_HOURS_LARGE",
                message=(
                    f"Transfer of {_fmt(req.amount)} TND at "
                    f"{req.hour_of_day:02d}:00 inside the "
                    f"high-risk 00-05 window."
                ),
            )
        )

    if (
        req.sender_account_age_days <= cfg.new_account_max_age_days
        and req.amount >= cfg.new_account_min_amount
    ):
        reasons.append(
            Reason(
                code="NEW_ACCOUNT_LARGE",
                message=(
                    f"Transfer of {_fmt(req.amount)} TND from an account only "
                    f"{req.sender_account_age_days} day(s) old "
                    f"(limit {cfg.new_account_max_age_days} days and "
                    f"{_fmt(cfg.new_account_min_amount)} TND)."
                ),
            )
        )

    return reasons
