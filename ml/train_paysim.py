"""Train the PaySim transfer-fraud model and write serving artifacts.

The serving contract in ``backend/fraud-service`` consumes the 11 features
listed in ``FEATURES``. Training and serving must compute them the same way:

* ``tx_count_last_24h`` counts *prior* transfers by the same sender in the
  last 24 hours, excluding the current transfer.
* ``distinct_recipients_last_24h`` counts distinct recipients among those
  prior transfers.
* ``amount_to_avg_ratio`` uses the mean amount of prior transfers in the
  last 30 days; with no history it defaults to 1.0 and ``has_history`` to 0.

Usage (real data):
    python ml/train_paysim.py \
        --data ml/data/PS_20174392719_1491204439457_log.csv \
        --out backend/fraud-service/model

Usage (deterministic CI smoke test):
    python ml/train_paysim.py --synthetic --out /tmp/fraud-model
"""

from __future__ import annotations

import argparse
import json
from collections import Counter, deque
from datetime import datetime, timezone
from pathlib import Path

import numpy as np
import pandas as pd
from lightgbm import LGBMClassifier
from sklearn.metrics import (
    f1_score,
    precision_recall_curve,
    precision_score,
    recall_score,
    roc_auc_score,
)

FEATURES = [
    "amount",
    "sender_balance_before",
    "amount_to_balance_ratio",
    "hour_of_day",
    "day_of_week",
    "tx_count_last_24h",
    "distinct_recipients_last_24h",
    "amount_to_avg_ratio",
    "has_history",
    "is_new_recipient",
    "recipient_balance_before",
]

MIN_RECALL = 0.8
HOURS_PER_DAY = 24
HOURS_PER_30_DAYS = 30 * HOURS_PER_DAY
SOURCE_COLUMNS = [
    "step",
    "type",
    "amount",
    "nameOrig",
    "oldbalanceOrg",
    "nameDest",
    "oldbalanceDest",
    "isFraud",
]


def load_paysim(path: str) -> tuple[pd.DataFrame, int]:
    """Read PaySim, keep only TRANSFER rows, and sort by time."""
    raw = pd.read_csv(
        path,
        usecols=SOURCE_COLUMNS,
        dtype={"step": "int64", "type": "string", "isFraud": "int8"},
    )
    source_rows = len(raw)
    transfers = raw.loc[raw["type"] == "TRANSFER"].copy()
    del raw
    transfers = transfers.sort_values("step", kind="mergesort").reset_index(drop=True)
    return transfers, source_rows


def build_synthetic(rows: int = 5000, seed: int = 42) -> pd.DataFrame:
    """Create a small, deterministic dataset with a learnable fraud signal."""
    rng = np.random.default_rng(seed)

    step = rng.integers(1, 30 * HOURS_PER_DAY, rows, dtype=np.int64)
    sender_ids = rng.integers(0, 400, rows)
    recipient_ids = rng.integers(0, 1200, rows)
    amount = np.round(rng.lognormal(mean=6.0, sigma=1.3, size=rows), 2)
    sender_balance = np.round(amount * rng.uniform(0.1, 6.0, size=rows), 2)
    recipient_balance = np.round(
        rng.lognormal(mean=5.0, sigma=1.2, size=rows), 2
    )

    balance_ratio = amount / np.maximum(sender_balance, 1.0)
    odd_hour = step % HOURS_PER_DAY < 6
    large_amount = amount > np.quantile(amount, 0.8)
    risk = (
        2.0 * balance_ratio
        + 1.5 * odd_hour
        + 1.0 * large_amount
        + rng.normal(0.0, 0.3, rows)
    )
    is_fraud = (risk >= np.quantile(risk, 0.94)).astype(np.int8)

    return pd.DataFrame(
        {
            "step": step,
            "type": "TRANSFER",
            "amount": amount,
            "nameOrig": [f"C{value}" for value in sender_ids],
            "oldbalanceOrg": sender_balance,
            "nameDest": [f"M{value}" for value in recipient_ids],
            "oldbalanceDest": recipient_balance,
            "isFraud": is_fraud,
        }
    )


