"""LightGBM scorer that turns a ScoreRequest into a fraud probability."""

from __future__ import annotations

import json
from dataclasses import dataclass
from pathlib import Path

import lightgbm as lgb
import numpy as np

from app.schemas import ScoreRequest

# Human-readable names used in model reasons. The keys are the exact
# feature names stored in metadata.json and consumed by the trained model.
FEATURE_LABELS: dict[str, str] = {
    "amount": "transfer amount",
    "sender_balance_before": "sender balance",
    "amount_to_balance_ratio": "amount relative to sender balance",
    "hour_of_day": "hour of day",
    "day_of_week": "day of week",
    "tx_count_last_24h": "transfers in the last 24h",
    "distinct_recipients_last_24h": "distinct recipients in the last 24h",
    "amount_to_avg_ratio": "amount relative to 30-day average",
    "has_history": "sender history",
    "is_new_recipient": "new recipient",
    "recipient_balance_before": "recipient balance",
}

REQUIRED_METADATA_KEYS = {
    "model_version",
    "threshold",
    "features",
    "metrics",
    "trained_at",
    "dataset_rows",
    "dataset",
}

TOP_FEATURES_LIMIT = 3


@dataclass(frozen=True)
class ModelPrediction:
    """Model output for one request."""

    score: float
    top_features: list[tuple[str, float]]


class ModelScorer:
    """Loads a LightGBM text model plus its metadata and scores requests."""

    def __init__(
        self,
        booster: lgb.Booster,
        metadata: dict,
    ) -> None:
        self._booster = booster
        self.metadata = metadata
        self.model_version: str = metadata["model_version"]
        self.threshold: float = float(metadata["threshold"])
        self.features: list[str] = list(metadata["features"])
        self.metrics: dict = metadata["metrics"]
        self.dataset: str = metadata["dataset"]
        self.dataset_rows: int = int(metadata["dataset_rows"])
        self.trained_at: str = metadata["trained_at"]

    @classmethod
    def load(cls, model_path: str, metadata_path: str) -> "ModelScorer":
        """Load the model and metadata, validating the feature contract."""
        metadata = json.loads(Path(metadata_path).read_text(encoding="utf-8"))

        missing = REQUIRED_METADATA_KEYS - set(metadata)
        if missing:
            raise ValueError(f"metadata.json is missing keys: {sorted(missing)}")

        features = list(metadata["features"])
        unknown = set(features) - set(FEATURE_LABELS)
        if unknown:
            raise ValueError(f"metadata.json has unknown features: {sorted(unknown)}")
        missing_features = set(FEATURE_LABELS) - set(features)
        if missing_features:
            raise ValueError(
                f"metadata.json is missing features: {sorted(missing_features)}"
            )

        booster = lgb.Booster(model_file=model_path)
        model_features = booster.feature_name()
        if model_features != features:
            raise ValueError(
                "model feature order does not match metadata.json: "
                f"{model_features} != {features}"
            )

        return cls(booster=booster, metadata=metadata)

    def build_features(self, req: ScoreRequest) -> list[float]:
        """Build the feature vector in metadata order, without NaN/inf."""
        amount = float(req.amount)
        sender_balance = float(req.sender_balance)

        # A zero balance would divide by zero; 1.0 keeps the ratio finite.
        amount_to_balance_ratio = amount / max(sender_balance, 1.0)

        average = req.avg_amount_last_30d
        has_history = average is not None and float(average) > 0.0
        amount_to_avg_ratio = amount / float(average) if has_history else 1.0

        values = {
            "amount": amount,
            "sender_balance_before": sender_balance,
            "amount_to_balance_ratio": amount_to_balance_ratio,
            "hour_of_day": float(req.hour_of_day),
            "day_of_week": float(req.day_of_week),
            "tx_count_last_24h": float(req.tx_count_last_24h),
            "distinct_recipients_last_24h": float(req.distinct_recipients_last_24h),
            "amount_to_avg_ratio": amount_to_avg_ratio,
            "has_history": 1.0 if has_history else 0.0,
            "is_new_recipient": 1.0 if req.is_new_recipient else 0.0,
            "recipient_balance_before": float(req.recipient_balance),
        }
        return [values[name] for name in self.features]

    def score(self, req: ScoreRequest) -> ModelPrediction:
        """Return the fraud probability and strongest positive contributions."""
        row = np.asarray([self.build_features(req)], dtype=np.float64)

        score = float(self._booster.predict(row)[0])

        # pred_contrib=True returns one SHAP contribution per feature plus a
        # final bias term, so the last column is dropped.
        contributions = self._booster.predict(row, pred_contrib=True)[0]
        positive = [
            (name, float(value))
            for name, value in zip(self.features, contributions[:-1])
            if value > 0.0
        ]
        positive.sort(key=lambda item: item[1], reverse=True)

        return ModelPrediction(
            score=score,
            top_features=positive[:TOP_FEATURES_LIMIT],
        )
