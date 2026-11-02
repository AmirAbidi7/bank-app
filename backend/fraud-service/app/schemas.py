"""Request and response schemas for the fraud scoring API.

Field names use snake_case because they cross the Java/Python boundary
and the transaction service annotates its records with @JsonProperty.
"""

from typing import Literal, Optional

from pydantic import BaseModel, Field


class ScoreRequest(BaseModel):
    """Feature vector for one transfer, built by the transaction service."""

    transfer_id: str
    sender_account_id: str
    recipient_account_id: str
    amount: float = Field(ge=0)
    sender_balance: float = Field(ge=0)
    sender_account_age_days: int = Field(ge=0)
    hour_of_day: int = Field(ge=0, le=23)
    day_of_week: int = Field(ge=0, le=6)
    tx_count_last_24h: int = Field(ge=0)
    distinct_recipients_last_24h: int = Field(ge=0)
    avg_amount_last_30d: Optional[float] = None
    is_new_recipient: bool
    recipient_balance: float = Field(ge=0)


class Reason(BaseModel):
    """One triggered rule, with a human-readable message."""

    code: str
    message: str


class ScoreResponse(BaseModel):
    decision: Literal["ALLOW", "BLOCK"]
    score: float
    threshold: float
    model_version: str
    reasons: list[Reason]


class HealthResponse(BaseModel):
    status: str
    model_version: str
