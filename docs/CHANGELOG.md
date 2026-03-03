# Community Server - Change Log

Last updated: 2026-03-03
Backend base URL: `http://localhost:8080`

## 0-127) Invest Assistant Backend MVP Added (2026-03-03)
- Scope:
  - Added a public invest assistant analysis API contract for both Korean and US stock markets.
  - Korean finance summary now uses DART annual statements, while the US path is kept as an extension-ready shell with explicit provider limitation messaging.
- Backend changes:
  - Added invest module:
    - `server/src/main/java/community/invest/controller/InvestAssistantController.java`
    - `server/src/main/java/community/invest/service/InvestAssistantService.java`
    - `server/src/main/java/community/invest/service/InvestOpinionEngine.java`
    - `server/src/main/java/community/invest/service/DartCompanyDirectoryService.java`
    - `server/src/main/java/community/invest/service/DartFinancialStatementService.java`
    - `server/src/main/java/community/invest/service/InvestMarket.java`
    - `server/src/main/java/community/invest/config/InvestProperties.java`
    - `server/src/main/java/community/invest/dto/InvestAssistantDto.java`
  - Added invest exception codes:
    - `INVEST_SYMBOL_NOT_FOUND`
    - `INVEST_DATA_NOT_FOUND`
    - `INVEST_PROVIDER_NOT_CONFIGURED`
  - Added config:
    - `invest.dart.api-key`
    - `invest.dart.base-url`
- API:
  - `GET /invest/analysis?market=KR|US&symbol=...`
- Verification:
  - `cd server && .\\gradlew.bat compileJava` planned

## 0-128) Compose DART Env Wiring Added (2026-03-03)
- Scope:
  - Added DART API key env wiring for docker compose backend containers.
- Changes:
  - Updated `C:/compose/docker-compose.yml`:
    - added `DART_API_KEY` for `backend-blue`
    - added `DART_API_KEY` for `backend-green`
  - Updated `C:/compose/.env`:
    - added `DART_API_KEY=` placeholder
- Verification:
  - File update only; compose restart not executed in this task.

## 0-119) Bunker Facility Finder Added (2026-02-28)
- Request:
  - Add `Bunker_Dataset.csv` support with the same facility flow used by the existing finder modules.
- Backend changes:
  - Added bunker module:
    - `server/src/main/java/community/facility/bunker/entity/BunkerLot.java`
    - `server/src/main/java/community/facility/bunker/dto/BunkerDto.java`
    - `server/src/main/java/community/facility/bunker/repository/BunkerLotRepository.java`
    - `server/src/main/java/community/facility/bunker/service/BunkerService.java`
    - `server/src/main/java/community/facility/bunker/service/BunkerCoordinateBackfillService.java`
    - `server/src/main/java/community/facility/bunker/controller/BunkerController.java`
    - `server/src/main/java/community/facility/bunker/controller/AdminBunkerController.java`
  - Added config and migration:
    - `server/src/main/java/community/config/BunkerGeocodeExecutorConfig.java`
    - `server/src/main/resources/db/migration/V9__bunker_lot_table.sql`
    - `server/src/main/resources/application.yml`
  - New APIs:
    - `GET /bunkers/lots`
    - `POST /admin/bunker/import`
- Frontend changes:
  - Added:
    - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/BunkerFinder.jsx`
  - Updated:
    - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/FacilityFinder.jsx`
      - Added bunker tab with the shared map/list/detail flow.
- Validation:
  - `cd server && .\\gradlew.bat compileJava` passed.
  - `cd C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui && npm run build` passed.

## 0-120) Bunker CSV Import Path Fix (2026-02-28)
- Issue:
  - Bunker admin import sent `C:/compose/minio-data/csv_data/Bunker_Dataset.csv`, which fails inside docker runtime where facility CSV files are mounted under `/data/csv_data`.
