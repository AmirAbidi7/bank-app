"""FastAPI application. Rules-only scoring until the ML model lands."""

from fastapi import FastAPI

from app.config import RuleConfig
from app.rules import evaluate_rules
from app.schemas import HealthResponse, ScoreRequest, ScoreResponse

MODEL_VERSION = "rules-only"

app = FastAPI(title="Fraud Service", version=MODEL_VERSION)

rule_config = RuleConfig()


@app.get("/health", response_model=HealthResponse)
def health() -> HealthResponse:
    return HealthResponse(status="ok", model_version=MODEL_VERSION)


@app.post("/score", response_model=ScoreResponse)
def score(req: ScoreRequest) -> ScoreResponse:
    reasons = evaluate_rules(req, rule_config)
    return ScoreResponse(
        decision="BLOCK" if reasons else "ALLOW",
        score=0.0,
        threshold=rule_config.score_threshold,
        model_version=MODEL_VERSION,
        reasons=reasons,
    )
