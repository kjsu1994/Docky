# Invest Assistant API Design

Last updated: 2026-06-03

## Goal
- Extend `GET /invest/analysis` so `market=US` returns live quote and fundamentals.
- Introduce `GET /invest/analysis/v2` for richer assistant payloads: news/issues and technical indicators.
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
- `GET /invest/analysis/v2?market=KR|US&symbol=...`
- Query rules:
  - `market`: `KR|US`
  - `symbol`: primary ticker/stock code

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
- `GET /invest/analysis/v3?market=KR|US&symbol=...`
- Method references used for the v3 decision-support surface:
  - SEC asset allocation, diversification, and rebalancing: https://www.sec.gov/investor/pubs/assetallocation.htm
  - FINRA asset allocation and diversification: https://www.finra.org/investors/investing/investing-basics/asset-allocation-diversification
  - FINRA investment risk basics: https://www.finra.org/investors/investing/investing-basics/risk
  - Fidelity stock analysis basics: https://www.fidelity.com/learning-center/trading-investing/stock-analysis
- Additive goals over v2:
  - expose `available_sections` so the client can render only provider-backed cards
  - add a `valuation` snapshot derived from normalized financial metrics
  - add a `sentiment_snapshot` rollup from article sentiment scores
  - add an `etf_profile` hint when the asset looks ETF-like from provider metadata
  - add a `price_risk_snapshot` from KIS daily candles when history is available
  - add a `risk_adjusted_return_snapshot` with Sharpe, Sortino, Calmar, and efficiency scoring when daily history is available
  - add a `strategy_backtest_snapshot` comparing an SMA20/SMA60 trend filter with simple buy-and-hold when daily history is available
  - add a `scenario_stress_snapshot` with worst rolling 1/5/20-trading-day historical loss cases when daily history is available
  - add a weighted `recommendation` block with `buy_percent`, `neutral_percent`, `sell_percent`, `confidence`, and per-factor traces

## Portfolio Endpoint
- `GET /invest/portfolio`
- `POST /invest/portfolio`
- `PATCH /invest/portfolio/{item-id}`
- `DELETE /invest/portfolio/{item-id}`
- Purpose:
  - persist the logged-in user's watchlist/holding candidates
  - keep quantity, planned amount, target allocation percent, risk-budget percent, average price, alert prices, and memo with the analyzed symbol
  - evaluate saved items with KIS current quotes when configured: current price, current value, unrealized P/L, current allocation percent, quote provider/date, and alert status/messages
  - prevent duplicate rows for the same `member_id + market + symbol`
- Guardrails:
  - max 50 saved items per member
  - additive API surface under authenticated `/invest/**`
  - stored totals are input aggregates, not currency-converted portfolio valuation
  - quote failures or missing KIS credentials do not fail the portfolio response; provider warnings and `UNAVAILABLE` item alert states are returned instead

