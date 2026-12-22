# Spike 4: Testing the "Rules" step of the hybrid categorization pipeline

**Date:** 18/12/2026

## Question
After finishing the implementation of the "Rules" step of the hybrid categorization pipeline and adding the spending summaries and period comparison features, we wanted to test if they return the expected results.

## Results :
### GET Transactions :
```[
  {
    "id": 36,
    "date": "2025-10-01",
    "originalDescription": "CARTE X4521 01/10 TOTALENERGIES STATION NICE",
    "normalizedDescription": "TOTALENERGIES STATION",
    "amount": -57.92,
    "currency": "EUR",
    "category": null,
    "merchantName": null,
    "source": null,
    "needsReview": false
  },
  {
    "id": 37,
    "date": "2025-10-02",
    "originalDescription": "CARTE X4521 02/10 PHARMACIE DU CENTRE LILLE",
    "normalizedDescription": "PHARMACIE DU CENTRE",
    "amount": -39.25,
    "currency": "EUR",
    "category": null,
    "merchantName": null,
    "source": null,
    "needsReview": false
  },
  {
    "id": 38,
    "date": "2025-10-03",
    "originalDescription": "COTISATION CARTE VISA CLASSIC",
    "normalizedDescription": "VISA CLASSIC",
    "amount": -2.5,
    "currency": "EUR",
    "category": "FEES",
    "merchantName": "Bank fee",
    "source": "RULE",
    "needsReview": false
  },
  {
    "id": 39,
    "date": "2025-10-03",
    "originalDescription": "PAIEMENT CB UGC CINE CITE 0310",
    "normalizedDescription": "UGC CINE CITE",
    "amount": -27.72,
    "currency": "EUR",
    "category": null,
    "merchantName": null,
    "source": null,
    "needsReview": false
  },
  {
    "id": 40,
    "date": "2025-10-05",
    "originalDescription": "VIR SEPA M DUPONT LOYER OCTOBRE",
    "normalizedDescription": "M DUPONT LOYER",
    "amount": -650,
    "currency": "EUR",
    "category": "HOUSING",
    "merchantName": "Rent",
    "source": "RULE",
    "needsReview": false
  },
  {
    "id": 41,
    "date": "2025-10-05",
    "originalDescription": "CARTE X4521 05/10 MCDONALDS 871 NANTES",
    "normalizedDescription": "MCDONALDS",
    "amount": -22.22,
    "currency": "EUR",
    "category": "DINING",
    "merchantName": "McDonald's",
    "source": "RULE",
    "needsReview": false
  },
  {
    "id": 42,
    "date": "2025-10-06",
    "originalDescription": "RETRAIT DAB 0610 BNP PARIS",
    "normalizedDescription": "BNP",
    "amount": -21.56,
    "currency": "EUR",
    "category": "CASH_WITHDRAWAL",
    "merchantName": "ATM withdrawal",
    "source": "RULE",
    "needsReview": false
  },
  {
    "id": 43,
    "date": "2025-10-07",
    "originalDescription": "PAIEMENT CB SNCF INTERNET 0710",
    "normalizedDescription": "SNCF INTERNET",
    "amount": -30,
    "currency": "EUR",
    "category": "TRANSPORT",
    "merchantName": "SNCF",
    "source": "RULE",
    "needsReview": false
  },
  ...
]
```