- Changes:
  - Updated:
    - `server/src/main/java/community/facility/bunker/service/BunkerService.java`
      - Added bunker CSV path fallback from Windows host path to container path.
      - Changed missing-file handling to return a validation error instead of a generic 500.
    - `server/src/main/java/community/exception/BusinessLogicException.java`
    - `server/src/main/java/community/exception/ExceptionController.java`
      - Business exceptions can now expose a specific message.
    - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/BunkerFinder.jsx`
      - Default CSV path changed to `/data/csv_data/Bunker_Dataset.csv`.
- Validation:
  - `cd server && .\\gradlew.bat compileJava` passed.
  - `cd C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui && npm run build` passed.

## 0-118) API Change Checklist UTF-8 Recovery (2026-02-28)
- Request:
  - Restore broken Korean text encoding in `docs/API_CHANGE_CHECKLIST.md`.
- Changes:
  - Updated:
    - `docs/API_CHANGE_CHECKLIST.md`
      - Rewrote the checklist with readable UTF-8 Korean content.
    - `README.md`
      - Added an operation note about the checklist encoding recovery.
- Validation:
  - Re-opened the markdown files and confirmed readable Korean text.
  - Compile/test skipped because this was a docs-only change.

## 0-117) API Key Config Unified Into `application.yml` (2026-02-27)
- Request:
  - Manage API key settings in a single file (`application.yml`) instead of `application-api-key.yml`.
- Changes:
  - Updated:
    - `server/src/main/resources/application.yml`
      - Added/kept unified key settings:
        - `naver.client.id: ${NAVER_MAP_CLIENT_ID:}`
        - `naver.client.secret: ${NAVER_MAP_CLIENT_SECRET:}`
        - `naver.openapi.client-id: ${NAVER_OPENAPI_CLIENT_ID:}`
        - `naver.openapi.client-secret: ${NAVER_OPENAPI_CLIENT_SECRET:}`
      - Removed `spring.profiles.include: api-key`.
  - Deleted:
    - `server/src/main/resources/application-api-key.yml`
- Validation:
  - `cd server && .\\gradlew.bat compileJava` passed.

## 0-116) NAVER_MAP_CLIENT_* Environment Variable Conversion (2026-02-27)
- Request:
  - Convert `NAVER_MAP_CLIENT_ID` and secret to environment-variable based configuration.
- Changes:
  - Updated:
    - `server/src/main/resources/application-api-key.yml`
      - `naver.client.id: ${NAVER_MAP_CLIENT_ID:}`
      - `naver.client.secret: ${NAVER_MAP_CLIENT_SECRET:}`
  - Deployment env wiring:
    - `C:/compose/docker-compose.yml`
      - Added `NAVER_MAP_CLIENT_ID`, `NAVER_MAP_CLIENT_SECRET` for `backend-blue` / `backend-green`
    - `C:/compose/.env`
      - Added empty placeholders for `NAVER_MAP_CLIENT_ID`, `NAVER_MAP_CLIENT_SECRET`
- Validation:
  - `cd server && .\\gradlew.bat compileJava` passed.

## 0-115) Naver News Key Source Unified to `naver.openapi.*` (2026-02-27)
- Request:
  - Make news search read the same key source as address local-search (`naver.openapi.*`).
- Changes:
  - Updated:
    - `server/src/main/java/community/naver/service/NaverClient.java`
  - Property binding:
    - `naver_open.id` -> `naver.openapi.client-id`
    - `naver_open.secret` -> `naver.openapi.client-secret`
- Validation:
  - `cd server && .\\gradlew.bat compileJava` passed.

## 0-114) News/OpenAPI Key Unification via Env (2026-02-27)
- Request:
  - Use the same env-based OpenAPI key for News API and address local-search fallback.
- Changes:
  - Updated:
    - `server/src/main/resources/application-api-key.yml`
  - `naver_open.id/secret` now read from:
    - `NAVER_OPENAPI_CLIENT_ID`
    - `NAVER_OPENAPI_CLIENT_SECRET`
  - `naver.client.id/secret` switched to env-first form (`NAVER_MAP_CLIENT_*`) with existing defaults.
- Validation:
  - `cd server && .\\gradlew.bat compileJava` passed.

## 0-113) Address Suggest Key-Split Support (2026-02-27)
- Issue:
  - Building-name suggest still empty because both place-search fallbacks returned `401 Unauthorized`.
- Changes:
  - Updated:
    - `server/src/main/java/community/common/location/service/LocationSearchService.java`
    - `server/src/main/resources/application.yml`
  - Added separate OpenAPI key config:
    - `naver.openapi.client-id` (`NAVER_OPENAPI_CLIENT_ID`)
    - `naver.openapi.client-secret` (`NAVER_OPENAPI_CLIENT_SECRET`)
  - OpenAPI fallback now uses dedicated keys first, then falls back to existing `naver.client.*`.
- Validation:
  - `cd server && .\\gradlew.bat compileJava` passed.

## 0-112) Address Suggest OpenAPI Local Fallback (2026-02-27)
- Request:
  - Make building-name queries (e.g. apartment names) return relevant suggestions.
- Root cause found:
  - NCP place-search (`map-place`) was unauthorized in runtime, so suggest fallback was skipped.
- Backend changes:
  - Updated:
    - `server/src/main/java/community/common/location/service/LocationSearchService.java`
  - Added fallback chain:
    - geocode suggest -> NCP place-search -> OpenAPI local search
  - Added relevance ranking and dedup merge for fallback candidates.
- Validation:
  - `cd server && .\\gradlew.bat compileJava` passed.

## 0-111) Address Suggest Relevance Fallback (Top 5) (2026-02-27)
- Request:
  - Return relevant address candidates (3~5) even for partial road names or building names.
- Backend changes:
  - Updated:
    - `server/src/main/java/community/common/location/service/LocationSearchService.java`
  - Suggest strategy:
    - First, use geocode-native candidates.
    - If insufficient, fallback to place-search candidates.
    - Merge deduplicated candidates and sort fallback candidates by relevance score.
- Frontend changes:
  - Updated:
    - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/common/AddressSearchBox.jsx`
  - Request `limit` changed from `8` to `5`.