## V3 Response Additions
```json
{
  "data": {
    "market": "US",
    "symbol": "QQQ",
    "company_name": "Invesco QQQ Trust",
    "available_sections": ["overview", "price_snapshot", "financial_summary", "technical_indicators", "price_risk", "risk_adjusted_return", "scenario_stress", "strategy_backtest", "news_issues"],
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
    "price_risk_snapshot": {
      "trading_days": 252,
      "trailing_return3m": 8.4000,
      "trailing_return1y": 18.6000,
      "annualized_volatility": 24.8000,
      "average_daily_move": 1.1000,
      "max_drawdown": -14.7000,
      "daily_value_at_risk95": 2.6000,
      "risk_score": 74,
      "risk_label": "LOW",
      "notes": ["Recent price volatility is within the manageable range for this calculation."]
    },
    "risk_adjusted_return_snapshot": {
      "trading_days": 252,
      "total_return": 18.6000,
      "annualized_return": 17.8000,
      "annualized_volatility": 24.8000,
      "downside_deviation": 13.2000,
      "sharpe_ratio": 0.7200,
      "sortino_ratio": 1.3500,
      "calmar_ratio": 1.2100,
      "positive_day_ratio": 54.6000,
      "efficiency_score": 68,
      "efficiency_label": "BALANCED",
      "notes": ["Sharpe, Sortino, and Calmar are historical auxiliary calculations."]
    },
    "strategy_backtest_snapshot": {
      "strategy_name": "SMA20/SMA60 trend filter",
      "trading_days": 252,
      "benchmark_return": 18.6000,
      "strategy_return": 23.4000,
      "benchmark_max_drawdown": -14.7000,
      "strategy_max_drawdown": -8.2000,
      "exposure_percent": 64.8000,
      "trade_count": 3,
      "win_rate": 55.2000,
      "signal": "OUTPERFORMED",
      "summary": "The trend filter outperformed simple buy-and-hold over the available daily-history sample.",
      "notes": ["This is a historical auxiliary calculation and does not guarantee future returns."]
    },
    "scenario_stress_snapshot": {
      "trading_days": 252,
      "risk_label": "MEDIUM",
      "summary": "Worst 20-trading-day historical return was -12.4000%.",
      "cases": [
        {
          "horizon": "1 trading day",
          "horizon_trading_days": 1,
          "worst_return": -3.2000,
          "start_date": "2025-02-10",
          "end_date": "2025-02-11"
        },
        {
          "horizon": "5 trading days",
          "horizon_trading_days": 5,
          "worst_return": -7.1000,
          "start_date": "2025-03-03",
          "end_date": "2025-03-10"
        },
        {
          "horizon": "20 trading days",
          "horizon_trading_days": 20,
          "worst_return": -12.4000,
          "start_date": "2025-04-01",
          "end_date": "2025-04-29"
        }
      ],
      "notes": ["Historical stress cases do not guarantee or cap future losses."]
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
        },
        {
          "key": "price_risk",
          "label": "Price risk",
          "score": 74,
          "weight": 15,
          "signal": "POSITIVE",
          "summary": "Annualized volatility, max drawdown, and daily VaR are reflected."
        },
        {
          "key": "risk_adjusted_return",
          "label": "Risk-adjusted return",
          "score": 68,
          "weight": 10,
          "signal": "POSITIVE",
          "summary": "Sharpe, Sortino, and Calmar are reflected in the decision matrix."
        },
        {
          "key": "strategy_backtest",
          "label": "Strategy backtest",
          "score": 72,
          "weight": 10,
          "signal": "POSITIVE",
          "summary": "SMA20/SMA60 trend-filter return and drawdown are compared with simple buy-and-hold."
        },
        {
          "key": "scenario_stress",
          "label": "Scenario stress",
          "score": 56,
          "weight": 10,
          "signal": "NEUTRAL",
          "summary": "Worst rolling loss cases are reflected in the decision matrix."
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
  - KR v2 Naver-news issue cards
  - KR/US v3 valuation, sentiment rollup, ETF hint, and weighted recommendation payload
  - KR v3 technical indicators from KIS domestic daily candles when KIS is configured
  - KR/US v3 price risk snapshot from KIS daily candles when KIS is configured
  - v3 recommendation `price_risk` factor using annualized volatility, max drawdown, and historical 95% daily VaR
  - KR/US v3 strategy backtest snapshot from KIS daily candles when KIS is configured
  - v3 recommendation `strategy_backtest` factor using SMA20/SMA60 trend-filter return, drawdown, exposure, and trade count
  - authenticated invest portfolio/watchlist persistence with quantity, planned amount, risk-budget metadata, KIS current quote evaluation, unrealized P/L, and alert status
  - KR symbol search fallback via seeded KRX candidates and DART company directory when KIS master search is unavailable
- Deferred next:
  - provider caching
  - server-side scheduled alert delivery
  - dedicated ETF holdings/AUM/fund-flow provider
  - analyst consensus, earnings-calendar, and fund-flow providers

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