### GET Summary :
```
{
  "from": null,
  "to": null,
  "totalSpent": 2025.42,
  "totalReceived": 2100,
  "transactionCount": 35,
  "uncategorizedCount": 13,
  "byCategory": [
    {
      "category": "HOUSING",
      "total": 650,
      "count": 1
    },
    {
      "category": "UNCATEGORIZED",
      "total": 586.28,
      "count": 13
    },
    {
      "category": "TRANSFERS",
      "total": 333.5,
      "count": 4
    },
    {
      "category": "CASH_WITHDRAWAL",
      "total": 199.83,
      "count": 4
    },
    {
      "category": "TRANSPORT",
      "total": 129.53,
      "count": 2
    },
    {
      "category": "DINING",
      "total": 47.16,
      "count": 5
    },
    {
      "category": "TELECOM",
      "total": 29.99,
      "count": 1
    },
    {
      "category": "SHOPPING",
      "total": 18.96,
      "count": 1
    },
    {
      "category": "GROCERIES",
      "total": 14.18,
      "count": 1
    },
    {
      "category": "SUBSCRIPTIONS",
      "total": 13.49,
      "count": 1
    },
    {
      "category": "FEES",
      "total": 2.5,
      "count": 1
    }
  ],
  "topMerchants": [
    {
      "merchant": "Rent",
      "total": 650,
      "count": 1
    },
    {
      "merchant": "A. MARTIN REMBOURSEMENT",
      "total": 243.79,
      "count": 3
    },
    {
      "merchant": "ATM withdrawal",
      "total": 199.83,
      "count": 4
    },
    {
      "merchant": "SNCF",
      "total": 129.53,
      "count": 2
    },
    {
      "merchant": "DECATHLON",
      "total": 128.73,
      "count": 2
    },
    {
      "merchant": "ZARA FRANCE",
      "total": 93.44,
      "count": 1
    },
    {
      "merchant": "A. MARTIN",
      "total": 89.71,
      "count": 1
    },
    {
      "merchant": "LE COMPTOIR DU RELAIS",
      "total": 72.39,
      "count": 1
    },
    {
      "merchant": "UBER TRIP HELP.UBER.COM",
      "total": 65.57,
      "count": 2
    },
    {
      "merchant": "TOTALENERGIES STATION",
      "total": 57.92,
      "count": 1
    }
  ],
  "byMonth": [
    {
      "month": "2025-10",
      "spent": 2025.42,
      "received": 2100
    }
  ]
}
```

### GET Comparison :
```
{
  "periodA": {
    "from": "2025-10-01",
    "to": "2025-10-15",
    "totalSpent": 1413.24,
    "totalReceived": 0,
    "transactionCount": 23,
    "uncategorizedCount": 8,
    "byCategory": [
      {
        "category": "HOUSING",
        "total": 650,
        "count": 1
      },
      {
        "category": "UNCATEGORIZED",
        "total": 359.52,
        "count": 8
      },
      {
        "category": "TRANSFERS",
        "total": 215.89,
        "count": 3
      },
      {
        "category": "CASH_WITHDRAWAL",
        "total": 49.3,
        "count": 2
      },
    ...
    ],
    "topMerchants": [
      {
        "merchant": "Rent",
        "total": 650,
        "count": 1
      },
      {
        "merchant": "DECATHLON",
        "total": 128.73,
        "count": 2
      },
      {
        "merchant": "A. MARTIN REMBOURSEMENT",
        "total": 126.18,
        "count": 2
      },
      {
        "merchant": "A. MARTIN",
        "total": 89.71,
        "count": 1
      },
      {
        "merchant": "TOTALENERGIES STATION",
        "total": 57.92,
        "count": 1
      },
    ...
    ],
    "byMonth": [
      {
        "month": "2025-10",
        "spent": 1413.24,
        "received": 0
      }
    ]
  },
  "periodB": {
    "from": "2025-10-16",
    "to": "2025-10-31",
    "totalSpent": 612.18,
    "totalReceived": 2100,
    "transactionCount": 12,
    "uncategorizedCount": 5,
    "byCategory": [
      {
        "category": "UNCATEGORIZED",
        "total": 226.76,
        "count": 5
      },
      {
        "category": "CASH_WITHDRAWAL",
        "total": 150.53,
        "count": 2
      },
      {
        "category": "TRANSFERS",
        "total": 117.61,
        "count": 1
      },
    ...
    ],
    "byMonth": [
      {
        "month": "2025-10",
        "spent": 612.18,
        "received": 2100
      }
    ]
  },
  "changes": [
    {
      "category": "HOUSING",
      "periodA": 650,
      "periodB": 0,
      "difference": -650
    },
    {
      "category": "UNCATEGORIZED",
      "periodA": 359.52,
      "periodB": 226.76,
      "difference": -132.76
    },
    {
      "category": "CASH_WITHDRAWAL",
      "periodA": 49.3,
      "periodB": 150.53,
      "difference": 101.23
    },
    {
      "category": "TRANSFERS",
      "periodA": 215.89,
      "periodB": 117.61,
      "difference": -98.28
    },
    ...
  ]
}
```

