# Spike : Testing the "kNN" step of the hybrid categorization pipeline

**Date:** 22/12/2026

## Question
After implementing the kNN similarity search stage of the hybrid categorization pipeline, we wanted to evaluate its ability to categorize transactions that the Rules stage had previously left uncategorized. To do so, we ran the application using the same bank statement as in # Spike 4: Testing the "Rules" step of the hybrid categorization pipeline.

## Results 
The following transactions were successfully categorized by the kNN stage, despite having been left uncategorized by the Rules stage:
``` 
  {
    "id": 72,
    "date": "2025-10-02",
    "originalDescription": "CARTE X4521 02/10 PHARMACIE DU CENTRE LILLE",
    "normalizedDescription": "PHARMACIE DU CENTRE",
    "amount": -39.25,
    "currency": "EUR",
    "category": "HEALTH",
    "merchantName": "Pharmacie de la Gare",
    "source": "KNN",
    "needsReview": false
  },
  {
    "id": 74,
    "date": "2025-10-03",
    "originalDescription": "PAIEMENT CB UGC CINE CITE 0310",
    "normalizedDescription": "UGC CINE CITE",
    "amount": -27.72,
    "currency": "EUR",
    "category": "ENTERTAINMENT",
    "merchantName": "UGC",
    "source": "KNN",
    "needsReview": false
  },
  {
    "id": 79,
    "date": "2025-10-07",
    "originalDescription": "PAIEMENT CB UGC CINE CITE 0710",
    "normalizedDescription": "UGC CINE CITE",
    "amount": -17.32,
    "currency": "EUR",
    "category": "ENTERTAINMENT",
    "merchantName": "UGC",
    "source": "KNN",
    "needsReview": false
  },
  {
    "id": 83,
    "date": "2025-10-09",
    "originalDescription": "UBER *TRIP 4456 HELP.UBER.COM",
    "normalizedDescription": "UBER TRIP HELP.UBER.COM",
    "amount": -31.41,
    "currency": "EUR",
    "category": "TRANSPORT",
    "merchantName": "Uber",
    "source": "KNN",
    "needsReview": false
  },
  {
    "id": 89,
    "date": "2025-10-12",
    "originalDescription": "CB DECATHLON LILLE 1210",
    "normalizedDescription": "DECATHLON",
    "amount": -42.83,
    "currency": "EUR",
    "category": "SHOPPING",
    "merchantName": "Decathlon",
    "source": "KNN",
    "needsReview": false
  },
  {
    "id": 90,
    "date": "2025-10-13",
    "originalDescription": "CB DECATHLON LILLE 1310",
    "normalizedDescription": "DECATHLON",
    "amount": -85.9,
    "currency": "EUR",
    "category": "SHOPPING",
    "merchantName": "Decathlon",
    "source": "KNN",
    "needsReview": false
  },
  {
    "id": 97,
    "date": "2025-10-20",
    "originalDescription": "UBER *TRIP 9669 HELP.UBER.COM",
    "normalizedDescription": "UBER TRIP HELP.UBER.COM",
    "amount": -34.16,
    "currency": "EUR",
    "category": "TRANSPORT",
    "merchantName": "Uber",
    "source": "KNN",
    "needsReview": false
  },
  {
    "id": 103,
    "date": "2025-10-28",
    "originalDescription": "CARTE X4521 28/10 LIDL 3358",
    "normalizedDescription": "LIDL",
    "amount": -15.78,
    "currency": "EUR",
    "category": "GROCERIES",
    "merchantName": "Lidl",
    "source": "KNN",
    "needsReview": false
  },
  {
    "id": 105,
    "date": "2025-10-31",
    "originalDescription": "CARTE X4521 31/10 ZARA FRANCE PARIS",
    "normalizedDescription": "ZARA FRANCE",
    "amount": -93.44,
    "currency": "EUR",
    "category": "SHOPPING",
    "merchantName": "Zara",
    "source": "KNN",
    "needsReview": false
  }
```

## Misses : Non-categorized transactions :
```
  {
    "id": 71,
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
    "id": 86,
    "date": "2025-10-12",
    "originalDescription": "PRLV SEPA ENGIE ENERGIE REF 2679",
    "normalizedDescription": "ENGIE ENERGIE",
    "amount": -57.17,
    "currency": "EUR",
    "category": null,
    "merchantName": null,
    "source": null,
    "needsReview": false
  },
  {
    "id": 94,
    "date": "2025-10-17",
    "originalDescription": "PAIEMENT CB SPOTIFY AB STOCKHOLM 1710",
    "normalizedDescription": "SPOTIFY AB STOCKHOLM",
    "amount": -10.99,
    "currency": "EUR",
    "category": null,
    "merchantName": null,
    "source": null,
    "needsReview": false
  },
  {
    "id": 100,
    "date": "2025-10-23",
    "originalDescription": "CARTE X4521 23/10 LE COMPTOIR DU RELAIS PARIS",
    "normalizedDescription": "LE COMPTOIR DU RELAIS",
    "amount": -72.39,
    "currency": "EUR",
    "category": null,
    "merchantName": null,
    "source": null,
    "needsReview": false
  }
```
## Conclusion
Of the 13 transactions previously left uncategorized by the Rules stage, the kNN stage successfully categorized 9. The remaining 4 transactions will be passed to the LLM stage or, if they cannot be confidently categorized, flagged for human review.