def engineer_features(df: pd.DataFrame) -> pd.DataFrame:
    """Compute the serving features using only information available before
    the current transfer."""
    steps = df["step"].to_numpy()
    senders = df["nameOrig"].to_numpy()
    recipients = df["nameDest"].to_numpy()
    amounts = df["amount"].to_numpy(dtype=np.float64)

    rows = len(df)
    tx_count = np.zeros(rows, dtype=np.int32)
    distinct_recipients = np.zeros(rows, dtype=np.int32)
    amount_to_avg = np.ones(rows, dtype=np.float64)
    has_history = np.zeros(rows, dtype=np.int8)
    is_new_recipient = np.zeros(rows, dtype=np.int8)

    recent_transfers: dict[str, deque[tuple[int, str]]] = {}
    recipient_counts: dict[str, Counter] = {}
    amount_windows: dict[str, deque[tuple[int, float]]] = {}
    amount_sums: dict[str, float] = {}
    seen_recipients: dict[str, set[str]] = {}

    for index in range(rows):
        sender = senders[index]
        recipient = recipients[index]
        step = int(steps[index])
        amount = float(amounts[index])

        recent = recent_transfers.setdefault(sender, deque())
        counts = recipient_counts.setdefault(sender, Counter())
        while recent and recent[0][0] < step - HOURS_PER_DAY:
            _, expired_recipient = recent.popleft()
            counts[expired_recipient] -= 1
            if counts[expired_recipient] == 0:
                del counts[expired_recipient]

        tx_count[index] = len(recent)
        distinct_recipients[index] = len(counts)

        amount_window = amount_windows.setdefault(sender, deque())
        amount_sum = amount_sums.get(sender, 0.0)
        while amount_window and amount_window[0][0] < step - HOURS_PER_30_DAYS:
            _, expired_amount = amount_window.popleft()
            amount_sum -= expired_amount
        if amount_window and amount_sum > 0.0:
            average = amount_sum / len(amount_window)
            amount_to_avg[index] = amount / average
            has_history[index] = 1

        seen = seen_recipients.setdefault(sender, set())
        is_new_recipient[index] = 0 if recipient in seen else 1

        # The current transfer becomes history only after its features are built.
        recent.append((step, recipient))
        counts[recipient] += 1
        amount_window.append((step, amount))
        amount_sums[sender] = amount_sum + amount
        seen.add(recipient)

    features = pd.DataFrame(
        {
            "amount": amounts,
            "sender_balance_before": df["oldbalanceOrg"].to_numpy(
                dtype=np.float64
            ),
            "amount_to_balance_ratio": amounts
            / np.maximum(df["oldbalanceOrg"].to_numpy(dtype=np.float64), 1.0),
            "hour_of_day": (steps % HOURS_PER_DAY).astype(np.float64),
            "day_of_week": ((steps // HOURS_PER_DAY) % 7).astype(np.float64),
            "tx_count_last_24h": tx_count.astype(np.float64),
            "distinct_recipients_last_24h": distinct_recipients.astype(np.float64),
            "amount_to_avg_ratio": amount_to_avg,
            "has_history": has_history.astype(np.float64),
            "is_new_recipient": is_new_recipient.astype(np.float64),
            "recipient_balance_before": df["oldbalanceDest"].to_numpy(
                dtype=np.float64
            ),
        }
    )
    features["isFraud"] = df["isFraud"].to_numpy(dtype=np.int8)
    return features


def choose_threshold(
    labels: np.ndarray, probabilities: np.ndarray
) -> tuple[float, dict[str, float]]:
    """Maximise F1 subject to recall >= MIN_RECALL."""
    precision, recall, thresholds = precision_recall_curve(labels, probabilities)
    denominator = precision[:-1] + recall[:-1]
    f1 = np.divide(
        2.0 * precision[:-1] * recall[:-1],
        denominator,
        out=np.zeros_like(denominator),
        where=denominator > 0.0,
    )

    eligible = recall[:-1] >= MIN_RECALL
    if eligible.any():
        index = int(np.argmax(np.where(eligible, f1, -1.0)))
    else:  # Defensive fallback: keep the operating point with the most recall.
        index = int(np.argmax(recall[:-1]))

    threshold = float(thresholds[index])
    predicted = probabilities >= threshold
    metrics = {
        "auc": float(roc_auc_score(labels, probabilities)),
        "precision": float(precision_score(labels, predicted, zero_division=0)),
        "recall": float(recall_score(labels, predicted, zero_division=0)),
        "f1": float(f1_score(labels, predicted, zero_division=0)),
    }
    return threshold, metrics


def train(
    df: pd.DataFrame, source_rows: int, dataset: str
) -> tuple[LGBMClassifier, dict, dict]:
    engineered = engineer_features(df)

    # engineer_features drops the raw step column, so split on the source frame.
    split_step = float(df["step"].quantile(0.8))
    train_mask = df["step"] < split_step
    train_frame = engineered.loc[train_mask.to_numpy()]
    test_frame = engineered.loc[~train_mask.to_numpy()]

    if train_frame.empty or test_frame.empty:
        raise ValueError("temporal split produced an empty train or test set")
    if train_frame["isFraud"].nunique() < 2 or test_frame["isFraud"].nunique() < 2:
        raise ValueError("temporal split needs both classes in train and test")

    x_train = train_frame[FEATURES]
    y_train = train_frame["isFraud"].to_numpy()
    x_test = test_frame[FEATURES]
    y_test = test_frame["isFraud"].to_numpy()

    positives = int((y_train == 1).sum())
    negatives = int((y_train == 0).sum())
    scale_pos_weight = negatives / max(positives, 1)

    model = LGBMClassifier(
        objective="binary",
        n_estimators=400,
        learning_rate=0.05,
        num_leaves=31,
        min_child_samples=50,
        subsample=0.9,
        subsample_freq=1,
        colsample_bytree=0.9,
        reg_lambda=1.0,
        scale_pos_weight=scale_pos_weight,
        random_state=42,
        n_jobs=-1,
        verbose=-1,
    )
    model.fit(x_train, y_train)

    probabilities = model.predict_proba(x_test)[:, 1]
    threshold, metrics = choose_threshold(y_test, probabilities)
    metrics.update(
        {
            "train_rows": int(len(train_frame)),
            "test_rows": int(len(test_frame)),
            "train_positive_rate": float(y_train.mean()),
            "test_positive_rate": float(y_test.mean()),
        }
    )

    trained_at = datetime.now(timezone.utc).replace(microsecond=0)
    model_version = f"{dataset}-lgbm-{trained_at.strftime('%Y%m%dT%H%M%SZ')}"

    metadata = {
        "model_version": model_version,
        "threshold": threshold,
        "features": FEATURES,
        "metrics": metrics,
        "trained_at": trained_at.isoformat().replace("+00:00", "Z"),
        "dataset_rows": int(len(df)),
        "source_rows": int(source_rows),
        "dataset": dataset,
    }
    summary = {
        "model_version": model_version,
        "dataset": dataset,
        "dataset_rows": int(len(df)),
        "source_rows": int(source_rows),
        "threshold": threshold,
        "metrics": metrics,
    }
    return model, metadata, summary


def write_artifacts(
    model: LGBMClassifier,
    metadata: dict,
    summary: dict,
    out_dir: str,
) -> None:
    output = Path(out_dir)
    output.mkdir(parents=True, exist_ok=True)

    model.booster_.save_model(str(output / "model.txt"))
    (output / "metadata.json").write_text(
        json.dumps(metadata, indent=2) + "\n", encoding="utf-8"
    )
    (output / "metrics.json").write_text(
        json.dumps(summary, indent=2) + "\n", encoding="utf-8"
    )


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--data", help="Path to the PaySim CSV")
    parser.add_argument("--out", required=True, help="Artifact output directory")
    parser.add_argument(
        "--synthetic",
        action="store_true",
        help="Train on a small deterministic synthetic dataset instead",
    )
    return parser.parse_args()


def main() -> None:
    args = parse_args()

    if args.synthetic:
        df = build_synthetic()
        source_rows = len(df)
        dataset = "synthetic-fallback"
    else:
        if not args.data:
            raise SystemExit("--data is required unless --synthetic is used")
        df, source_rows = load_paysim(args.data)
        dataset = "paysim"

    model, metadata, summary = train(df, source_rows, dataset)
    write_artifacts(model, metadata, summary, args.out)

    print(
        f"trained {metadata['model_version']} on {metadata['dataset_rows']} "
        f"rows ({dataset}); threshold={metadata['threshold']:.4f} "
        f"auc={metadata['metrics']['auc']:.4f} "
        f"precision={metadata['metrics']['precision']:.4f} "
        f"recall={metadata['metrics']['recall']:.4f} "
        f"f1={metadata['metrics']['f1']:.4f}"
    )
    print(f"wrote artifacts to {Path(args.out).resolve()}")


if __name__ == "__main__":
    main()