- Validation:
  - `cd server && .\\gradlew.bat compileJava` passed.
  - `cd C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui && npm run build` passed.

## 0-110) Address Suggest IME/Duplicate Request Guard (2026-02-27)
- Request:
  - Investigate why address suggest seemed to fire twice with one empty and one valid response.
- Root cause:
  - Input composition states (Korean IME) sent intermediate query values.
  - Same query value could be re-requested by local input transitions.
- Frontend changes:
  - Updated:
    - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/common/AddressSearchBox.jsx`
  - Added guards:
    - Skip suggest calls while IME composition is in progress.
    - Prevent duplicate suggest requests for the same trimmed keyword.
    - Clear suggestion state on short query and after geocode selection.
- Validation:
  - `cd C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui && npm run build` passed.

## 0-109) Disable Startup CSV Auto-Import (2026-02-27)
- Request:
  - Prevent duplicate startup imports.
  - Disable startup auto-import and use manual import only.
- Config changes:
  - Updated [application.yml]:
    - `parking.csv.auto-import-on-startup: false`
    - `restroom.csv.auto-import-on-startup: false`
    - `library.csv.auto-import-on-startup: false`
- Effect:
  - On server start, CSV import/backfill does not run automatically.
  - Import runs only when admin manual import API is executed.
- Validation:
  - `cd server && .\\gradlew.bat compileJava` passed.

## 0-108) Library Filtering Strategy Change (2026-02-27)
- Request:
  - Keep backend library search as full-data fetch in radius/limit scope.
  - Move type/keyword/sort filtering to frontend local filtering for UI consistency with Facility tabs.
- Backend changes:
  - Updated:
    - `server/src/main/java/community/facility/library/controller/LibraryController.java`
    - `server/src/main/java/community/facility/library/service/LibraryService.java`
    - `server/src/main/java/community/facility/library/repository/LibraryLotRepository.java`
  - Removed backend-side `library_type`, `keyword`, `sort` filtering from library search path.
  - Backend now returns candidates by radius and limit, sorted by distance only.
- Frontend behavior:
  - `LibraryFinder` uses fetched list and applies `libraryType`, `keyword`, and `sort` in client state.
- Validation:
  - `cd server && .\\gradlew.bat compileJava` passed.
  - `cd C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui && npm run build` passed.

## 0-107) Facility Library Finder (CSV) Added (2026-02-27)
- Request:
  - Add `Library_Dataset.csv`-based facility feature under `community.facility`.
  - Keep UI flow consistent with existing parking/restroom tabs in Facility Finder.
- Backend changes:
  - Added module:
    - `server/src/main/java/community/facility/library/entity/LibraryLot.java`
    - `server/src/main/java/community/facility/library/dto/LibraryDto.java`
    - `server/src/main/java/community/facility/library/repository/LibraryLotRepository.java`
    - `server/src/main/java/community/facility/library/service/LibraryService.java`
    - `server/src/main/java/community/facility/library/service/LibraryCoordinateBackfillService.java`
    - `server/src/main/java/community/facility/library/controller/LibraryController.java`
    - `server/src/main/java/community/facility/library/controller/AdminLibraryController.java`
  - Added executor config:
    - `server/src/main/java/community/config/LibraryGeocodeExecutorConfig.java`
  - Added Flyway migration:
    - `server/src/main/resources/db/migration/V8__library_lot_table.sql`
  - Added config:
    - `library.csv.path`
    - `library.csv.auto-import-on-startup`
    - `library.geocode.*`
- Frontend changes:
  - Added page:
    - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/LibraryFinder.jsx`
  - Updated tabs:
    - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/FacilityFinder.jsx`
    - Added third tab `도서관` with parking/restroom-like map/list/detail flow.
- Validation:
  - `cd server && .\\gradlew.bat compileJava` passed.
  - `cd C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui && npm run build` passed.
> Historical recovery note: entries in this block had unrecoverable mojibake in the stored file.
> The section titles were preserved, and the broken body text was replaced with a readable placeholder on 2026-03-03.

## 0-106) Calculator + ChatGPT Module Removal (2026-02-27)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-105) globaldto -> common/dto Migration (2026-02-27)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-104) Board SearchType Refactor (Step 1~3) (2026-02-27)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-103) Auth Error JSON Snapshot Test Added (2026-02-27)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-102) ErrorResponse Single-Source Refactor (2026-02-27)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-101) Parking Import Post-Trigger Geocode Backfill (2026-02-27)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-100) Restroom Import Post-Trigger Geocode Backfill (2026-02-27)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-99) CSV Ingest Parser Common Utility Refactor (Behavior Preserved) (2026-02-27)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-96) Oracle XE Usage Check Script (Host Log Storage) (2026-02-27)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-97) Facility Finder Tab Integration (Parking + Restroom) (2026-02-27)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-98) Restroom CSV Import Precision Hotfix (2026-02-27)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-95) Meeting Optimizer Korean Copy Unification (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-94) Meeting Optimizer Frontend UX Upgrade Bundle (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-93) Meeting Optimizer Map-Pick Label Korean Localization (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-92) Meeting Optimizer Time Display + Map Pick Target UX (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-91) Parking Keyword Local Filter + Numeric Input UX Fix (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-90) Parking Address Search Button Flow Update (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-89) Geocode Fix for Postcode Basement Suffix (e.g., "지??19") (2026-02-26)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-88) Directions Policy Update (Default 5, Optional 15) (2026-02-26)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-87) Postcode Address Suffix Normalization for Geocode Stability (2026-02-26)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-86) Optimizer Address UX Upgrade (Detailed Address + Click-to-Postcode) (2026-02-26)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-85) Blue-Green Readiness Failure Recovery (Flyway V5 Checksum) (2026-02-26)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-84) Daum Postcode Integration for Address UX (2026-02-26)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-83) Meeting Optimizer Road-Time Upgrade + Top3 Candidate UI (2026-02-26)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-82) Mypage Edit Address Search + Single Address Save (2026-02-26)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-81) Register Address Persisted as Single Field (2026-02-26)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-80) Register Detail Address Field Added (2026-02-26)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-79) Geocode 502 Mitigation for Place API Unauthorized (2026-02-26)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-78) Geocode Error Code Split + Keyword Fallback (2026-02-26)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-77) Full Verification Run for Address Search/Register Changes (2026-02-26)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-76) Register Optional Address Input + Address Search Popup (2026-02-26)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-75) Common Address APIs + Shared Address Component (2026-02-26)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-74) Parking Current Location Retry Button (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-73) Parking Current Location Accuracy + Auto-Move Guard (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-72) SQL Portability Rule Added (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-57) DB Timestamp Timezone Fix (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-58) Chat Timestamp Forward Fix (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-59) Parking CSV Import + Search API (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-60) Parking Finder Screen (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-61) Parking Finder Advanced UI (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-62) Parking CSV Encoding Fallback Fix (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-63) Parking Map White-Screen Fix (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-64) Admin Parking CSV Path Fix (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-65) Parking Map Manual Location Pick (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-66) Parking Long-Press Fallback (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-67) Parking Selected-Lot Detail Panel (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-68) Mobile Detail Transition + Marker Cleanup (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-69) Parking Fee Filter 3-State + Enter Search (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-70) Parking Keyword-to-Center Geocode (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-71) Parking Action Button Layout Update (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-11) Member Withdrawal Soft-Delete Update (2026-02-24)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-12) Member Reactivation Signup Update (2026-02-24)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0) API Collaboration Quick Start (2026-02-21)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0) Agent Collaboration Rules (2026-02-21)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-2) 규칙 문서 변�??�칙 (2026-02-21)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-1) YAML 기반 코딩 체크?�인??(2026-02-21)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-3) Migration & Release Rules (2026-02-21)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-4) API Contract & Error Code Rules (2026-02-21)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-5) Observability & Incident Rules (2026-02-21)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-6) UI Smoke Rules (2026-02-21)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-7) Incident SLA (2026-02-21)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-8) Release Note Template (2026-02-21)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-9) Queue/Ranking/Anomaly Update (2026-02-21)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-10) Admin Messenger & Report Update (2026-02-22)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-11) Role Management Update (2026-02-22)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-12) ROLE_MASTER Bootstrap Update (2026-02-22)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-13) Security Smoke Test Update (2026-02-22)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-14) Admin Access Split Fix (2026-02-22)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-15) Admin Core Ops Update (2026-02-22)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-16) Login Stability Fix (2026-02-22)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-17) OAuth2 Domain Redirect Compatibility Fix (2026-02-23)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 1) Goal
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 2) Auth and Token Rules
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 3) Role Rules (USER / ADMIN)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 4) Page-by-Page API Mapping
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 5) Recommended Frontend Structure
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 6) Implementation Order (Suggested)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 7) Error Handling Contract
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 8) Quick Test Checklist
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 9) Notes
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 10) Authorization Policy Update (2026-02-17)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 10-1) Rank API Stabilization (2026-02-17)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 10-2) Level Rank 500 Fix (2026-02-17)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 12) bootJar ?�동 배포 ?�일 교체 (2026-02-17)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 11) Stats API Update (2026-02-17)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 15) Group Time Optimizer (Time Block Tetris)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-10) Admin Anomaly UI Link (2026-02-21)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-11) Verification Log (2026-02-21)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-12) Admin Dashboard Composition (2026-02-21)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-13) Admin Anomaly Console Backend (2026-02-21)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-21) Sanction Login UX Update (2026-02-23)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-22) Admin Release Request Inbox (2026-02-23)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-23) Sanction UX Hardening (2026-02-23)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-24) Release Request Parsing Fallbacks (2026-02-23)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-25) Moderation Hidden Payload Type Fix (2026-02-23)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-26) Admin Notification Mark-Read Fix (2026-02-23)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-27) Admin Operations Encoding Recovery (2026-02-23)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-28) Member 360 Keyword Candidate Search (2026-02-23)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-29) Bulk Moderation Search-Select UX (2026-02-23)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-30) Bulk Moderation Action Buttons Split (2026-02-23)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-31) Home Banner Slider + Admin Banner Management (2026-02-23)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-32) Banner Impression/Click Event Logging (2026-02-23)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-33) AdSense-Ready Banner Extension + List Selection Edit (2026-02-23)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-34) AdSense Consent + ads.txt Readiness (2026-02-23)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-35) Level System Upgrade (2026-02-23)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-18) Register Phone Auto-Format UX Fix (2026-02-23)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-19) OAuth Redirect URI Mismatch Hardening (2026-02-23)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-20) Comment Encoding Recovery (2026-02-23)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-21) 502 Bad Gateway Recovery (2026-02-23)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-22) Google OAuth Auto-Provision & Link Fix (2026-02-23)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-23) Login 500 Recovery (AuthDto Class Loading) (2026-02-23)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-25) OAuth2 Redirect Loop Hardening (2026-02-23)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-26) Signup Password Validation Fix (2026-02-23)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-27) Signup Email Duplicate Check + Stability Guard (2026-02-23)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-36) Profile Image Proxy Rendering Fix (2026-02-23)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-37) Frontend Profile Image URL Normalization (2026-02-23)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-38) Blue-Green Semi-Auto Deploy Bootstrap (2026-02-24)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-39) Frontend Static Serving Migration (2026-02-24)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-40) Frontend Build OutDir Relocation (2026-02-24)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-41) Current Ops Environment Summary (2026-02-24)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-42) Frontend Source Path & Build Command Note (2026-02-23)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-43) Image Upload 500 Fix (2026-02-24)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-44) Blue-Green Deploy Script Runtime Fix (2026-02-24)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-45) Blue-Green Switching Failure Root Cause & Recovery (2026-02-24)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-46) White Screen Mitigation (2026-02-24)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-47) Module MIME Error Mitigation (2026-02-24)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-48) Nginx MIME Rule Hardening & Config Recovery (2026-02-24)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-49) Image Upload 500 (Multipart Header) Fix (2026-02-24)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-50) Withdrawn Member Reactivation Signup (2026-02-24)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-51) Reactivation E2E Test Added (2026-02-24)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-52) OAuth2 Withdrawn Account Reactivation Fix (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-53) OAuth2 Reactivation Test Added (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-54) Reactivation Smoke Task Added (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-55) authProvider Conversion + OAuth Reauth Withdrawal (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-56) Legacy GOOGLE Column Drop Migration (2026-02-25)
- Summary:
  - Legacy body text in this entry was irreversibly corrupted by encoding damage.
  - The section title was kept so historical ordering and topic tracking remain readable.

## 0-121) Signup Email Verification Gate (2026-02-28)
- Scope:
  - Local signup now blocks `POST /members` until the email address has completed verification.
  - Registration UI now guides duplicate email check, verification-code send, verification-code confirm, and final signup submit.
- Backend:
  - Added `signup_verification` table and `V10__signup_verification_table.sql`.
  - Added `POST /members/email-verification/send`.
  - Added `POST /members/email-verification/confirm`.
  - Added domain errors:
    - `EMAIL_VERIFICATION_REQUIRED`
    - `EMAIL_VERIFICATION_NOT_FOUND`
    - `EMAIL_VERIFICATION_CODE_INVALID`
    - `EMAIL_VERIFICATION_CODE_EXPIRED`
- Frontend:
  - Updated `client/api-client-ui/src/pages/Register.jsx` for the new gated signup flow.
- Config:
  - Added SMTP placeholders in `server/src/main/resources/application.yml`:
    - `SMTP_HOST`
    - `SMTP_PORT`
    - `SMTP_USERNAME`
    - `SMTP_PASSWORD`
    - `SMTP_AUTH`
    - `SMTP_STARTTLS_ENABLE`
- Verification:
  - `cd server && .\gradlew.bat compileJava`
  - `cd server && .\gradlew.bat test --tests "community.member.MemberReactivationIntegrationTest"`
  - `cd C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui && npm run build`

## 0-122) SMTP .env Template Added (2026-02-28)
- Scope:
  - Added a project `.env` template for signup email verification settings.
- Changes:
  - Added `.env.example` with:
    - `MAIL_ADDRESS_MASTER`
    - `SMTP_HOST`
    - `SMTP_PORT`
    - `SMTP_USERNAME`
    - `SMTP_PASSWORD`
    - `SMTP_AUTH`
    - `SMTP_STARTTLS_ENABLE`
    - `SIGNUP_EMAIL_VERIFICATION_EXPIRE_MINUTES`
  - Updated `.gitignore` to exclude local `.env` files while keeping `.env.example` committed.
  - Updated `server/src/main/resources/application.yml` so sender address and verification expiry also read from env.
- Verification:
  - `cd server && .\gradlew.bat compileJava`

## 0-123) Compose SMTP Env Wiring (2026-02-28)
- Scope:
  - Wired Gmail SMTP-related env vars into docker compose backend containers.
- Changes:
  - Updated `C:/compose/docker-compose.yml`:
    - added `MAIL_ADDRESS_MASTER`
    - added `SMTP_HOST`
    - added `SMTP_PORT`
    - added `SMTP_USERNAME`
    - added `SMTP_PASSWORD`
    - added `SMTP_AUTH`
    - added `SMTP_STARTTLS_ENABLE`
    - added `SIGNUP_EMAIL_VERIFICATION_EXPIRE_MINUTES`
  - Updated `C:/compose/.env` with Gmail-oriented placeholders:
    - `MAIL_ADDRESS_MASTER=yourgmail@gmail.com`
    - `SMTP_HOST=smtp.gmail.com`
    - `SMTP_PORT=587`
    - `SMTP_USERNAME=yourgmail@gmail.com`
    - `SMTP_PASSWORD=`
    - `SMTP_AUTH=true`
    - `SMTP_STARTTLS_ENABLE=true`
    - `SIGNUP_EMAIL_VERIFICATION_EXPIRE_MINUTES=30`
- Note:
  - `SMTP_PASSWORD` must be filled with a Google app password, not the normal account password.

## 0-124) Signup Email Verification Request Rate Limit (2026-02-28)
- Scope:
  - Added server-side throttling for signup email verification send requests.
- Changes:
  - Backend:
    - Added `EMAIL_VERIFICATION_REQUEST_RATE_LIMITED(429)`.
    - Added Redis-backed email verification request limits in `SignupVerificationService`.
    - Added `ClientIpResolver` for `X-Forwarded-For` aware IP extraction.
  - Default limits:
    - same email cooldown: `60s`
    - per-email hourly limit: `5`
    - per-IP hourly limit: `20`
  - Config overrides:
    - `SIGNUP_EMAIL_VERIFICATION_REQUEST_COOLDOWN_SECONDS`
    - `SIGNUP_EMAIL_VERIFICATION_REQUEST_MAX_PER_EMAIL_PER_HOUR`
    - `SIGNUP_EMAIL_VERIFICATION_REQUEST_MAX_PER_IP_PER_HOUR`
  - Updated `.env.example` and `README.md`.
- Verification:
  - `cd server && .\gradlew.bat compileJava`
  - `cd server && .\gradlew.bat test --tests "community.member.MemberReactivationIntegrationTest"`

## 0-125) Signup Email Verification Confirm Failure Limit (2026-02-28)
- Scope:
  - Added server-side limit for invalid email verification code confirmations.
- Changes:
  - Backend:
    - Added `EMAIL_VERIFICATION_ATTEMPTS_EXCEEDED(429)`.
    - Count invalid verification code attempts per email in Redis.
    - Block further confirm requests after `5` invalid attempts by default.
    - Clear failure count when a new verification code is issued or verification succeeds.
  - Config override:
    - `SIGNUP_EMAIL_VERIFICATION_CONFIRM_MAX_FAILURES`
    - default: `5`
- Verification:
  - `cd server && .\gradlew.bat compileJava`
  - `cd server && .\gradlew.bat test --tests "community.member.MemberReactivationIntegrationTest"`

## 0-126) Signup Verification UX Feedback (2026-02-28)
- Scope:
  - Added frontend feedback for signup email verification cooldown and remaining confirmation attempts.
- Changes:
  - Updated `client/api-client-ui/src/pages/Register.jsx`:
    - resend button shows countdown while cooldown is active
    - confirmation area shows remaining verification attempts
    - verification status text is surfaced more clearly
  - Also rewrote the page as readable UTF-8 text to remove the previous broken UI strings.
- Verification:
  - `cd C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui && npm run build`

## 0-127) Invest Assistant US Live Provider + V2 Expansion (2026-03-03)
- Scope:
  - Extended invest assistant so US analysis uses a live provider.
  - Added v2 API payloads for news/issues, technical indicators, and compare cards.
  - Expanded KR v2 to include Naver news issue cards and DART-based comparisons.
- Changes:
  - Backend:
    - Added `AlphaVantageInvestService` for US quote, overview, daily-history, and news-sentiment fetches.
    - Added `UsTechnicalIndicatorCalculator` for server-side SMA/RSI/MACD calculations.
    - Added `KrInvestNewsService` to map Naver news search results into invest v2 issue cards.
    - Extended `GET /invest/analysis` with additive `price_snapshot` for US live data.
    - Added `GET /invest/analysis/v2`.
  - Config:
    - added `invest.us.alpha-vantage.api-key`
    - added `ALPHA_VANTAGE_API_KEY` placeholder to repo `.env.example`
  - Ops:
    - updated `C:/compose/.env` with `ALPHA_VANTAGE_API_KEY=`
    - updated `C:/compose/docker-compose.yml` so both backend containers receive `ALPHA_VANTAGE_API_KEY`
  - Docs:
    - updated `README.md`
    - added `docs/INVEST_ASSISTANT_V2.md`
- Verification:
  - `cd server && .\gradlew.bat compileJava`
  - `cd server && $env:GRADLE_USER_HOME='C:\Users\honeybadger\Desktop\ctfmon_project\CommunityServer\server\.gradle-test-home'; .\gradlew.bat test --tests "community.invest.service.*"`

## 0-129) Invest Assistant KIS Price Provider Wiring (2026-03-03)
- Scope:
  - Added Korea Investment Open API wiring for KR and US price snapshots.
  - Added env/compose placeholders for KIS app credentials.
- Changes:
  - Backend:
    - Added `KisInvestPriceService` with OAuth token issuance and current price lookup.
    - KR invest analysis now returns `price_snapshot` from KIS when configured.
    - US invest analysis now prefers KIS for `price_snapshot` and keeps Alpha Vantage for overview/news/indicators.
    - KR comparison cards now include KIS price and change percent when configured.
    - US comparison cards now prefer KIS price and change percent when configured.
  - Config:
    - added `invest.kis.enabled`
    - added `invest.kis.mock`
    - added `invest.kis.app-key`
    - added `invest.kis.app-secret`
    - added `invest.kis.base-url`
    - added `invest.kis.mock-base-url`
    - added repo `.env.example` placeholders:
      - `KIS_ENABLED`
      - `KIS_MOCK`
      - `KIS_APP_KEY`
      - `KIS_APP_SECRET`
  - Ops:
    - updated `C:/compose/.env` with blank `KIS_*` placeholders
    - updated `C:/compose/docker-compose.yml` so both backend containers receive `KIS_*`
- Verification:
  - `cd server && .\gradlew.bat compileJava`
  - `cd server && $env:GRADLE_USER_HOME='C:\Users\honeybadger\Desktop\ctfmon_project\CommunityServer\server\.gradle-test-home'; .\gradlew.bat test --tests "community.invest.service.*"`

## 0-130) Invest Symbol Autocomplete (2026-03-03)
- Scope:
  - Added company-name / ETF-name autocomplete for the invest screen.
- Changes:
  - Backend:
    - added `GET /invest/symbols/suggest?market=KR|US&query=...&limit=...`
    - KR suggestions use cached DART corp directory matches
    - US suggestions use Alpha Vantage `SYMBOL_SEARCH`
  - Frontend:
    - invest symbol input now behaves like an autocomplete search box
    - selecting a suggestion stores the matched symbol code and then runs analysis with that code
- Verification:
  - `cd server && .\gradlew.bat compileJava`
  - `cd C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui && npm run build`

## 0-131) Invest Assistant V3 Recommendation Layer (2026-03-03)
- Scope:
  - Finished the paused invest-assistant follow-up by documenting and validating the new `v3` payload.
  - Added regression tests around weighted recommendation output and missing-data fallback behavior.
- Changes:
  - Backend:
    - exposed `GET /invest/analysis/v3`
    - kept `v3` response additive with:
      - `available_sections`
      - `valuation`
      - `sentiment_snapshot`
      - `etf_profile`
      - `recommendation`
  - Tests:
    - updated `server/src/test/java/community/invest/service/InvestOpinionEngineTest.java`
      - added positive-signal recommendation coverage
      - added missing-input low-confidence fallback coverage
  - Docs:
    - updated `README.md`
    - expanded `docs/INVEST_ASSISTANT_V2.md` into a shared invest assistant API design note covering `v2` and `v3`
  - Cleanup:
    - replaced deprecated `BigDecimal.ROUND_HALF_UP` with `RoundingMode.HALF_UP`
- Verification:
  - `cd server && .\gradlew.bat compileJava`
  - `cd server && $env:GRADLE_USER_HOME='C:\Users\honeybadger\Desktop\ctfmon_project\CommunityServer\server\.gradle-test-home'; .\gradlew.bat test --tests "community.invest.service.*"`

## 0-132) Invest Screen UTF-8 Recovery + V3 Wiring (2026-03-03)
- Scope:
  - Restored the frontend invest screen text from broken mojibake.
  - Wired the screen to load and render `GET /invest/analysis/v3` together with existing v1/v2 responses.
- Changes:
  - Frontend:
    - rewrote `client/api-client-ui/src/pages/InvestAssistant.jsx`
    - restored Korean labels/messages/placeholders
    - added parallel `v3` fetch
    - surfaced recommendation, valuation, sentiment, and available-section data on the page
- Verification:
  - `cd C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui && npm run build`

## 0-133) Invest Current-Price Chart Tabs (2026-03-03)
- Scope:
  - Added current-price chart support to the invest screen with `일봉 / 주봉 / 월봉` tabs after symbol search.
- Changes:
  - Backend:
    - added `GET /invest/chart?market=KR|US&symbol=...&interval=DAY|WEEK|MONTH`
    - added `InvestChartDto`
    - added `InvestChartService`
    - US chart data now uses Alpha Vantage daily history with server-side week/month aggregation
    - KR chart data now uses KIS domestic daily history with server-side week/month aggregation
  - Tests:
    - added `server/src/test/java/community/invest/service/InvestChartServiceTest.java`
  - Frontend:
    - updated `client/api-client-ui/src/pages/InvestAssistant.jsx`
    - added current-price line chart rendering and interval tabs
    - chart fetch now runs against `/invest/chart`
- Verification:
  - `cd server && .\gradlew.bat compileJava`
  - `cd server && $env:GRADLE_USER_HOME='C:\Users\honeybadger\Desktop\ctfmon_project\CommunityServer\server\.gradle-test-home'; .\gradlew.bat test --tests "community.invest.service.*"`
  - `cd C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui && npm run build`
