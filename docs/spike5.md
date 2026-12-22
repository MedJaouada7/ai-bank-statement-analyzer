# Spike 5: kNN calibration

**Date:** 22/12/2026
**Test:** `KnnCalibrationLiveTests` (requires Ollama and `OLLAMA_LIVE=true`)

## Question

Which embedding prefix and `min-similarity` provide sufficient precision for kNN predictions that bypass manual review?

## Method

- Model: `nomic-embed-text:v1.5`.
- Normalizer: v3.
- Seed examples: seed dataset; queries: 100 validation items. Test set untouched.
- Compared three prefixes: `classification:`, `search_query:`, and empty.
- Fixed parameters: k = 5, min-agreement = 0.60. Varied prefix and min-similarity.
- Single run per configuration.

## Results

**Best-performing configurations:**

| Prefix | Min similarity | Answered | Correct | Precision |
|---|---:|---:|---:|---:|
| `classification:` | 0.85 | 7 | 7 | 100% |
| `search_query:` | 0.65 | 20 | 19 | 95% |
| `search_query:` | 0.70 | 10 | 10 | 100% |
| Empty | 0.65 | 12 | 11 | 92% |
| Empty | 0.70 | 5 | 5 | 100% |

`search_query:` consistently provides better coverage at comparable precision. At 0.70, it achieves 10/10 correct predictions, compared with 7/7 for `classification:` and 5/5 without a prefix.

## Observations

1. **Prefix matters.** `search_query:` produces substantially better results than `classification:` and the empty prefix, particularly at higher precision thresholds.
2. **Higher thresholds reduce coverage.** With `search_query:`, raising the threshold from 0.65 to 0.70 improves observed precision from 95% to 100%, while halving coverage.
3. **kNN primarily recognizes known merchants.** Similar descriptions from the same merchant cluster well, but different merchants in the same category are not reliably grouped.
4. **Wrong nearest neighbors remain possible.** Generic merchant names and injected instructions can distort similarity. Normalizer v3 does not eliminate these limitations.
5. **Unseen merchants still require the LLM.** kNN is best suited to repeat merchants and near-duplicate descriptions, not general category classification.

## Decision

- **Prefix:** `search_query:`
- **min-similarity:** `0.70`
- **k:** `5` (unchanged)
- **min-agreement:** `0.60` (unchanged)

Reason: `search_query:` at 0.70 achieved 100% observed precision across 10 predictions, while offering better coverage than the other prefixes at the same threshold. Although 0.65 provides greater coverage (20 predictions), it introduces an incorrect prediction. Since kNN predictions bypass review, we should prioritize precision over coverage.

## Limitations

- 100 validation items and one run per configuration.
- Only 10 predictions support the selected threshold; 100% observed precision does not guarantee production reliability.
- Validation was used for tuning, the test set remains untouched.
- k, min-agreement and the embedding model were not tuned.
- The validation set contains limited repeat-merchant examples, potentially understating kNN's actual value for its intended use.