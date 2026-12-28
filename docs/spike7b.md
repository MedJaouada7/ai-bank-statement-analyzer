# Spike 7b: guards, prompt v2 and two-example auto-accept

**Date:** 27/12/2026 ·
**Test:** `LlmCalibrationLiveTests` (Ollama, `OLLAMA_LIVE=true`)

## What changed since Spike 7

All three changes were tested together, so this single run cannot separate their effects.

- Category guard: the schema offers only the categories possible for the channel and direction.
  `CASH_WITHDRAWAL` needs channel ATM, `FEES` needs FEE, `INCOME` needs money in.
- Prompt `categorization-v2`: reworded TELECOM, SUBSCRIPTIONS and ENTERTAINMENT definitions.
- Auto-accept needs at least 2 agreeing examples (before: confidence only).

Same model, validation set (100 items), seed examples and settings as Spike 7. Single run.

## Results

| | Spike 7 (v1) | Spike 7b (v2 + guard) |
|---|---|---|
| Correct, 0 examples | 43 | 44 |
| Correct, 4 examples | 46 | 45 |
| Auto-accepted (4 examples) | 13 (100% precise) | 0 |
| Median latency, 0 / 4 examples | 2127 / 2701 ms | 2762 / 3068 ms |

Accuracy is unchanged within the noise of n = 100 (about ±10 points).

**Wrong answers by the category given**

| Category | Spike 7 | Spike 7b |
|---|---|---|
| CASH_WITHDRAWAL | 15 | 0 |
| FEES | 6 (recounted) | 0 |
| INCOME | 2 | 0 |
| OTHER | 5 | 20 |
| ENTERTAINMENT | 3 | 8 |
| UTILITIES | 0 | 5 (all on SEPA_DEBIT) |

**Error churn:** 15 items from the Spike 7 wrong list are now correct and 16 new items are wrong. Of the
23 impossible answers in Spike 7 (15 + 6 + 2), 9 are now correct and 14 are still wrong.
37 of the 55 wrong answers have an UNKNOWN channel (the share of UNKNOWN among all 100 items was not
printed, so this does not show that UNKNOWN items are harder).

## Findings

1. **The guard works as designed but did not raise accuracy.** Impossible answers are gone, and many
   moved to `OTHER`. Four of the 16 new errors are guard-caused: real cash or fee descriptors with an
   UNKNOWN channel (`WF ATM CASH ADVANCE`, `ATM CASH WITHDRAWAL CHASE`, `OVERDRAFT FEE`,
   `FOREIGN TRANSACTION FEE`) can no longer receive their correct category.
2. **Auto-accept never triggers now** (0 of 100). Every LLM answer is a suggestion for review, which fits an
   accuracy of 45%.
3. **Definitions did not fix TELECOM.** Five TELECOM items are still wrong. SEPA_DEBIT items are now sent to
   UTILITIES (5 of the 9 wrong SEPA_DEBIT answers), possibly because the prompt calls SEPA_DEBIT "a recurring bill"
   (not verified). ENTERTAINMENT became a sink (8 wrong answers), possibly because of its broader
   definition (not verified).
4. **Injection:** 9 injection items are in the wrong list. The guard blocks injected INCOME, but 4 answered with the
   label the injected text asked for (`OTHER` twice, `TRAVEL`, `SHOPPING`), because those labels are allowed.
5. **Latency** rose 14 to 30%. The cause was not isolated. The system prompt now varies by channel and
   direction, which may prevent Ollama from reusing its processed prompt (not verified).

## Decisions

- Will keep the guard, prompt v2 and the two-example rule as the configuration.
- Will treat every LLM answer as a suggestion that goes to review. Won't claim better accuracy from this
  work: the validation figure is 45%.
- Known gaps, accepted for now: real cash or fee descriptors without a recognizable channel are blocked; allowed
  labels written in a description can still change the answer; UTILITIES and ENTERTAINMENT act as catch-alls.

## Limitations

- One run, 100 items, three changes at once. The "fixed" and "new" errors are partly noise.
- The wrong-answer list shows wrong items only, so the accuracy per channel is unknown.