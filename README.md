# CommunityServer

Last updated: 2026-03-04
Backend base URL: `http://localhost:8080`

## Docs
- Change history: `docs/CHANGELOG.md`
- Project rules: `AGENTS.md`
- Security review: `docs/SECURITY_REVIEW_2026-02-28.md`

## Paths
- Backend root: `server`
- Frontend root: `C:/Users/honeybadger/Desktop/ctfmon_project/client`
- Frontend app source: `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`

## Common Commands
- Backend compile:
  - `cd server`
  - `.\gradlew.bat compileJava`
- Backend test:
  - `cd server`
  - `.\gradlew.bat test`
- Backend bootJar:
  - `cd server`
  - `.\gradlew.bat bootJar`
- Frontend build:
  - `cd C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`
  - `npm run build`

## Notes
- Keep detailed operation/change records in `docs/CHANGELOG.md`.
- Keep `README.md` as a short entry guide.
- Invest assistant backend MVP is available at `GET /invest/analysis?market=KR|US&symbol=...`.
- Korea (`market=KR`) now uses DART annual financial statements via `DART_API_KEY` to build a finance-based opinion summary.
- Korea (`market=KR`) now also enriches the invest response with DART-based 핵심 재무 지표(매출/영업이익/순이익/수익성/안정성) and dividend data such as DPS, payout ratio, three-year dividend history, and a KIS-current-price dividend yield.
- Korea (`market=KR`) basic opinion now also reflects dividend interpretation in Korean, and the invest screen renders a three-year DART financial trend card for revenue, operating income, and net income.
- Korea (`market=KR`) v3 now also includes `kr_quarterly_earnings` from recent DART quarter reports so the invest screen can show the latest four quarterly revenue, operating income, net income, and margin snapshots in Korean.
- Frontend invest chart now renders volume bars below KR/US candlesticks, and the hover panel shows OHLC prices, per-price change rates, and volume in an HTS-style layout.
- Korea (`market=KR`) quarterly earnings cards now also expose quarter-over-quarter growth rates for revenue, operating income, and net income.
- Frontend invest chart now overlays `SMA 5` and `SMA 20` lines on the KR/US candlestick chart and shows the latest moving-average values in the hover panel.
- Frontend invest chart now also calculates and renders Bollinger Bands, RSI(14), and MACD(12,26,9) directly from the loaded candle series for both KR and US symbols.
- Frontend invest chart now exposes on/off toggles for moving averages, Bollinger Bands, RSI, and MACD so users can declutter the chart without changing the loaded data.
- The base opinion card now also shows Korean helper commentary derived from the latest RSI, MACD, and Bollinger Band state when chart data is available.
- Frontend invest chart now persists indicator toggle choices in browser local storage, so the user's preferred overlay visibility survives refreshes.
- The displayed opinion score now blends the backend base score with a frontend technical-indicator score derived from RSI thresholds, MACD 0-line/signal-cross logic, and Bollinger band position.
- Invest chart backend now returns extra hidden lookback candles beyond the visible window so moving averages, Bollinger Bands, RSI, and MACD are already stabilized from the first displayed candle.
- Frontend technical-score badges now expose threshold-aware tooltip detail so users can see how RSI bands, MACD zero-line/signal logic, and Bollinger position contributed to the score.
- Frontend invest chart now computes indicators from the full server-supplied candle series but renders only the latest visible window, so early visible candles no longer lose SMA/Bollinger/RSI/MACD overlays.
- Invest chart backend now widens the raw KIS daily-history fetch window for weekly and monthly tabs before server aggregation, so week/month indicators are not starved by too-short source history.
- Korea (`market=KR`) invest UI now separates 강점 / 주의 포인트 from the base opinion, shows ratio trends alongside the three-year financial history, and the KR/US candlestick hover panel now includes OHLC prices plus change rates versus the reference close like an HTS-style tooltip.
- Invest opinion/recommendation summaries from `InvestOpinionEngine` are now localized to Korean for both KR and US stock analysis responses.
- US symbol suggest now falls back to a direct ticker candidate for inputs like `AAPL` when the KIS overseas master directory does not have a better company-name match yet.
- US symbol suggest now normalizes formatted inputs such as `HRZN (HRZN)` back to the ticker for KIS-based fallback lookup, and the frontend suggest dropdown keeps showing full-name style labels.
- US suggest display labels now prefer the full asset name with ticker formatting like `NEOS NASDAQ-100(R)(QQQI)`, while the frontend still extracts the raw ticker for analysis/chart requests.
- Invest symbol suggest labels are now normalized to the same `회사명(종목코드)` pattern across KR and US markets, and the frontend dropdown/input keeps that exact display form after selection.
- US symbol suggest no longer calls Alpha Vantage `SYMBOL_SEARCH`; it now uses the official KIS overseas master files as the primary directory so ticker-only inputs like `HRZN` can still resolve to full company or ETF names.
- Korea (`market=KR`) can also use Korea Investment Open API price snapshots when `KIS_ENABLED=true` with `KIS_APP_KEY` / `KIS_APP_SECRET`.
- US (`market=US`) now uses Alpha Vantage fundamentals/news and can override `price_snapshot` with Korea Investment Open API when KIS credentials are configured.
- Invest assistant v2 contract is available at `GET /invest/analysis/v2?market=KR|US&symbol=...&compare_symbols=...`; design notes live in `docs/INVEST_ASSISTANT_V2.md`.
- Invest assistant v3 contract is available at `GET /invest/analysis/v3?market=KR|US&symbol=...&compare_symbols=...` and adds `available_sections`, `valuation`, `sentiment_snapshot`, `etf_profile`, and weighted `recommendation` fields.
- Invest chart contract is available at `GET /invest/chart?market=KR|US&symbol=...&interval=DAY|WEEK|MONTH` and returns server-shaped candle points for the invest screen chart tabs.
- US and KR charts now both use KIS daily history as the primary source and rely on the same server-side weekly/monthly aggregation path; US falls back to a single KIS snapshot candle when daily history is empty.
- Invest assistant v3 keeps KR on DART + Naver + optional KIS, while US combines Alpha Vantage fundamentals/news/technicals with optional KIS quotes.
- US v2 currently includes news/issues, server-calculated technical indicators, and compare cards.
- KR v2 now includes Naver-news issue cards plus DART-based comparison cards, while live KR price/technical data is still reported as a provider gap in `limitations`.
- V3 recommendation percentages are server-side heuristic outputs, not broker advice, and confidence drops automatically when provider-backed sections are missing.
- Frontend invest screen at `client/api-client-ui/src/pages/InvestAssistant.jsx` now uses `/invest/analysis/v3` together with v1/v2 and its Korean UI copy was restored from broken mojibake.
- Frontend invest screen now also renders current-price charts with `일봉 / 주봉 / 월봉` tabs after symbol search.
- Frontend invest chart now renders candlesticks and exposes `시가 / 고가 / 저가 / 종가` on candle hover.
- Frontend invest chart now keeps US chart cards visible with a snapshot-based fallback candle when upstream history is temporarily unavailable.
- Docker/runtime env for KIS should include `KIS_ENABLED`, `KIS_MOCK`, `KIS_APP_KEY`, and `KIS_APP_SECRET`.
- Frontend invest workspace is available at `/app/invest`; the screen separates KR vs US analysis and leaves KR price/indicator slots visibly reserved for the upcoming Korea Investment API wiring.
- Invest search input now supports `/invest/symbols/suggest` autocomplete so users can type company names or ETF names and select the matched symbol/code before running analysis.
- KR autocomplete now also matches common Korean aliases for listed companies, so inputs like `네이버` can resolve to `NAVER (035420)`.
- Docker runtime also needs `DART_API_KEY` in `C:/compose/.env`, and `C:/compose/docker-compose.yml` should forward it to both backend containers.
- Facility CSV(`parking/restroom/library`) startup auto-import is disabled; use admin manual import endpoints.
- Address suggest now skips IME composition-state requests and same-keyword duplicate requests.
- Address suggest now returns up to 5 relevance-ranked candidates with place-search fallback.
- Address suggest fallback chain includes OpenAPI local search when NCP place-search is unauthorized.
- OpenAPI local-search can use dedicated credentials via `NAVER_OPENAPI_CLIENT_ID` / `NAVER_OPENAPI_CLIENT_SECRET`.
- News API (`naver_open`) and OpenAPI local-search now share `NAVER_OPENAPI_CLIENT_ID` / `NAVER_OPENAPI_CLIENT_SECRET`.
- Naver news client now reads `naver.openapi.client-id/client-secret` directly.
- NCP map/geocode key now reads `NAVER_MAP_CLIENT_ID` / `NAVER_MAP_CLIENT_SECRET` from env.
- API key config is now unified in `server/src/main/resources/application.yml` (no separate `application-api-key.yml`).
- `docs/API_CHANGE_CHECKLIST.md` Korean text encoding was restored to readable UTF-8.
- Bunker facility dataset support now uses `C:/compose/minio-data/csv_data/Bunker_Dataset.csv` with `/bunkers/lots` and `/admin/bunker/import`.
- Bunker admin import UI now defaults to `/data/csv_data/Bunker_Dataset.csv`, and backend import also falls back from `C:/compose/minio-data/csv_data/...` to container path when needed.
- Local signup now requires `GET /members/check-email` followed by `POST /members/email-verification/send` and `POST /members/email-verification/confirm` before `POST /members`.
- SMTP is configured from `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`, `SMTP_AUTH`, and `SMTP_STARTTLS_ENABLE`.
- Copy `.env.example` to `.env` and fill `MAIL_ADDRESS_MASTER`, SMTP values, and `SIGNUP_EMAIL_VERIFICATION_EXPIRE_MINUTES` before using signup email verification.
- Docker runtime also needs the same values in `C:/compose/.env`, because `C:/compose/docker-compose.yml` now forwards them to both backend containers.
- Host-specific docker compose paths are now configurable in `C:/compose/.env` through `BACKEND_BLUE_JAR_PATH`, `BACKEND_GREEN_JAR_PATH`, `CSV_DATA_HOST_PATH`, `ORACLE_DATA_HOST_PATH`, and `STREAMING_HOST_PATH`.
- Email verification request limits default to `60s cooldown`, `5 requests per email per hour`, and `20 requests per IP per hour`, and can be overridden with `SIGNUP_EMAIL_VERIFICATION_REQUEST_COOLDOWN_SECONDS`, `SIGNUP_EMAIL_VERIFICATION_REQUEST_MAX_PER_EMAIL_PER_HOUR`, and `SIGNUP_EMAIL_VERIFICATION_REQUEST_MAX_PER_IP_PER_HOUR`.
- Email verification confirm attempts are limited to `5` by default and can be overridden with `SIGNUP_EMAIL_VERIFICATION_CONFIRM_MAX_FAILURES`.
- Register UI now shows resend countdown and remaining verification attempts to match the server-side email verification limits.
- Security review and remediation guidance for the current codebase is documented in `docs/SECURITY_REVIEW_2026-02-28.md`.
- Todo calendar is now available at `/app/todos` with weekly default view, monthly/day switching, quick date buttons, and immediate create/update/delete actions.
- Todo backend uses `community.todo` with `V11__todo_item_table.sql`, authenticated `/todos` CRUD, and range query params `from_date` / `to_date`.
- Todo frontend labels in `TodoCalendar.jsx` were localized to Korean only; behavior, API wiring, and interaction logic were kept unchanged.
- Weekly todo view now lays out the full Sunday-to-Saturday week horizontally on large screens and highlights today with a distinct border/ring while keeping the existing todo interactions unchanged.
- Weekly todo cards were further compacted for readability: date headers now avoid awkward wrapping, and week-mode todo rows use denser text/action spacing while preserving the same CRUD interactions.
- Todo now has a persistent header entry point: on desktop it appears left of the user profile control, and on mobile it is exposed as a top-right icon for faster access.
- Todo was removed from the Home quick-service grid so the primary entry path is the persistent header shortcut across desktop and mobile.
- Chat now supports general file attachments in addition to images: uploaded file metadata is stored with chat messages, images render inline through `/api/chat/file/view`, and non-image attachments are downloaded through `/api/chat/file/download`.
- Chat attachment UX was improved on both full chat and floating chat: image uploads appear inline immediately with filename context, while non-image files render as download cards with a download icon, filename, and file size.
- Chat attachment uploads now expose client-side progress via `uploadFiles(..., config)`; both chat UIs show an upload progress badge while sending and keep file-type labels on downloadable attachments.
- HLS-based video streaming is now available through `community.streaming` with admin upload APIs at `/admin/streaming/videos` and user playback APIs at `/streaming/videos`.
- Streaming uploads are admin-only, allow `mp4`, `mov`, `mkv`, `webm`, and enforce a `3GB` limit with async processing states `UPLOADING/PROCESSING/READY/FAILED`.
- Admin streaming studio now supports batch upload through `/admin/streaming/videos/batch`; when multiple files are selected, each file is registered in one request and defaults its title to the original filename.
- Nginx upload proxy limit for streaming is now `3G` with request buffering disabled on `/api/` so large video uploads can reach the backend instead of stopping at the old `10M` proxy ceiling.
- Admin streaming studio now shows staged upload feedback: `파일 업로드 중 -> 서버 처리 중 -> 변환 중`, and it polls the video list while ffmpeg conversion is still running.
- Streaming assets are mounted to `/data/streaming` inside docker runtime, and the host path is controlled by `STREAMING_HOST_PATH` in `C:/compose/.env` (default `./minio-data/streaming` relative to the compose file). The same `.env` file also controls backend jar paths, CSV data mount, and Oracle data mount for machine migration.
- Backend runtime now uses prebuilt image `ffmpeg-runtime:latest`, and `server/scripts/export-runtime-image.ps1` builds/exports it to `C:/compose/backend/ffmpeg-runtime.tar` for machine migration. Additional operator notes are documented in `C:/compose/backend/ffmpeg 설명서.md`.
- `docs/CHANGELOG.md` historical mojibake block was re-encoded on 2026-03-03 to improve readability of legacy entries.
- Frontend streaming entry points are `/app/streaming` for users and `/app/admin/streaming` for admins. Streaming thumbnails and playlist URLs are served through `/api/streaming/videos/**` so nginx forwards them correctly, and non-Safari browsers use `hls.js` for HLS playback.
- Streaming list thumbnails in both user and admin views now use contain-fit styling so the full generated thumbnail is visible without cropping inside the card frame.
- The HLS player now consumes `/api/streaming/videos/{id}/hls/index.m3u8` so relative segment requests resolve to `/hls/segment_*.ts` instead of the wrong playlist root path.
- The user streaming page now opens with a board-style card list that shows thumbnail, title, description, and duration, then transitions into a separate detail playback view when a card is selected.
- The admin streaming studio now supports an `inbox` intake flow. Operators can place large videos in `C:/compose/minio-data/streaming/inbox`, scan the folder from the admin UI, and import selected stable files into the normal raw -> HLS -> thumbnail pipeline without going through Cloudflare upload limits.
