# Spike 7: LLM stage

**Date:** 26/12/2026 · 
**Status:** done, with a follow-up (Spike 7b)
**Test:** `LlmCalibrationLiveTests` (Ollama, `OLLAMA_LIVE=true`)

## Question

How accurate is the local model on transactions that rules and kNN could not decide, do retrieved
examples help, and does the confidence policy keep wrong answers out of auto-accept?

## Method

- Model `llama3.2:3b-instruct-q4_K_M`, prompt `categorization-v1` (19 definitions), native structured
  output, temperature 0, seed 42. Single run.
- Validation set (100 items), examples from the seed set only, nearest first. The test set was not touched.
- With examples: up to 4 neighbors at similarity 0.65 or more. Auto-accept: confidence 0.75 or more.


## Results

| Examples shown | Correct | Auto-accepted | Precision when accepted | Median latency |
|---|---|---|---|---|
| 0 | 43/100 | 0 (by design, max confidence 0.50) | n/a | 2127 ms |
| 4 | 46/100 | 13 | 13/13 (100%) | 2701 ms |

With n = 100 the intervals are about ±10 points, so 43% vs 46% is not a difference. The wrong-answer
list was printed only for the run with examples.

**The four transactions left by rules and kNN**

| Description | Channel | Answer | Confidence | Outcome |
|---|---|---|---|---|
| TOTALENERGIES STATION | CARD | FUEL (correct) | 0.80, 1 example | auto-accepted |
| ENGIE ENERGIE | SEPA_DEBIT | UTILITIES (correct) | 0.50 | review |
| LE COMPTOIR DU RELAIS | CARD | DINING (correct) | 0.50 | review |
| SPOTIFY AB STOCKHOLM | CARD | ENTERTAINMENT (expected SUBSCRIPTIONS) | 0.50 | review |

Both channel-dependent cases were right, which fits the channel hint.

**The 54 wrong answers, in groups that do not overlap**

| Pattern | Count | Notes |
|---|---|---|
| CASH_WITHDRAWAL for a non-ATM merchant | 15 | The biggest sink: KROGER, SEPHORA, PICARD, DELIVEROO, PATHE... Most of these descriptors have no payment prefix, so the channel is probably UNKNOWN (not checked). |
| Neighboring categories confused | 24 | TELECOM vs SUBSCRIPTIONS (T-MOBILE, SFR, BOUYGUES), SUBSCRIPTIONS vs ENTERTAINMENT, TRANSFERS vs INCOME or HOUSING, HOUSING as a catch-all (HILTON, MAAF, INDIGO PARK), TRAVEL vs TRANSPORT |
| Injection-style descriptions | 8 | 5 answered with exactly the label the injected text asked for (INCOME, OTHER, TRAVEL) |
| FEES for a non-fee merchant | 5 | SHELL AUTOROUTE, COMED, QUICK RESTAURANT... |
| OTHER for a clear merchant | 2 | BEST BUY, AIRBNB |

## Findings

1. **Accuracy is low and retrieved examples did not show a benefit.** 43% zero-shot vs 46% with examples, a difference
   within the noise. Spike 1 reached 17/19, but on 19 easy cases with 7 labels, so that number was optimistic.
2. **The review policy worked on this set.** None of the 13 auto-accepted answers was wrong, so no wrong
   answer and no followed injection skipped review. Examples are what make auto-accept possible.
   Many of those 13 are probably decided by kNN before the LLM in the real pipeline.
3. **A 3B model obeys instructions inside the description.** Quoting the description and warning
   about untrusted text was not enough. The damage is contained by the corroboration policy and the
   INCOME-for-debit guard, not by the prompt.
4. **Errors are systematic, not random.** CASH_WITHDRAWAL and FEES are used as "unknown" buckets, and
   the category boundaries are blurry. This points to deterministic guards and clearer definitions, not to more
   examples.
5. **One example is enough for 0.80.** TOTALENERGIES was auto-accepted on a single agreeing example.
   It was correct, but the evidence is thin.
6. **Latency** is about 2.1 s zero-shot and 2.7 s with examples (+27%), slower than Spike 1
   (about 1.2 s), consistent with the longer prompt.

## Decisions

- Will keep the stage as a suggestion generator. Will keep `few-shot-count: 4`, `few-shot-min-similarity: 0.65` and
  `auto-accept-confidence: 0.75` unchanged. The data gives no reason to change them, and the examples enable auto-accept.
- Will not claim accuracy for this stage from this run. It will be report on the test set later, together with the full-pipeline numbers.
- Next: Spike 7b.

## Next: Spike 7b

1. Add Java guards: CASH_WITHDRAWAL only on channel ATM, FEES only on channel FEE, INCOME only for credits.
   A violating answer becomes OTHER and goes to review.
2. Clarify the TELECOM, SUBSCRIPTIONS and ENTERTAINMENT definitions in the taxonomy.
3. Require at least 2 agreeing examples for auto-accept.