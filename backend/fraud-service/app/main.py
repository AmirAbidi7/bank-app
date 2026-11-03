"""FastAPI application combining deterministic rules with the ML model."""

from pathlib import Path

from fastapi import FastAPI

from app.config import RuleConfig
from app.model import FEATURE_LABELS, ModelScorer
from app.rules import evaluate_rules
from app.schemas import HealthResponse, Reason, ScoreRequest, ScoreResponse

MODEL_DIR = Path(__file__).resolve().parents[1] / "model"

scorer = ModelScorer.load(
    str(MODEL_DIR / "model.txt"),
    str(MODEL_DIR / "metadata.json"),
)

app = FastAPI(title="Fraud Service", version=scorer.model_version)

rule_config = RuleConfig()


def _model_reason(
    score: float,
    threshold: float,
    top_features: list[tuple[str, float]],
) -> Reason:
    """Build the single model reason, naming the strongest risk factors."""
    if top_features:
        factors = ", ".join(
            f"{FEATURE_LABELS[name]} (+{contribution:.2f})"
            for name, contribution in top_features
        )
        message = (
            f"Model score {score:.2f} is at or above the tuned threshold "
            f"{threshold:.2f}; strongest risk factors: {factors}."
        )
    else:
        message = (
            f"Model score {score:.2f} is at or above the tuned threshold "
            f"{threshold:.2f}."
        )
    return Reason(code="MODEL_HIGH_RISK", message=message)


@app.get("/health", response_model=HealthResponse)
def health() -> HealthResponse:
    return HealthResponse(status="ok", model_version=scorer.model_version)


@app.post("/score", response_model=ScoreResponse)
def score(req: ScoreRequest) -> ScoreResponse:
    model_prediction = scorer.score(req)

    reasons = evaluate_rules(req, rule_config)
    if model_prediction.score >= scorer.threshold:
        reasons.append(
            _model_reason(
                model_prediction.score,
                scorer.threshold,
                model_prediction.top_features,
            )
        )

    return ScoreResponse(
        decision="BLOCK" if reasons else "ALLOW",
        score=model_prediction.score,
        threshold=scorer.threshold,
        model_version=scorer.model_version,
        reasons=reasons,
    )
