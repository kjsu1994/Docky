# Invest Assistant API Design

Last updated: 2026-03-03

## Goal
- Extend `GET /invest/analysis` so `market=US` returns live quote and fundamentals.
- Introduce `GET /invest/analysis/v2` for richer assistant payloads: news/issues, technical indicators, and watchlist comparison.
- Introduce `GET /invest/analysis/v3` for section-aware cards, valuation/sentiment snapshots, ETF hints, and weighted recommendation percentages.

## Provider Decision
- KR/US price provider: `Korea Investment Open API (KIS)`
- US provider: `Alpha Vantage`
- Reason:
  - KIS can cover both KR and US price snapshots with one credential family
  - one API key family covers quote, overview, daily history, and news sentiment
  - fits the current server-side `RestTemplate` integration style
  - enough coverage for 2nd-phase assistant sections without adding multiple upstream vendors

## V1 Endpoint
- `GET /invest/analysis?market=KR|US&symbol=...`
- Backward compatibility:
  - existing fields stay intact
  - additive field only: `price_snapshot`
- KR:
  - source: DART annual financial statements
- US:
  - source: KIS `price_snapshot` + Alpha Vantage `OVERVIEW`

## V2 Endpoint
- `GET /invest/analysis/v2?market=KR|US&symbol=...&compare_symbols=MSFT&compare_symbols=NVDA`
- Query rules:
  - `market`: `KR|US`
  - `symbol`: primary ticker/stock code
  - `compare_symbols`: optional, up to 3 symbols

## Response Shape
```json
{
  "data": {
    "market": "US",
    "symbol": "AAPL",
    "company_name": "Apple Inc",
    "overview": {
      "source": "ALPHA_VANTAGE",
      "exchange": "NASDAQ",
      "currency": "USD",
      "sector": "Technology",
      "industry": "Consumer Electronics",
      "description": "..."
    },
    "price_snapshot": {
      "source": "ALPHA_VANTAGE",
      "as_of_date": "2026-03-03",
      "price": 231.1200,
      "change_amount": 1.2400,
      "change_percent": 0.5400
    },
    "financial_summary": {
      "source": "ALPHA_VANTAGE",
      "revenue": 391035000000.0000,
      "market_cap": 3420000000000.0000,
      "per": 31.4200,
      "profit_margin": 24.1000,
      "return_on_equity": 129.4000
    },
    "technical_indicators": {
      "sma20": 227.5310,
      "sma50": 221.1040,
      "sma200": 198.3320,
      "rsi14": 58.1200,
      "macd": 3.2211,
      "macd_signal": 2.8814,
      "macd_histogram": 0.3397
    },
    "news_issues": [
      {
        "title": "...",
        "source": "...",
        "published_at": "2026-03-03T09:40:00",
        "summary": "...",
        "url": "...",
        "sentiment_score": 0.2110,
        "sentiment_label": "Somewhat-Bullish",
        "related_symbols": ["AAPL", "MSFT"]
      }
    ],
    "comparisons": [
      {
        "symbol": "MSFT",
        "company_name": "Microsoft Corporation",
        "sector": "Technology",
        "price": 512.4100,
        "change_percent": 0.8400,
        "market_cap": 3800000000000.0000,
        "per": 35.2200,
        "revenue_growth_rate": 13.1000,
        "opinion_tag": "POSITIVE"
      }
    ],
    "opinion": {
      "signal": "NEUTRAL",
      "score": 61,
      "summary": "...",
      "positives": ["..."],
      "risks": ["..."]
    },
    "limitations": ["..."]
  }
}
```

## V3 Endpoint
- `GET /invest/analysis/v3?market=KR|US&symbol=...&compare_symbols=MSFT&compare_symbols=NVDA`
- Additive goals over v2:
  - expose `available_sections` so the client can render only provider-backed cards
  - add a `valuation` snapshot derived from normalized financial metrics
  - add a `sentiment_snapshot` rollup from article sentiment scores
  - add an `etf_profile` hint when the asset looks ETF-like from provider metadata
  - add a weighted `recommendation` block with `buy_percent`, `neutral_percent`, `sell_percent`, `confidence`, and per-factor traces

## V3 Response Additions
```json
{
  "data": {
    "market": "US",
    "symbol": "QQQ",
    "company_name": "Invesco QQQ Trust",
    "available_sections": ["overview", "price_snapshot", "financial_summary", "technical_indicators", "news_issues"],
    "valuation": {
      "market_cap": 285000000000.0000,
      "per": 29.1100,
      "eps": 16.0200,
      "ebitda": 0.0000,
      "dividend_yield": 0.5600,
      "profit_margin": 0.0000,
      "return_on_equity": 0.0000,
      "debt_ratio": null,
      "current_ratio": null,
      "revenue_growth_rate": 11.4000,
      "valuation_label": "FAIR_VALUE"
    },
    "sentiment_snapshot": {
      "article_count": 8,
      "positive_count": 5,
      "neutral_count": 2,
      "negative_count": 1,
      "average_sentiment_score": 0.1440,
      "sentiment_label": "MIXED"
    },
    "etf_profile": {
      "etf": true,
      "summary": "ETF-like asset detected. Holdings, AUM, expense ratio, and distribution data are not integrated yet.",
      "highlights": ["US ETF profile is inferred from provider description only."]
    },
    "recommendation": {
      "buy_percent": 48,
      "neutral_percent": 31,
      "sell_percent": 21,
      "confidence": 81,
      "signal": "BUY",
      "summary": "BUY view with 81% confidence. Positive drivers: 3, caution drivers: 1.",
      "reasons": ["..."],
      "risks": ["..."],
      "factors": [
        {
          "key": "fundamentals",
          "label": "Fundamentals",
          "score": 72,
          "weight": 25,
          "signal": "POSITIVE",
          "summary": "Core profitability and balance-sheet quality are favorable."
        }
      ]
    }
  }
}
```

## Current Scope
- Implemented now:
  - KR v1 KIS price snapshot when configured
  - US v1 KIS price snapshot when configured
  - US v1 live quote/fundamentals
  - US v2 news/issues
  - US v2 technical indicators from daily adjusted closes
  - US v2 comparison cards
  - KR v2 Naver-news issue cards
  - KR v2 DART-based comparison cards
  - KR/US v3 valuation, sentiment rollup, ETF hint, and weighted recommendation payload
- Deferred next:
  - provider caching
  - KR live price and technical-indicator provider wiring
  - watchlist persistence and alerting
  - dedicated ETF holdings/AUM/fund-flow provider

## Operational Notes
- Required env:
  - `ALPHA_VANTAGE_API_KEY`
  - `DART_API_KEY`
  - `KIS_ENABLED`
  - `KIS_MOCK`
  - `KIS_APP_KEY`
  - `KIS_APP_SECRET`
- Risk:
  - Alpha Vantage rate limiting can return informational throttling payloads instead of normal data.
  - Next step should add cache TTL and fallback response degradation.