## Misses : Non-categorized transactions :
* "UGC CINE CITE"
* "LE COMPTOIR DU RELAIS"
* "PHARMACIE DU CENTRE"
* "DECATHLON"
* "LIDL"
* "UBER TRIP HELP.UBER.COM"
* "UBER TRIP HELP.UBER.COM"
* "ENGIE ENERGIE"
* "SPOTIFY AB STOCKHOLM"
* "DECATHLON"
* "TOTALENERGIES STATION"
* "UGC CINE CITE"
* "ZARA FRANCE"

## Analysis

| Check | Result |
|---|---|
| Category totals add up to total spent | 2,025.42 = 2,025.42 |
| Totals match the statement's printed totals (Spike 3) | Debits 2,025.42 and credit 2,100.00 match |
| Transaction counts | 34 debits in the category list + 1 credit (salary) = 35 |
| The two halves of the month add up to the whole month | Spent 1,413.24 + 612.18 = 2,025.42. Received 0 + 2,100. Counts 23 + 12 = 35. Uncategorized 8 + 5 = 13 |
| Categorized transactions look correct | Totals match the merchants on the statement, for example DINING 47.16 = 4 Starbucks + 1 McDonald's, and TRANSFERS 333.50 = 243.79 + 89.71 |

**Coverage.** 22 of 35 transactions (63%) are categorized. The 13 unresolved ones total 586.28 EUR, which is 28.9% of spending. Rent alone is 32% of spending, so coverage by value (71%) is higher than by count.

**Which transactions are unresolved.** All 13 belong to merchants outside the seed set (LIDL, ZARA, DECATHLON, UBER, SPOTIFY, ENGIE, TOTALENERGIES, PHARMACIE DU CENTRE, UGC, LE COMPTOIR DU RELAIS). Every resolved transaction is either a seed merchant or covered by a generic rule (salary, rent, ATM, fees, SEPA transfers). This is the seed-rule policy working as designed.

**Observations**

1. The top-merchants grouping uses the normalized description when there is no merchant name. This splits `A. MARTIN` from `A. MARTIN REMBOURSEMENT` (the same payee with different reference text) and leaves `HELP.UBER.COM` in `UBER TRIP HELP.UBER.COM`.
2. Channel-based disambiguation (TotalEnergies at a station versus an energy bill) is covered by unit tests, but the shipped rules never exercise it, because no TotalEnergies or Engie rule exists.

## Conclusion

The rule stage, the categorization storage, and the spending summaries work end to end on one synthetic statement. The arithmetic is exact and consistent across the summary, the period comparison, and the statement's own totals. The rules resolve what they were given evidence for (the seed set plus generic banking vocabulary) and nothing more, which leaves the unseen merchants for the kNN and LLM stages.

This is a functional check, not an evaluation.

Quality will be measured on the 360-item dataset by the evaluation runner.

## Decisions

1. **Keep the rule stage as it is.** We will not add brand rules to raise coverage. The 13 misses are the work of the kNN and LLM stages, and they make the rules-only baseline honest.
2. **Define what "unresolved" means.** Until the last pipeline stage exists, `category = null` means "pending". After the LLM stage, anything still unresolved gets `needsReview = true`.
3. **Keep `UNCATEGORIZED` as an explicit bucket** in summaries. It is 28.9% of spending here, and hiding it would flatter the numbers.
4. **Leave merchant grouping unchanged for now.** Two issues are logged: payee variants (`A. MARTIN`) and domain suffixes (`HELP.UBER.COM`). Decide after the evaluation measures merchant-normalization accuracy.
5. **Exercise channel disambiguation.** The LLM prompt receives the payment channel. 
6. **Record the rules-only configuration as baseline E1** in the evaluation runner.
