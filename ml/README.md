# PaySim training pipeline

`train_paysim.py` trains the LightGBM model served by
`backend/fraud-service` and writes the serving artifacts:

- `model.txt` — LightGBM text model
- `metadata.json` — model version, tuned threshold, feature order, metrics,
  training timestamp, dataset name, and row counts
- `metrics.json` — a compact copy of the training metrics

The PaySim CSV is **not** committed. `ml/data/` is gitignored.

## Download the data

```bash
python -m venv ml/.venv
ml/.venv/bin/pip install -r ml/requirements.txt kaggle
ml/.venv/bin/kaggle datasets download -d ealaxi/paysim1 -p ml/data --unzip
```

The download produces
`ml/data/PS_20174392719_1491204439457_log.csv`.

## Train

From the repository root:

```bash
ml/.venv/bin/python ml/train_paysim.py \
  --data ml/data/PS_20174392719_1491204439457_log.csv \
  --out backend/fraud-service/model
```

Training keeps only `type == TRANSFER` rows, sorts them by `step`, builds
the 11 serving features, and performs a temporal 80/20 split by `step`.
The decision threshold is the operating point with the highest F1 among
those with recall >= 0.8.

For a fast deterministic smoke test (no Kaggle download needed):

```bash
ml/.venv/bin/python ml/train_paysim.py --synthetic --out /tmp/fraud-model
```

Synthetic artifacts are labeled `dataset: synthetic-fallback` and must not
replace the committed PaySim-trained model.

## Feature definitions

Training and serving must compute these identically:

| Feature | Meaning |
| --- | --- |
| `amount` | Transfer amount. |
| `sender_balance_before` | Sender balance before the transfer. |
| `amount_to_balance_ratio` | `amount / max(sender_balance, 1)`. |
| `hour_of_day` | `step % 24`. |
| `day_of_week` | `(step // 24) % 7`. |
| `tx_count_last_24h` | Prior transfers by the sender in the last 24h, excluding the current one. |
| `distinct_recipients_last_24h` | Distinct recipients among those prior 24h transfers. |
| `amount_to_avg_ratio` | `amount / mean(prior amounts in the last 30 days)`, or `1.0` without history. |
| `has_history` | `1` when the sender has prior 30-day transfers, else `0`. |
| `is_new_recipient` | `1` when the sender has never paid this recipient before. |
| `recipient_balance_before` | Recipient balance before the transfer. |
