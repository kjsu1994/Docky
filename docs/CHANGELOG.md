# Community Server - Change Log

Last updated: 2026-02-28
Backend base URL: `http://localhost:8080`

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
## 0-106) Calculator + ChatGPT Module Removal (2026-02-27)
- ?붿껌?ы빆:
  - 誘몄궗??湲곕뒫?쇰줈 ?먮떒??`calculator`, `chatgpt` 紐⑤뱢 ?쒓굅.
- 蹂寃??뚯씪:
  - ??젣:
    - `server/src/main/java/community/calculator/controller/CalculatorController.java`
    - `server/src/main/java/community/calculator/service/CalculatorService.java`
    - `server/src/main/java/community/calculator/dto/Calculator.java`
    - `server/src/main/java/community/chatgpt/controller/ChatGptController.java`
    - `server/src/main/java/community/chatgpt/service/ChatGptService.java`
    - `server/src/main/java/community/chatgpt/dto/ChatGptDto.java`
    - `server/src/main/java/community/config/ChatGptConfig.java`
  - ?섏젙:
    - `server/src/main/resources/application.yml` (`chat-gpt.secret-key` ?ㅼ젙 ?쒓굅)
    - `README.md`
- 寃利?
  - 李몄“ ?붿뿬 寃??
    - `community.calculator`, `community.chatgpt`, `ChatGptConfig`, `/calculators`, `/gpt`, `chat-gpt` 誘멸?異?
  - `cd server && .\\gradlew.bat compileJava` ?깃났

## 0-105) globaldto -> common/dto Migration (2026-02-27)
- ?붿껌?ы빆:
  - `globaldto` 怨듯넻 ?묐떟 ?섑띁瑜?`common` ?곸뿭?쇰줈 ?뺣━.
- 蹂寃??뚯씪:
  - `server/src/main/java/community/common/dto/SingleResponseDto.java` (?좉퇋)
  - `server/src/main/java/community/common/dto/MultiResponseDto.java` (?좉퇋)
  - `server/src/main/java/community/common/dto/PageInfo.java` (?좉퇋)
  - `server/src/main/java/community/globaldto/SingleResponseDto.java` (??젣)
  - `server/src/main/java/community/globaldto/MultiResponseDto.java` (??젣)
  - `server/src/main/java/community/globaldto/PageInfo.java` (??젣)
  - `server/src/main/java/community/**/controller/*.java` (import 寃쎈줈 ?쇨큵 蹂寃?
  - `README.md`
- 諛섏쁺 ?댁슜:
  - ?⑦궎吏 湲곗???`community.globaldto` -> `community.common.dto`濡??듭씪.
  - 湲곗〈 而⑦듃濡ㅻ윭 ?묐떟 ?섑띁 ?ъ슜 諛⑹떇? ?좎??섍퀬 import留?援먯껜.
- 寃利?
  - `cd server && .\\gradlew.bat compileJava` ?깃났

## 0-104) Board SearchType Refactor (Step 1~3) (2026-02-27)
- ?붿껌?ы빆:
  - `type/searchType` 援ъ“瑜??덉쟾???뺥빀???좎?蹂댁닔??湲곗??쇰줈 由ы뙥?곕쭅.
- 蹂寃??뚯씪:
  - `server/src/main/java/community/board/search/SearchType.java` (?좉퇋)
  - `server/src/main/java/community/board/controller/BoardController.java`
  - `server/src/main/java/community/board/service/BoardService.java`
  - `server/src/main/java/community/board/repository/BoardRepository.java`
  - `server/src/main/java/community/type/SearchType.java` (??젣)
  - `README.md`
- 諛섏쁺 ?댁슜:
  - 1?④퀎(?덉쟾??:
    - 而⑦듃濡ㅻ윭?먯꽌 `searchType`??臾몄옄?대줈 諛쏄퀬 `SearchType.from(...)`?쇰줈 ?덉쟾 ?뚯떛.
    - 媛??꾨씫/?ㅼ엯????`ALL` fallback?쇰줈 泥섎━??寃??API媛 源⑥?吏 ?딅룄濡?蹂닿컯.
  - 2?④퀎(湲곕뒫 ?뺥빀??:
    - 湲곗〈 enum???덈뜕 `NAME` 寃?됱쓣 ?ㅼ젣 援ы쁽.
    - `BoardRepository.findByKindOfBoardAndBoardCreatorContainingAndHiddenYnFalse(...)` 異붽?.
  - 3?④퀎(援ъ“ ?뺣━):
    - `SearchType`??`community.type`?먯꽌 寃뚯떆???꾨찓???대? `community.board.search`濡??대룞.
- 寃利?
  - `cd server && .\\gradlew.bat compileJava` ?깃났

## 0-103) Auth Error JSON Snapshot Test Added (2026-02-27)
- ?붿껌?ы빆:
  - ?몄쬆 ?ㅽ뙣 ?묐떟 ?щ㎎ 蹂寃??뚭?瑜?諛⑹??섍린 ?꾪븳 ?ㅻ깄???깃꺽 ?뚯뒪??異붽?.
- 蹂寃??뚯씪:
  - `server/src/test/java/community/auth/utils/ErrorResponderTest.java`
  - `README.md`
- 寃利?踰붿쐞:
  - `ErrorResponder.sendErrorResponse(HttpStatus)`
  - `ErrorResponder.sendErrorResponse(ExceptionCode)`
  - `ErrorResponder.sendErrorResponse(ExceptionCode, message)`
  - `ErrorResponder.sendAccountLockedResponse(...)`
- 寃利??ъ씤??
  - ?듭떖 怨꾩빟 ?꾨뱶(`status`, `code`, `message`)媛 湲곕?媛믪쑝濡??좎??섎뒗吏 ?뺤씤.
  - ?몄쬆 ?ㅽ뙣 ?묐떟?먯꽌 遺덊븘?뷀븳 validation ?곸꽭 ?꾨뱶媛 ?ы븿?섏? ?딅뒗吏 ?뺤씤.
- ?ㅽ뻾:
  - `cd server && .\\gradlew.bat test --tests "community.auth.utils.ErrorResponderTest"` ?깃났

## 0-102) ErrorResponse Single-Source Refactor (2026-02-27)
- ?붿껌?ы빆:
  - `response`/`exception` ?대뜑??以묐났??`ErrorResponse`瑜??⑥씪 紐⑤뜽濡??뺣━.
- 蹂寃??뚯씪:
  - `server/src/main/java/community/auth/utils/ErrorResponder.java`
  - `server/src/main/java/community/response/ErrorResponse.java` (??젣)
  - `README.md`
- 諛섏쁺 ?댁슜:
  - ?몄쬆/?멸? ?ㅽ뙣 ?묐떟 ?좏떥(`ErrorResponder`)??`community.exception.ErrorResponse` ?⑥씪 紐⑤뜽濡??꾪솚.
  - HTTP Status 湲곕컲 ?묐떟 ?앹꽦? `ErrorResponse.of(httpStatus, httpStatus.getReasonPhrase())`濡?留ㅽ븨??湲곗〈 硫붿떆吏 ?섎?瑜??좎?.
  - ???댁긽 李몄“?섏? ?딅뒗 `community.response.ErrorResponse` ?쒓굅.
- ?덉젙??硫붾え:
  - `ErrorResponder`媛 ?ㅼ젣濡??대젮二쇰뒗 湲곕낯 ?꾨뱶(`status`, `code`, `message`)??湲곗〈怨??숈씪?섍쾶 ?좎??쒕떎.
  - validation ?곸꽭 ?꾨뱶 援ъ“(`field_errors`, `violation_errors`)???꾩뿭 ?덉쇅 而⑦듃濡ㅻ윭? ?숈씪 紐⑤뜽???ъ슜?섍쾶 ?섏뼱 ?쇨??깆씠 媛쒖꽑?쒕떎.
- 寃利?
  - `cd server && .\\gradlew.bat compileJava` ?깃났

## 0-101) Parking Import Post-Trigger Geocode Backfill (2026-02-27)
- ?붿껌?ы빆:
  - 二쇱감??CSV ?곸옱?먮룄 ?붿옣?ㅺ낵 ?숈씪??二쇱냼 湲곕컲 醫뚰몴 蹂닿컯 ?먮룞?붾? ?곸슜.
- 蹂寃??뚯씪:
  - `server/src/main/java/community/facility/parking/service/ParkingService.java`
  - `server/src/main/java/community/facility/parking/service/ParkingCoordinateBackfillService.java`
  - `server/src/main/java/community/facility/parking/repository/ParkingLotRepository.java`
  - `server/src/main/java/community/facility/parking/controller/AdminParkingController.java`
  - `server/src/main/java/community/facility/parking/dto/ParkingDto.java`
  - `server/src/main/java/community/config/ParkingGeocodeExecutorConfig.java`
  - `server/src/main/resources/application.yml`
  - `README.md`
- 諛섏쁺 ?댁슜:
  - 二쇱감??import ??醫뚰몴 ?꾨씫 ?됰룄 ??ν븯怨? import 吏곹썑 鍮꾨룞湲?backfill ?먮룞 ?ㅽ뻾.
  - 怨듯넻 `AddressCoordinateService` ?ъ궗?⑹쑝濡?二쇱냼->醫뚰몴 蹂??濡쒖쭅 以묐났 ?쒓굅.
  - 二쇱냼 罹먯떆/?ㅽ뙣 罹먯떆/?몄텧 throttle/?ㅽ뻾??理쒕? ?몄텧???쒗븳 ?곸슜.
  - `/admin/parking/import` ?묐떟 ?뺤옣:
    - `geocode_job_started`
    - `estimated_target_count`
  - 湲곗〈 ?묐떟 ?꾨뱶(`csv_path`, `imported_count`)???좎?.
- ?ㅼ젙 異붽?:
  - `parking.geocode.enabled`
  - `parking.geocode.batch-size`
  - `parking.geocode.throttle-ms`
  - `parking.geocode.max-api-calls-per-run`
- 寃利?
  - `cd server && .\\gradlew.bat compileJava` ?깃났

## 0-100) Restroom Import Post-Trigger Geocode Backfill (2026-02-27)
- ?붿껌?ы빆:
  - ?붿옣??CSV ?곸옱 ??醫뚰몴 ?꾨씫 ?됰룄 ??ν븯怨? ?곸옱 吏곹썑 二쇱냼 湲곕컲 醫뚰몴 蹂닿컯???먮룞 ?ㅽ뻾.
  - 二쇱냼 -> 醫뚰몴 蹂??濡쒖쭅? 怨듯넻 ?대뜑?먯꽌 ?ъ궗??媛?ν븯寃?愿由?
- 蹂寃??뚯씪:
  - `server/src/main/java/community/common/location/service/AddressCoordinateService.java`
  - `server/src/main/java/community/facility/restroom/service/RestroomCoordinateBackfillService.java`
  - `server/src/main/java/community/facility/restroom/service/RestroomService.java`
  - `server/src/main/java/community/facility/restroom/repository/RestroomLotRepository.java`
  - `server/src/main/java/community/config/RestroomGeocodeExecutorConfig.java`
  - `server/src/main/resources/application.yml`
  - `README.md`
- 諛섏쁺 ?댁슜:
  - `RestroomService.importFromCsv`?먯꽌 醫뚰몴 ?꾨씫 ?됱쓣 ???댁긽 drop?섏? ?딄퀬 ???
  - import ?꾨즺 ??鍮꾨룞湲?`RestroomCoordinateBackfillService` ?ㅽ뻾:
    - 醫뚰몴 ?꾨씫 ID ?ㅻ깄??議고쉶 ??batch 泥섎━
    - ?꾨줈紐??곗꽑/吏踰?fallback 二쇱냼瑜?怨듯넻 ?쒕퉬??`AddressCoordinateService`)濡?吏?ㅼ퐫??
    - ?숈씪 二쇱냼 罹먯떆濡?以묐났 API ?몄텧 ?덇컧
    - ?몄텧 媛?throttle 諛?run??理쒕? ?몄텧 ???쒗븳 吏??
  - ?ㅼ젙 異붽?:
    - `restroom.geocode.enabled`
    - `restroom.geocode.batch-size`
    - `restroom.geocode.throttle-ms`
    - `restroom.geocode.max-api-calls-per-run`
- ?댁쁺 硫붾え:
  - 而⑦뀒?대꼫 ?섍꼍?먯꽌??`RESTROOM_CSV_PATH=/data/csv_data/Restroom_Dataset.csv` ?ㅼ젙??沅뚯옣.
  - import ?묐떟 ?뺤옣:
    - `geocode_job_started`: 諛깃렇?쇱슫??醫뚰몴 蹂닿컯 ?묒뾽 ?쒖옉 ?щ?
    - `estimated_target_count`: 醫뚰몴 蹂닿컯 ???異붿젙 嫄댁닔
  - 湲곕낯 ?꾨뱶(`csv_path`, `imported_count`)???좎??쒕떎.
- 寃利?
  - `cd server && .\\gradlew.bat compileJava` ?깃났

## 0-99) CSV Ingest Parser Common Utility Refactor (Behavior Preserved) (2026-02-27)
- ?붿껌?ы빆:
  - 湲곗〈 ?숈옉? ?좎??섍퀬, CSV ?곸옱 ?뚯떛遺留?怨듯넻 ?좏떥濡??ъ궗??媛?ν븯寃??뺣━.
- 蹂寃??뚯씪:
  - `server/src/main/java/community/common/csv/CsvValueParser.java`
  - `server/src/main/java/community/facility/parking/service/ParkingService.java`
  - `server/src/main/java/community/facility/restroom/service/RestroomService.java`
  - `README.md`
- 諛섏쁺 ?댁슜:
  - 怨듯넻 ?좏떥 `CsvValueParser`??CSV 媛??뚯떛 濡쒖쭅??吏묒쨷:
    - `getString`, `getInt`, `getDouble`, `getDate`, `normalizeYn`
  - `ParkingService`, `RestroomService`??湲곗〈 private ?뚯꽌 硫붿꽌?쒕뒗 怨듯넻 ?좏떥 ?꾩엫 諛⑹떇?쇰줈 ?꾪솚.
  - import/search/?꾪꽣/?뺣젹/???濡쒖쭅? 蹂寃쏀븯吏 ?딆븘 湲곗〈 湲곕뒫 ?곹뼢 理쒖냼??
- 寃利?
  - `cd server && .\\gradlew.bat compileJava` ?깃났

## 0-96) Oracle XE Usage Check Script (Host Log Storage) (2026-02-27)
- ?붿껌?ы빆:
  - Oracle XE ?⑸웾 ?먭? 寃곌낵瑜??꾩빱 ?대?媛 ?꾨땶 ?몄뒪???뚯씪?????
- 蹂寃??뚯씪:
  - `C:/compose/scripts/check_oracle_usage.sh`
  - `C:/compose/scripts/ORACLE_USAGE_GUIDE.md`
  - `README.md`
- ?숈옉:
  - Oracle 而⑦뀒?대꼫(`oracle`)?먯꽌 `XEPDB1` 湲곗? ?ъ슜???곗씠???ъ슜??MB)??議고쉶.
  - XE ?쒕룄 12GB(`12288MB`) ?鍮??ъ슜瑜??붿뿬??怨꾩궛.
  - 寃곌낵瑜??몄뒪??濡쒓렇 ?뚯씪(`C:/compose/logs/oracle-usage.log`)??append.
  - ?꾧퀎移?
    - `WARN`: 80% ?댁긽
    - `CRITICAL`: 90% ?댁긽
- ?ㅽ뻾:
  - `cd /mnt/c/compose && bash scripts/check_oracle_usage.sh`
  - 而ㅼ뒪? 蹂???덉떆:
    - `CONTAINER_NAME=oracle PDB_NAME=XEPDB1 LOG_FILE=./logs/oracle-usage.log bash /mnt/c/compose/scripts/check_oracle_usage.sh`
- 濡쒓렇 ?뺤씤:
  - `tail -n 50 /mnt/c/compose/logs/oracle-usage.log`
- ?먮룞 ?ㅽ뻾(cron) ?덉떆:
  - `0 9 * * * cd /opt/compose && /bin/bash scripts/check_oracle_usage.sh >> /opt/compose/logs/oracle-usage.log 2>&1`

## 0-97) Facility Finder Tab Integration (Parking + Restroom) (2026-02-27)
- ?붿껌?ы빆:
  - 湲곗〈 二쇱감??李얘린? ?숈씪???먮쫫?쇰줈 怨듭쨷?붿옣???곗씠?곗뀑(`Restroom_Dataset.csv`)??議고쉶.
  - ?붾㈃? `?몄쓽?쒖꽕 李얘린` ?⑥씪 硫붾돱濡??듯빀?섍퀬, ?대? ??`二쇱감??/`?붿옣??)?쇰줈 ?꾪솚.
  - ?붿옣???꾪꽣??`媛쒕갑援щ텇` 湲곗?(`?꾩껜/怨듭쨷?붿옣??媛쒕갑?붿옣??) ?곸슜.
- 諛깆뿏??蹂寃?
  - ?좉퇋 紐⑤뱢 異붽?:
    - `server/src/main/java/community/restroom/entity/RestroomLot.java`
    - `server/src/main/java/community/restroom/dto/RestroomDto.java`
    - `server/src/main/java/community/restroom/repository/RestroomLotRepository.java`
    - `server/src/main/java/community/restroom/service/RestroomService.java`
    - `server/src/main/java/community/restroom/controller/RestroomController.java`
    - `server/src/main/java/community/restroom/controller/AdminRestroomController.java`
  - ?ㅼ젙 異붽?:
    - `server/src/main/resources/application.yml`
      - `restroom.csv.path: ${RESTROOM_CSV_PATH:C:/compose/minio-data/csv_data/Restroom_Dataset.csv}`
      - `restroom.csv.auto-import-on-startup: true`
  - DB 留덉씠洹몃젅?댁뀡 異붽?:
    - `server/src/main/resources/db/migration/V6__restroom_lot_table.sql`
      - `RESTROOM_LOT_TB`, `RESTROOM_LOT_SEQ`, ?몃뜳???앹꽦
- ?꾨줎??蹂寃?
  - ?좉퇋 ?섏씠吏:
    - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/RestroomFinder.jsx`
    - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/FacilityFinder.jsx`
    - `RestroomFinder`瑜?二쇱감???붾㈃怨??좎궗??UX濡??뺣젹:
      - 吏???뚮뜑留?+ 留덉빱 ?좏깮
      - ?좏깮 ??ぉ ?곸꽭 移대뱶
      - ?꾩옱?꾩튂/二쇱냼 湲곗????대룞
      - 媛쒕갑援щ텇/諛섍꼍/?뺣젹/理쒕?媛쒖닔 ?꾪꽣 + 愿由ъ옄 CSV ?ъ쟻??
  - ?쇱슦??硫붾돱紐?蹂寃?
    - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/App.jsx`
      - `/app/facility` 異붽?
      - 湲곗〈 `/app/parking`? `/app/facility`濡?由щ떎?대젆???섏쐞 ?명솚)
    - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/components/Header.jsx`
    - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/AllMenu.jsx`
    - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/Home.jsx`
      - 硫붾돱 ?쇰꺼 `二쇱감??李얘린` -> `?몄쓽?쒖꽕 李얘린`
- 寃利?
  - `cd server && .\\gradlew.bat compileJava` ?깃났
  - `cd C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui && npm run build` ?깃났

## 0-98) Restroom CSV Import Precision Hotfix (2026-02-27)
- ?댁뒋:
  - 怨듭쨷?붿옣??CSV ?ъ쟻????`ORA-01438: value larger than specified precision allowed for this column` 諛쒖깮.
- 議곗튂:
  - `server/src/main/resources/db/migration/V7__expand_restroom_numeric_precision.sql` 異붽?
  - `RESTROOM_LOT_TB` ?レ옄 而щ읆 ?뺣????뺤옣:
    - 蹂湲??뚮?湲?愿??移댁슫??而щ읆 `NUMBER(19,0)`濡??뺤옣
    - 醫뚰몴 而щ읆 `LATITUDE`, `LONGITUDE`瑜?`NUMBER(20,12)`濡??뺤옣
- ?댁쁺 硫붾え:
  - ?좉퇋 留덉씠洹몃젅?댁뀡 ?곸슜 ??`/admin/restroom/import`瑜??ъ떎?됲븳??

## 0-95) Meeting Optimizer Korean Copy Unification (2026-02-25)
- ?붿껌?ы빆:
  - 以묎컙?μ냼 ?붾㈃???ъ슜???몄텧 臾멸뎄瑜??쒓뎅?대줈 ?듭씪.
- ?꾨줎??蹂寃?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/MeetingOptimizer.jsx`
    - 踰꾪듉/?덈궡/?쇰꺼/鍮덉긽???좎뒪??臾멸뎄瑜??쒓뎅?대줈 ?쇨큵 移섑솚
    - 異붿쿇 移대뱶 ?붿빟 ?⑥쐞 ?쒓린瑜?`min` -> `遺??쇰줈 ?듭씪
    - ?쒓컙 ?몄감 ?쒓린瑜?`짹` ?뺤떇?쇰줈 ?뺣━
- 寃利?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build` ?깃났

## 0-94) Meeting Optimizer Frontend UX Upgrade Bundle (2026-02-25)
- ?붿껌?ы빆:
  - ?꾨줎?몃쭔?쇰줈 媛?ν븳 以묎컙?μ냼 ?붾㈃ 媛쒖꽑 ?ы빆 ?쇨큵 ?곸슜.
- ?꾨줎??蹂寃?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/MeetingOptimizer.jsx`
    - 二쇱냼 寃利?媛뺥솕:
      - 鍮덇컪/吏㏃? 二쇱냼/以묐났 二쇱냼 利됱떆 寃利?
      - 臾몄젣 二쇱냼 ?몃뜳???덈궡 + 二쇱냼???섎떒 ?먮윭 ?쒖떆
      - ?좏슚?섏? ?딆쑝硫?`Find Midpoint` 鍮꾪솢?깊솕
    - 濡쒕뵫/?ㅽ뙣 UX:
      - 理쒖쟻??吏꾪뻾 以??④퀎??濡쒕뵫 臾멸뎄(`Calculating -> Comparing -> Ranking`) ?쒗솚
      - ?ㅽ뙣 硫붿떆吏???먯씤 硫붿떆吏 ?곌껐 ?쒖떆
    - ?꾨낫 移대뱶 ?명꽣?숈뀡:
      - ?좏깮 移대뱶 ?쒓컖 媛뺤“(諛곌꼍/?뚮몢由??먮룄??Selected 諛곗?)
      - 異붿쿇 ?댁쑀 釉붾줉 媛뺥솕
      - `Max/Avg/Std` ?붿빟 諛곗? 異붽?
    - 吏???ъ슜??
      - ?꾩옱 吏???낅젰 ???`Participant n`) ?곷떒 諛곗? ?쒖떆
      - ?고겢由?濡깊봽?덉뒪 ?덈궡 諛곗? ?쒖떆
      - ?고겢由?紐⑤컮??濡깊봽?덉뒪)?쇰줈 ?좏깮 李몄뿬??二쇱냼 梨꾩슦湲??좎?
    - ?쒓컙 ?щ㎎ ?쇨???
      - 寃곌낵 ?섏떊 ??`avg_travel_time`, `travel_time_std_dev`, `user_results[].travel_time` 諛섏삱由??뺤닔 泥섎━
- 寃利?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build` ?깃났

## 0-93) Meeting Optimizer Map-Pick Label Korean Localization (2026-02-25)
- ?붿껌?ы빆:
  - 以묎컙?μ냼 吏???낅젰 愿???좉퇋 臾멸뎄瑜??쒓뎅?대줈 蹂寃?
- ?꾨줎??蹂寃?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/MeetingOptimizer.jsx`
    - `Map Pick Target` -> `吏???낅젰 ???
    - ????듭뀡 `Participant n` -> `李몄뿬??n`
    - ?덈궡 臾멸뎄瑜??쒓뎅?대줈 蹂寃?
    - ?고겢由?湲멸쾶 ?꾨Ⅴ湲??좎뒪??臾멸뎄瑜??쒓뎅?대줈 蹂寃?
- 寃利?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build` ?깃났

## 0-92) Meeting Optimizer Time Display + Map Pick Target UX (2026-02-25)
- ?붿껌?ы빆:
  - 以묎컙?μ냼 寃곌낵???뚯슂?쒓컙(遺? ?쒖떆???뚯닔???놁씠 ?붾㈃???쒖떆.
  - 吏???고겢由?紐⑤컮??濡깊봽?덉뒪)?쇰줈 ?꾩튂瑜?李띻퀬, ?대뒓 李몄뿬??二쇱냼(1踰?2踰?...)??諛섏쁺?좎? ?좏깮 媛?ν븯?꾨줉 媛쒖꽑.
- ?꾨줎??蹂寃?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/MeetingOptimizer.jsx`
    - 寃곌낵 ?섏떊 ??`avg_travel_time`, `travel_time_std_dev`, `user_results[].travel_time` 媛믪쓣 諛섏삱由쇳빐 ?붾㈃ ?쒖떆媛믪쓣 ?뺤닔 遺꾩쑝濡??듭씪.
    - `Map Pick Target` ??됲듃 異붽?(李몄뿬???몃뜳???좏깮).
    - 吏???고겢由?`longtap` ?대깽??+ ?곗튂 濡깊봽?덉뒪 fallback 異붽?.
    - ?좏깮 吏?먯뿉 留덉빱 ?쒖떆 ??reverse geocode濡??좏깮??李몄뿬??二쇱냼移몄쓣 ?먮룞 媛깆떊.
    - 吏???곸뿭 `onContextMenu` 李⑤떒?쇰줈 ?고겢由??낅젰 UX ?덉젙??
- 寃利?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build` ?깃났

## 0-91) Parking Keyword Local Filter + Numeric Input UX Fix (2026-02-25)
- ?붿껌?ы빆:
  - 二쇱감???ㅼ썙?쒕뒗 ?쒕쾭 ?ш??됱씠 ?꾨땲???꾩옱 議고쉶??紐⑸줉 ?댁뿉???꾪꽣濡??숈옉.
  - 諛섍꼍/理쒕?媛쒖닔 ?낅젰 ???욎뿉 `0`???먮룞?쇰줈 遺숇뒗 UX ?쒓굅.
- ?꾨줎??蹂寃?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/ParkingFinder.jsx`
    - ?ㅼ썙???뚮씪誘명꽣瑜?`/parking/lots` API ?붿껌?먯꽌 ?쒓굅.
    - 留덉?留?議고쉶 寃곌낵(`fetchedItems`)瑜??곹깭濡?蹂닿??섍퀬 `二쇱감?λ챸` 湲곗? 濡쒖뺄 ?꾪꽣 ?곸슜.
    - ?ㅼ썙??蹂寃????꾩옱 紐⑸줉 利됱떆 ?꾪꽣 諛섏쁺.
    - 諛섍꼍/理쒕?媛쒖닔 ?낅젰??臾몄옄???곹깭濡??꾪솚:
      - ?낅젰 以?鍮덇컪 ?덉슜 (?먮룞 `0` 媛뺤젣 ?쒖떆 ?쒓굅)
      - blur ??踰붿쐞 蹂댁젙(諛섍꼍 0~30, 理쒕?媛쒖닔 1~200)
      - 寃???ㅽ뻾 ???レ옄 ?뚯떛 湲곕낯媛?諛섍꼍 3, 理쒕?媛쒖닔 50
    - ?ㅼ썙??placeholder瑜?`二쇱감?λ챸`?쇰줈 議곗젙.
- 寃利?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build` ?깃났

## 0-90) Parking Address Search Button Flow Update (2026-02-25)
- ?붿껌?ы빆:
  - 二쇱감??李얘린 ?붾㈃?먯꽌 `二쇱냼李얘린` 踰꾪듉 ?대┃ ??移댁뭅???ㅼ쓬) ?고렪踰덊샇 ?앹뾽 ?ㅽ뵂
  - 湲곗〈 `?고렪踰덊샇 寃?? 踰꾪듉? `議고쉶`濡?蹂寃쏀븯怨? ?대┃ ???낅젰 二쇱냼 醫뚰몴 議고쉶 ?ㅽ뻾
- ?꾨줎??蹂寃?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/common/AddressSearchBox.jsx`
    - 踰꾪듉 ?쇰꺼/?숈옉???붾㈃蹂꾨줈 諛붽? ???덈룄濡?props 異붽?
      - `primaryButtonLabel`, `secondaryButtonLabel`
      - `primaryAction`, `secondaryAction` (`resolve` | `postcode`)
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/ParkingFinder.jsx`
    - `AddressSearchBox`??二쇱감???붾㈃ ?꾩슜 ?ㅼ젙 ?곸슜
      - `primaryButtonLabel="二쇱냼李얘린"`, `primaryAction="postcode"`
      - `secondaryButtonLabel="議고쉶"`, `secondaryAction="resolve"`
- 寃利?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build` ?깃났

## 0-89) Geocode Fix for Postcode Basement Suffix (e.g., "吏??19") (2026-02-26)
- ?댁뒋:
  - Daum ?고렪踰덊샇 寃곌낵 二쇱냼媛 `... 吏??19` ?뺥깭????`/addresses/geocode`媛 `404 ADDRESS_NOT_FOUND`濡??ㅽ뙣.
  - 二쇱감??寃?됯낵 以묎컙?먯꽌 留뚮굹湲?紐⑤몢 媛숈? 二쇱냼 蹂??寃쎈줈瑜??ъ슜?섎?濡??숈씪 由ъ뒪??議댁옱.
- ?먯씤:
  - 湲곗〈 蹂댁젙??`吏??19`瑜??듭㎏濡??쒓굅??`... 臾몄젙濡?8踰덇만`留??④린??耳?댁뒪媛 ?덉뿀怨? ??寃쎌슦 二쇱냼 留ㅼ묶瑜좎씠 ?⑥뼱吏?
- ?닿껐:
  - 吏?ㅼ퐫???꾨낫 ?앹꽦 濡쒖쭅??`吏??吏??+ ?レ옄` -> `?レ옄`濡?蹂?섑븯?꾨줉 蹂닿컯.
    - ?? `????쒓뎄 臾몄젙濡?8踰덇만 吏??19` -> `????쒓뎄 臾몄젙濡?8踰덇만 19`
  - ?곸꽭 瑗щ━(`痢?????) ?쒓굅 fallback 諛?road-only fallback ?좎?.
  - ?곸슜 踰붿쐞:
    - `server/src/main/java/community/common/location/service/LocationSearchService.java`
    - `server/src/main/java/community/optimizer/client/NaverMapClient.java`
- 諛고룷/寃利?
  - `server`?먯꽌 `.\gradlew.bat compileJava` ?깃났
  - `server`?먯꽌 `.\gradlew.bat bootJar` ?깃났
  - `C:/compose/deploy/deploy.ps1` ?щ같???깃났 (green readiness 200)
  - API ?뺤씤:
    - `GET /api/addresses/geocode?address=????쒓뎄 臾몄젙濡?8踰덇만 吏??19` -> `200`
    - `GET /api/addresses/geocode?address=????쒓뎄 臾몄젙濡?8踰덇만 19` -> `200`

## 0-88) Directions Policy Update (Default 5, Optional 15) (2026-02-26)
- ?붿껌?ы빆:
  - ?몄텧??鍮꾩슜 ?⑥쑉???꾪빐 湲곕낯 寃쎈줈 ?붿쭊??Directions 5濡??꾪솚.
  - 瑗??꾩슂??湲곕뒫?먯꽌留?Directions 15瑜??좏깮?곸쑝濡??ъ슜 媛?ν븯寃?援ъ꽦.
- 諛깆뿏??蹂寃?
  - `server/src/main/java/community/optimizer/client/NaverMapClient.java`
    - ?대룞?쒓컙 怨꾩궛 湲곕낯 ?쒖꽌: `Directions5` ?곗꽑
    - `Directions15`???ㅼ젙 ?뚮옒洹멸? 耳쒖쭊 寃쎌슦?먮쭔 fallback ?몄텧
    - ?ㅼ젙 ?? `naver.directions.enable-15`
  - `server/src/main/resources/application.yml`
    - 湲곕낯媛?異붽?:
      - `naver.directions.enable-15: false`
- ?댁쁺 ?ъ슜踰?
  - 湲곕낯(沅뚯옣): `false` ?좎? (Directions5 only)
  - 怨좉툒 湲곕뒫?먯꽌 15 ?꾩슂 ?? ?섍꼍蹂??ㅼ젙/?섍꼍蹂?섎줈 `true` ?ㅻ쾭?쇱씠??
- 寃利?
  - `server`?먯꽌 `.\gradlew.bat compileJava` ?깃났

## 0-87) Postcode Address Suffix Normalization for Geocode Stability (2026-02-26)
- 諛곌꼍:
  - Daum ?고렪踰덊샇 寃곌낵媛 `... 吏??19`, `... 3痢?, `... 101?? 媛숈? ?곸꽭 ?쒓린瑜??ы븿????醫뚰몴 蹂???ㅽ뙣 媛??
  - 二쇱감??寃??`/addresses/geocode`)怨?以묎컙?먯꽌 留뚮굹湲?`/optimizer`) 紐⑤몢 媛숈? ?좏삎???ㅽ뙣 由ъ뒪?ш? ?덉쓬.
- ?곸슜???닿껐 諛⑹떇(沅뚯옣??:
  - 諛깆뿏??geocode ?낅젰 ?뺢퇋???꾨낫瑜?怨듯넻?쇰줈 ?뺤옣:
    - ?먮Ц 二쇱냼
    - 釉뚮옖???⑥?紐??쒓굅 ?꾨낫
    - ?곸꽭 瑗щ━ ?쒓굅 ?꾨낫 (`吏??吏??痢?????)
    - 踰덉? ?댄썑 遺媛 臾몄옄???쒓굅 ?꾨낫
  - ?μ젏:
    - UI蹂??덉쇅泥섎━ ?놁씠 API ?덈꺼?먯꽌 ?쇨??섍쾶 蹂댁젙
    - 二쇱감??以묎컙留뚮굹湲?湲고? 二쇱냼 湲곕뒫 紐⑤몢 ?ъ궗??媛??
- 蹂寃??뚯씪:
  - `server/src/main/java/community/common/location/service/LocationSearchService.java`
    - `buildGeocodeCandidates` 蹂닿컯
  - `server/src/main/java/community/optimizer/client/NaverMapClient.java`
    - optimizer geocode???숈씪???뺢퇋???꾨낫 fallback ?곸슜
- 異붽? UX 蹂寃?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/MeetingOptimizer.jsx`
    - 二쇱냼 ?낅젰李??대┃ ??Daum ?고렪踰덊샇 ?앹뾽 ?ㅽ뵂 (蹂꾨룄 `?고렪` 踰꾪듉 ?쒓굅)
- 寃利?
  - `server`?먯꽌 `.\gradlew.bat compileJava` ?깃났
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build` ?깃났

## 0-86) Optimizer Address UX Upgrade (Detailed Address + Click-to-Postcode) (2026-02-26)
- ?붿껌?ы빆:
  - 以묎컙?먯꽌 留뚮굹湲??꾨낫 二쇱냼瑜????⑥쐞媛 ?꾨땶 ?곸꽭 二쇱냼源뚯? ?쒓린.
  - `?고렪` 踰꾪듉 ?쒓굅, 二쇱냼 ?낅젰李??대┃ ???고렪踰덊샇 ?앹뾽???대━?꾨줉 蹂寃?
- 諛깆뿏??蹂寃?
  - `server/src/main/java/community/optimizer/client/NaverMapClient.java`
    - reverse geocode 寃곌낵?먯꽌 `roadaddr`瑜??곗꽑 ?좏깮
    - `region + roadName + building number` 議고빀?쇰줈 ?곸꽭 二쇱냼 ?앹꽦
    - ?곸꽭 二쇱냼 ?앹꽦 ?ㅽ뙣 ??fallback ?좎?
- ?꾨줎??蹂寃?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/MeetingOptimizer.jsx`
    - 二쇱냼 ?낅젰李쎌쓣 readOnly + click-to-postcode ?숈옉?쇰줈 蹂寃?
    - 湲곗〈 `?고렪` 踰꾪듉 ?쒓굅
    - Daum postcode ?앹뾽 ?좏깮 寃곌낵瑜??낅젰媛?吏??以묒떖??諛섏쁺
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/common/AddressSearchBox.jsx`
    - 怨듯넻 二쇱냼 而댄룷?뚰듃??Daum postcode ?곕룞 ?좎?
- 寃利?
  - `server`?먯꽌 `.\gradlew.bat compileJava` ?깃났
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build` ?깃났

## 0-85) Blue-Green Readiness Failure Recovery (Flyway V5 Checksum) (2026-02-26)
- 利앹긽:
  - `C:/compose/deploy/deploy.ps1` ?ㅽ뻾 ??green ?щ’ readiness(`http://localhost:18082/swagger-ui/index.html`)媛 45???湲????ㅽ뙣.
- ?먯씤:
  - `spring-backend-green` 濡쒓렇?먯꽌 Flyway 寃利??ㅽ뙣 ?뺤씤:
    - `Migration checksum mismatch for migration version 5`
    - Applied: `1492421547`, Resolved: `-1171746606`
  - Oracle??Flyway ?대젰 ?뚯씠釉붿씠 quoted lowercase ?대쫫(`"flyway_schema_history"`)?쇰줈 ?앹꽦?섏뼱 ?덉뼱, ?쇰컲 ?臾몄옄 ?뚯씠釉?湲곗? 議고쉶/?섏젙???ㅽ뙣?????덈뒗 ?곹깭.
- 議곗튂:
  - Oracle 而⑦뀒?대꼫?먯꽌 `SCOTT."flyway_schema_history"`??version 5 checksum???꾩옱 肄붾뱶 checksum?쇰줈 ?숆린??
    - `UPDATE "flyway_schema_history" SET "checksum" = -1171746606 WHERE "version"='5';`
  - ?댄썑 `deploy.ps1` ?ъ떎??
- 寃곌낵:
  - readiness ?듦낵: `http://localhost:18082/swagger-ui/index.html` -> `200`
  - active color ?꾪솚: `green`
  - upstream 諛섏쁺: `spring-backend-green:8080`
  - API ?뺤씤: `http://localhost/api/swagger-ui/index.html` -> `200`
- ?댁쁺 硫붾え:
  - ?대? ?곸슜??Flyway 踰꾩쟾 ?뚯씪(`V{n}`)? ?섏젙?섏? 留먭퀬, 蹂寃쎌? ??긽 ?ㅼ쓬 踰꾩쟾(`V{n+1}`)?쇰줈 異붽??쒕떎.
  - 遺덇??쇳븳 寃쎌슦 `repair` ?먮뒗 checksum ?숆린???덉감瑜??ъ쟾 怨꾪쉷 ???섑뻾.

## 0-84) Daum Postcode Integration for Address UX (2026-02-26)
- ?붿껌?ы빆:
  - API ???놁씠 ?ъ슜?????덈뒗 Daum ?고렪踰덊샇 寃?됱쓣 ?곸슜 媛?ν븳 ?붾㈃??異붽?.
- ?꾨줎??蹂寃?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/common/AddressSearchBox.jsx`
    - Daum postcode ?ㅽ겕由쏀듃 ?숈쟻 濡쒕뵫 異붽?:
      - `//t1.daumcdn.net/mapjsapi/bundle/postcode/prod/postcode.v2.js`
    - `?고렪踰덊샇 寃?? 踰꾪듉 異붽?
    - Daum 二쇱냼 ?좏깮 ??湲곗〈 `/addresses/geocode`濡?醫뚰몴 ?뺢퇋?뷀빐 湲곗〈 ?먮쫫怨??명솚 ?좎?
    - `onResolved` payload??`zonecode` ?꾨떖 ?뺤옣
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/MeetingOptimizer.jsx`
    - 媛?李몄뿬??二쇱냼 ?낅젰 ?됱뿉 `?고렪` 踰꾪듉 異붽?
    - ?대┃ ??Daum ?고렪踰덊샇 ?앹뾽?쇰줈 二쇱냼 ?좏깮 媛??
    - ?좏깮 二쇱냼瑜??낅젰移?吏??以묒떖?먯뿉 利됱떆 諛섏쁺
- ?곸슜 ?④낵:
  - ?뚯썝媛??留덉씠?섏씠吏/二쇱감??怨듯넻 AddressSearchBox ?ъ슜 ?붾㈃)?먯꽌 ?고렪踰덊샇 寃??UX 怨듯넻 ?쒓났
  - 以묎컙?먯꽌 留뚮굹湲??붾㈃???고렪踰덊샇 ?앹뾽?쇰줈 鍮좊Ⅴ寃?二쇱냼 ?낅젰 媛??
- 寃利?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build` ?깃났

## 0-83) Meeting Optimizer Road-Time Upgrade + Top3 Candidate UI (2026-02-26)
- ?붿껌?ы빆:
  - 以묎컙?먯꽌 留뚮굹湲?湲곕뒫???⑥닚 醫뚰몴 ?됯퇏???꾨땶 ?ㅼ젣 ?대룞?쒓컙 湲곕컲?쇰줈 怨좊룄??
  - ?꾨낫吏 3媛쒕? ?붾㈃ 由ъ뒪?몃줈 ?쒓났?섍퀬, 由ъ뒪???대┃ ??吏?꾩뿉???대떦 ?꾨낫 ?꾩튂瑜??쒖떆.
- 諛깆뿏??蹂寃?
  - `server/src/main/java/community/optimizer/service/OptimizationService.java`
    - 濡쒖쭅 ?꾨㈃ 媛쒗렪:
      - 李몄뿬??醫뚰몴 以묒떖??怨꾩궛
      - 二쇰? ?덈툕 ?꾨낫(???쒖껌/?곕????섏듅?쇳꽣/愿묒옣) + 異쒕컻吏 fallback ?꾨낫 ? 援ъ꽦
      - 媛??꾨낫??????ㅼ젣 ?꾨줈 ?대룞?쒓컙 湲곕컲 ?먯닔(理쒕??쒓컙/?됯퇏/?쒖??몄감 媛以묒튂) 怨꾩궛
      - ?곸쐞 3媛??꾨낫 諛섑솚, best ?꾨낫 湲곗? ?ъ슜?먮퀎 ?대룞?쒓컙 由ы룷???앹꽦
  - `server/src/main/java/community/optimizer/client/NaverMapClient.java`
    - ?대룞?쒓컙 議고쉶 ??`Directions15 -> Directions5` fallback 泥닿퀎 ?곸슜
    - nearby hub 寃??寃곌낵??二쇱냼 ?ъ??ㅼ퐫?⑹쑝濡?醫뚰몴 ?뺣???
  - ?뚯뒪??異붽?:
    - `server/src/test/java/community/optimizer/service/OptimizationServiceTest.java`
      - ?꾨낫 3媛?諛섑솚/??궧 寃利?
      - ?좏슚 二쇱냼 遺議??덉쇅 寃利?
- ?꾨줎??蹂寃?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/MeetingOptimizer.jsx`
    - ?몄퐫???먯긽??JSX瑜??뺣━?섎ŉ ?붾㈃ ?ш뎄??
    - ?꾨낫 3媛?由ъ뒪??UI 異붽?
    - ?꾨낫 ??ぉ ?대┃ ??吏???대떦 留덉빱濡?`panTo` 諛??명룷?덈룄???ㅽ뵂
- 寃利?
  - `server`?먯꽌 `.\gradlew.bat compileJava` ?깃났
  - `server`?먯꽌 `.\gradlew.bat test` ?깃났
  - `server`?먯꽌 `.\gradlew.bat test --tests "community.optimizer.service.OptimizationServiceTest"` ?깃났
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build` ?깃났

## 0-82) Mypage Edit Address Search + Single Address Save (2026-02-26)
- ?붿껌?ы빆:
  - 留덉씠?섏씠吏 ?섏젙 ?붾㈃?먯꽌??二쇱냼瑜?寃???낅젰?????덇쾶 ?곸슜.
- ?꾨줎??蹂寃?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/MypageEdit.jsx`
    - 二쇱냼 寃???앹뾽(`AddressSearchBox`) 異붽?
    - 湲곕낯二쇱냼 + ?곸꽭二쇱냼 ?낅젰移?異붽?
    - ?????`address + addressDetail`???⑥씪 `address` ?꾨뱶濡??⑹퀜 ?꾩넚
  - 蹂寃?媛먯?(`isDirty`)??二쇱냼 蹂寃??ы븿
- 寃利?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build` ?깃났

## 0-81) Register Address Persisted as Single Field (2026-02-26)
- ?붿껌?ы빆:
  - ?뚯썝媛?낆뿉??湲곕낯二쇱냼/?곸꽭二쇱냼瑜?蹂꾨룄 ??ν븯吏 ?딄퀬 ?섎굹??二쇱냼 臾몄옄?대줈 ???
- 諛깆뿏??蹂寃?
  - `server/src/main/java/community/member/entity/Member.java`
    - `address` 而щ읆 ?꾨뱶 異붽? (`length=500`)
  - `server/src/main/java/community/member/dto/MemberDto.java`
    - `Post`, `Patch`, `Response`??`address` ?꾨뱶 異붽?
  - `server/src/main/java/community/member/service/MemberService.java`
    - ?덊눜 怨꾩젙 ?ш???蹂듦뎄 ??`address`???④퍡 媛깆떊
  - Flyway:
    - `server/src/main/resources/db/migration/V5__member_address_column.sql`
    - `ALTER TABLE MEMBER ADD ADDRESS VARCHAR2(500 CHAR);`
- ?꾨줎??蹂寃?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/Register.jsx`
    - ?뚯썝媛???꾩넚 ??`address + addressDetail`??怨듬갚?쇰줈 ?⑹퀜 `address` ?⑥씪 ?꾨뱶濡??꾩넚
- 寃利?
  - `server`?먯꽌 `.\gradlew.bat compileJava` ?깃났
  - `server`?먯꽌 `.\gradlew.bat test` ?깃났
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build` ?깃났

## 0-80) Register Detail Address Field Added (2026-02-26)
- ?붿껌?ы빆:
  - ?뚯썝媛??二쇱냼 ?낅젰 ?곸뿭???섏쐞 ?곸꽭二쇱냼 ?낅젰移?異붽?.
- ?꾨줎??蹂寃?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/Register.jsx`
    - `addressDetail` ?곹깭媛?異붽?
    - 湲곕낯二쇱냼(二쇱냼寃?? ?꾨옒??`?곸꽭二쇱냼 (???몄닔/痢듭닔 ??` ?낅젰移?異붽?
  - ?숈옉:
    - 湲곕낯二쇱냼??二쇱냼 寃???앹뾽?쇰줈 ?좏깮
    - ?곸꽭二쇱냼???ъ슜?먭? 吏곸젒 ?낅젰
- 寃利?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build` ?깃났

## 0-79) Geocode 502 Mitigation for Place API Unauthorized (2026-02-26)
- ?댁뒋:
  - `/addresses/geocode?address=?붿궛?먯씠` ?붿껌 ???쇰? ?섍꼍?먯꽌 `502` 諛쒖깮.
  - ?먯씤 濡쒓렇: ?ㅼ씠踰?`map-place` fallback ?몄텧??`401 Permission Denied (API subscription required)` 諛섑솚.
- 諛깆뿏??蹂닿컯:
  - `LocationSearchService`
    - place fallback `401 Unauthorized`???덉쇅 ?밴꺽 ???fallback skip 泥섎━
    - ?ㅼ썙???뺢퇋??fallback 異붽? (?⑥?紐?釉뚮옖???좏겙 ?쒓굅)
      - ?? `?붿궛?먯씠` -> `?붿궛` ?ъ??ㅼ퐫???쒕룄
  - 湲곕? ?숈옉:
    - 援щ룆 ?녿뒗 ?섍꼍?먯꽌??遺덊븘?뷀븳 `502`瑜?以꾩씠怨? 媛?ν븳 寃쎌슦 ?ㅼ썙???뺢퇋?붾줈 寃곌낵 諛섑솚
- 寃利?
  - `server`?먯꽌 `.\gradlew.bat compileJava` ?깃났
  - `server`?먯꽌 `.\gradlew.bat test` ?깃났

## 0-78) Geocode Error Code Split + Keyword Fallback (2026-02-26)
- ?댁뒋:
  - `/addresses/geocode`?먯꽌 寃??寃곌낵 ?놁쓬怨??몃? API ?ㅽ뙣媛 紐⑤몢 `406 Not Acceptable`濡??대젮媛 ?먯씤 援щ텇???대젮?좎쓬.
  - ?꾪뙆???⑥?紐??ㅼ썙???? `?붿궛?먯씠`)???쇰컲 二쇱냼 吏?ㅼ퐫?⑹뿉??留ㅼ묶 ?ㅽ뙣 媛?μ꽦???덉쓬.
- 諛깆뿏??蹂寃?
  - `server/src/main/java/community/common/location/service/LocationSearchService.java`
    - 二쇱냼 誘명깘?? `404 ADDRESS_NOT_FOUND`
    - ?몃? API ?ㅽ뙣: `502 UPSTREAM_API_ERROR`
    - geocode fallback 異붽?:
      - 1李? Geocoding 吏곸젒 議고쉶
      - 2李? Place ?ㅼ썙??寃??-> ?곸쐞 二쇱냼 異붿텧 -> ?ъ??ㅼ퐫??
  - `server/src/main/java/community/exception/ExceptionCode.java`
    - `ADDRESS_NOT_FOUND(404)` 異붽?
    - `UPSTREAM_API_ERROR(502)` 異붽?
- 寃利?
  - `server`?먯꽌 `.\gradlew.bat compileJava` ?깃났
  - `server`?먯꽌 `.\gradlew.bat test` ?깃났

## 0-77) Full Verification Run for Address Search/Register Changes (2026-02-26)
- ?ㅽ뻾 紐⑹쟻:
  - 二쇱냼 怨듯넻 API/而댄룷?뚰듃 諛??뚯썝媛??二쇱냼 ?앹뾽 蹂寃??댄썑 ?꾩껜 寃利??섑뻾.
- ?ㅽ뻾 寃곌낵:
  - `server`?먯꽌 `.\gradlew.bat test` ?깃났 (BUILD SUCCESSFUL)
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build` ?깃났
- 李멸퀬:
  - ?꾨줎??`package.json`?먮뒗 蹂꾨룄 ?뚯뒪???ㅽ겕由쏀듃(`test`)媛 ?놁뼱, ?꾩옱 寃利앹? 鍮뚮뱶 寃利?湲곗??쇰줈 ?섑뻾.

## 0-76) Register Optional Address Input + Address Search Popup (2026-02-26)
- ?붿껌?ы빆:
  - ?뚯썝媛???붾㈃???좏깮 ?낅젰 二쇱냼 移몄쓣 異붽??섍퀬, ?앹뾽 二쇱냼 寃?됱쑝濡??낅젰?????덈룄濡??곸슜.
- ?꾨줎??蹂寃?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/Register.jsx`
    - `Address (Optional)` ?낅젰 ?곸뿭 異붽?
    - `二쇱냼 寃?? 踰꾪듉 ?대┃ ??紐⑤떖 ?앹뾽 ?ㅽ뵂
    - ?앹뾽?먯꽌 怨듯넻 而댄룷?뚰듃 `AddressSearchBox`瑜??ъ슜??二쇱냼 寃???좏깮
    - ?좏깮??二쇱냼瑜??뚯썝媛??二쇱냼 ?낅젰移몄뿉 ?먮룞 諛섏쁺
  - 二쇱냼 ??ぉ? ?꾩옱 ?좏깮 ?낅젰(?좏깮 ?ы빆)?쇰줈 ?곸슜?섎ŉ, 湲곗〈 ?뚯썝媛??API 怨꾩빟? ?좎?
- 寃利?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build` ?깃났

## 0-75) Common Address APIs + Shared Address Component (2026-02-26)
- 紐⑺몴:
  - 二쇱냼 湲곕컲 怨듯넻 寃??湲곕뒫???쒕퉬???꾨컲(?뚯썝媛??吏??寃??二쇰? 紐⑸줉 議고쉶)?먯꽌 ?ъ궗?⑺븷 ???덈룄濡?怨듯넻 API + 怨듯넻 而댄룷?뚰듃 援ъ텞.
- 諛깆뿏??蹂寃?
  - 怨듯넻 ?⑦궎吏 異붽?: `server/src/main/java/community/common/location/**`
    - `LocationSearchController`
      - `GET /addresses/suggest?query=...&limit=...`
      - `GET /addresses/geocode?address=...`
      - `GET /places/nearby?latitude=...&longitude=...&radius_km=...&keyword=...&limit=...`
    - `LocationSearchService`
      - ?ㅼ씠踰?Geocoding/Place API ?곕룞
      - 二쇱냼 ?먮룞?꾩꽦, 二쇱냼->醫뚰몴 蹂?? 醫뚰몴 湲곕컲 二쇰? ?μ냼 紐⑸줉 蹂??濡쒖쭅 ?쒓났
  - DTO 異붽?:
    - `LocationSearchDto` (`SuggestResponse`, `GeocodeResponse`, `NearbyResponse`)
- ?꾨줎??蹂寃?
  - 怨듯넻 而댄룷?뚰듃 異붽?: `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/common/AddressSearchBox.jsx`
    - 二쇱냼 ?먮룞?꾩꽦 紐⑸줉
    - 二쇱냼 ?좏깮/吏곸젒 ?낅젰 ??醫뚰몴 議고쉶
  - `ParkingFinder`??怨듯넻 而댄룷?뚰듃 ?곕룞:
    - 二쇱냼 ?좏깮 ??吏??以묒떖/湲곗???留덉빱 ?대룞
    - ?대룞 吏곹썑 1??`fitBounds`/?먮룞 `panTo` 李⑤떒?쇰줈 ?ъ슜?먭? 吏?뺥븳 湲곗????좎?
- 洹쒖튃 臾몄꽌 諛섏쁺:
  - `AGENTS.md` 肄붾뵫 洹쒖튃??怨듯넻 紐⑤뱢 ?꾩튂 洹쒖튃 異붽?
    - 諛깆뿏?? `community/common/**`
    - ?꾨줎?? `src/common/**`
- 寃利?
  - `server`?먯꽌 `.\gradlew.bat compileJava` ?깃났
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build` ?깃났

## 0-74) Parking Current Location Retry Button (2026-02-25)
- ?붿껌?ы빆:
  - ?꾩옱 ?꾩튂 ?뺥솗???μ긽???꾪빐 ?ъ슜?먭? 利됱떆 ?ㅼ떆 ?꾩튂 ?먯깋???ㅽ뻾?????덈뒗 ?ъ떆???≪뀡 異붽?.
- ?꾨줎??蹂寃?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/ParkingFinder.jsx`
  - `?꾩옱 ?꾩튂 ?ъ떆?? 踰꾪듉 異붽?
  - ?꾩튂 議고쉶 以?濡쒕뵫 臾멸뎄(`?ъ떆??以?..`) ?쒖떆 諛?以묐났 ?대┃ 諛⑹?(`disabled`) ?곸슜
  - 湲곗〈 ?꾩튂 議고쉶 濡쒖쭅(`enableHighAccuracy`)???숈씪?섍쾶 ?ъ궗??
- 寃利?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build` ?깃났

## 0-73) Parking Current Location Accuracy + Auto-Move Guard (2026-02-25)
- ?댁뒋:
  - ?꾩옱 ?꾩튂 踰꾪듉 ?ъ슜 ??吏?꾧? ?ъ슜???꾩튂媛 ?꾨땶 ?ㅻⅨ ?꾩튂濡??대룞??蹂댁씠???꾩긽.
- ?먯씤:
  - ?꾩옱 ?꾩튂 諛섏쁺 吏곹썑?먮룄 `fitBounds`? 泥???ぉ ?먮룞 `panTo`媛 ?ㅽ뻾?섏뼱 吏??以묒떖???ㅼ떆 ?대룞??
- ?꾨줎??蹂寃?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/ParkingFinder.jsx`
  - ?꾩옱 ?꾩튂 ?깃났 ??
    - one-shot ?뚮옒洹몃줈 `fitBounds` ?먮룞 ?대룞 1??李⑤떒
    - one-shot ?뚮옒洹몃줈 泥?二쇱감???먮룞 `panTo` 1??李⑤떒
    - 吏??以묒떖???꾩옱 ?꾩튂濡?利됱떆 ?대룞?섍퀬 以뚯쓣 15濡??ㅼ젙
    - ?뺥솗??`coords.accuracy`)瑜??좎뒪?몄뿉 `짹Xm`?쇰줈 ?쒖떆
  - Geolocation ?듭뀡 蹂댁젙:
    - `timeout: 7000 -> 15000`
    - `maximumAge: 0` 異붽?
- 寃利?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build` ?깃났

## 0-72) SQL Portability Rule Added (2026-02-25)
- 諛곌꼍:
  - ?ν썑 Oracle ??DB(MySQL/PostgreSQL) ?꾪솚 媛?μ꽦???댁뼱?먭린 ?꾪빐 SQL ?묒꽦 湲곗???紐낇솗?????꾩슂媛 ?덉쓬.
- 諛섏쁺 臾몄꽌:
  - `AGENTS.md`
- 諛섏쁺 ?댁슜:
  - DB 荑쇰━???쒖? SQL(ANSI SQL) ?명솚???곗꽑?쒕떎.
  - DB ?꾩슜 臾몃쾿? 遺덇??쇳븳 寃쎌슦?먮쭔 理쒖냼 踰붿쐞濡??ъ슜?쒕떎.
  - DB ?꾩슜 臾몃쾿 ?ъ슜 ???댁쑀/?泥?媛?μ꽦??二쇱꽍 ?먮뒗 留덉씠洹몃젅?댁뀡 硫붾え濡??④릿??
- 湲곕? ?④낵:
  - ?뱀젙 DB 踰ㅻ뜑 醫낆냽????텛怨? ?ν썑 DB ?꾪솚 ???섏젙 踰붿쐞? 由ъ뒪?щ? 以꾩씤??

## 0-57) DB Timestamp Timezone Fix (2026-02-25)
- ?댁뒋:
  - DB 諛섏쁺 ?쒓컙???쒕쾭/而⑦뀒?대꼫 湲곕낯 ??꾩〈 ?곹뼢?쇰줈 ?ㅼ젣 湲곕? ?쒓컙怨??닿툔??蹂댁씠??臾몄젣媛 諛쒖깮.
- 諛깆뿏??蹂寃?
  - `server/src/main/resources/application.yml`
    - `spring.jackson.time-zone: Asia/Seoul` 異붽?
    - `spring.jpa.properties.hibernate.jdbc.time_zone: Asia/Seoul` 異붽?
  - `server/src/main/java/community/CommunityApplication.java`
    - ?좏뵆由ъ??댁뀡 ?쒖옉 ??JVM 湲곕낯 ??꾩〈??`Asia/Seoul`濡?怨좎젙?섎룄濡??ㅼ젙
- ?덉젙??蹂댁젙:
  - `application.yml` ??源⑥쭊 ?몄퐫??二쇱꽍 臾몄옄?댁쓣 UTF-8 ?덉쟾 ?뺥깭濡??뺣━?섏뿬 ?뚯뒪??以?`snakeyaml ReaderException` ?щ컻 諛⑹?.
- 寃利?
  - `server`?먯꽌 `.\gradlew.bat compileJava` ?깃났
  - `server`?먯꽌 `.\gradlew.bat test --tests "community.admin.role.AdminRoleSecuritySmokeTest"` ?깃났
  - `server`?먯꽌 `.\gradlew.bat test` ?깃났

## 0-58) Chat Timestamp Forward Fix (2026-02-25)
- ?댁뒋:
  - 梨꾪똿 ?쒓컙??紐??쒓컙 怨쇨굅濡??쒖떆?섎뒗 ?꾩긽??諛쒖깮.
  - ?먯씤: 諛깆뿏??梨꾪똿 `createdAt`????꾩〈 ?녿뒗 臾몄옄??`yyyy-MM-dd HH:mm:ss`)濡??대젮?ㅺ퀬, ?꾨줎?몄뿉??`new Date(...)`濡??뚯떛?섎㈃??釉뚮씪?곗?蹂??댁꽍 李⑥씠媛 ?앷?.
- 諛깆뿏??蹂寃?
  - `server/src/main/java/community/chat/service/ChatService.java`
    - 梨꾪똿 `createdAt` ?묐떟??KST ?ㅽ봽???ы븿 ISO-8601(`2026-02-25T01:09:00+09:00`)?쇰줈 ?듭씪.
    - ?곸슜 ??? 硫붿떆吏 議고쉶, 硫붿떆吏 ?꾩넚 釉뚮줈?쒖틦?ㅽ듃, ?댁옣 ?쒖뒪??硫붿떆吏.
- ?꾨줎??蹂寃?
  - `client/api-client-ui/src/utils/helpers.js`
    - `normalizeChatTimestamp()` 異붽?:
      - legacy ?щ㎎(`yyyy-MM-dd HH:mm:ss`, timezone-less ISO)??KST(`+09:00`) 湲곗??쇰줈 蹂댁젙.
  - `client/api-client-ui/src/pages/Chat.jsx`
  - `client/api-client-ui/src/components/FloatingChat.jsx`
    - 梨꾪똿 硫붿떆吏 normalize ??`normalizeChatTimestamp()` ?곸슜.
- ?덉젙??蹂댁젙:
  - `Chat.jsx`???⑥븘 ?덈뜕 源⑥쭊 JSX 臾몄옄???쒓렇瑜?理쒖냼 踰붿쐞濡?蹂듦뎄??鍮뚮뱶 媛???곹깭濡??뺣━.
- 寃利?
  - `server`?먯꽌 `.\gradlew.bat compileJava` ?깃났
  - `server`?먯꽌 `.\gradlew.bat test` ?깃났
  - `client/api-client-ui`?먯꽌 `npm run build` ?깃났

## 0-59) Parking CSV Import + Search API (2026-02-25)
- 諛곌꼍:
  - 怨듦났?곗씠?고룷??`?꾧뎅二쇱감?μ젙蹂댄몴以?곗씠??csv`瑜??댁쁺 湲곕뒫(二쇱감??李얘린/?붽툑鍮꾧탳)?쇰줈 ?쒖슜?섍린 ?꾪빐 CSV ?먮낯 湲곕컲 ?곸옱/議고쉶 API瑜?異붽?.
- ?뚯씪 ?뚯뒪:
  - CSV 寃쎈줈: `C:/compose/minio-data/csv_data/?꾧뎅二쇱감?μ젙蹂댄몴以?곗씠??csv`
- 諛깆뿏??蹂寃?
  - 留덉씠洹몃젅?댁뀡:
    - `server/src/main/resources/db/migration/V4__parking_lot_table.sql`
    - `PARKING_LOT_TB`, `PARKING_LOT_SEQ`, 醫뚰몴/?대쫫 ?몃뜳???앹꽦
  - ?꾨찓???쒕퉬??API:
    - `community.facility.entity.parking.ParkingLot`
    - `community.facility.repository.parking.ParkingLotRepository`
    - `community.facility.service.parking.ParkingService`
      - CSV import(?꾩껜 ?ъ쟻??, 諛섍꼍 湲곕컲 寃?? 嫄곕━(km) 怨꾩궛, ?붽툑 ?뺣젹 吏??
    - `community.facility.controller.parking.ParkingController`
      - `GET /parking/lots`
    - `community.facility.controller.parking.AdminParkingController`
      - `POST /admin/parking/import` (?섎룞 ?ъ쟻??
  - ?ㅼ젙:
    - `application.yml`
      - `parking.csv.path`
      - `parking.csv.auto-import-on-startup`
  - ?섏〈??
    - `org.apache.commons:commons-csv:1.10.0` 異붽?
- API ?붿빟:
  - `GET /parking/lots?latitude={lat}&longitude={lng}&radius_km=3&paid_only=false&keyword=&sort=distance|base_fee&limit=50`
  - `POST /admin/parking/import?csv_path=...` (誘몄?????湲곕낯 寃쎈줈 ?ъ슜)
- 寃利?
  - `server`?먯꽌 `.\gradlew.bat compileJava` ?깃났
  - `server`?먯꽌 `.\gradlew.bat test` ?깃났

## 0-60) Parking Finder Screen (2026-02-25)
- 紐⑺몴:
  - 二쇱감??李얘린/?붽툑鍮꾧탳 湲곕뒫??癒쇱? ?ъ슜?????덈룄濡??꾨줎???붾㈃ 援ъ꽦 諛??쇱슦???곌껐.
- ?꾨줎??蹂寃?
  - ?좉퇋 ?섏씠吏:
    - `client/api-client-ui/src/pages/ParkingFinder.jsx`
    - 湲곕뒫:
      - ?꾩옱 ?꾩튂 湲곗? 寃??
      - 諛섍꼍/?ㅼ썙???좊즺留??뺣젹/limit ?꾪꽣
      - 寃??寃곌낵 移대뱶(嫄곕━, 1?쒓컙 ?덉긽?붽툑, ?댁쁺?쒓컙, 湲곕낯?붽툑/湲곕낯?쒓컙)
      - 醫뚰몴 湲곕컲 遺꾪룷 誘몃━蹂닿린 ?⑤꼸
  - ?쇱슦??
    - `client/api-client-ui/src/App.jsx`
    - `GET /app/parking` ?붾㈃ 異붽?
  - ?ㅻ퉬寃뚯씠??
    - `client/api-client-ui/src/components/Header.jsx`??二쇱감??硫붾돱 異붽?
    - `client/api-client-ui/src/pages/AllMenu.jsx`??二쇱감??硫붾돱 異붽?
- 諛깆뿏??蹂댁젙:
  - `ParkingController` ?붿껌 ?뚮씪誘명꽣瑜?snake_case 湲곕컲?쇰줈 ?섏떊?섎룄濡??뺣젹
    - `radius_km`
    - `paid_only`
- 寃利?
  - `server`?먯꽌 `.\gradlew.bat compileJava` ?깃났
  - `server`?먯꽌 `.\gradlew.bat test` ?깃났
  - `client/api-client-ui`?먯꽌 `npm run build` ?깃났

## 0-61) Parking Finder Advanced UI (2026-02-25)
- ?붿껌?ы빆 諛섏쁺:
  - ?ㅼ씠踰?吏???ㅻ쭏而??곕룞
  - 由ъ뒪??吏???좏깮 ?곕룞
  - 愿由ъ옄 CSV ?ъ쟻??踰꾪듉 異붽?
- ?꾨줎??蹂寃?
  - `client/api-client-ui/src/pages/ParkingFinder.jsx`
    - Naver Maps SDK 濡쒕뵫 泥댄겕 ??異붽?
    - 寃??寃곌낵 留덉빱 ?뚮뜑留?諛??좏깮 留덉빱 ?섏씠?쇱씠??
    - 由ъ뒪???대┃ ??吏??pan/?좏깮 ?숆린??
    - 愿由ъ옄(`ROLE_ADMIN`, `ROLE_MASTER`) ?꾩슜 CSV ?ъ쟻???⑤꼸/踰꾪듉 異붽?
      - `POST /admin/parking/import` ?몄텧
  - `client/api-client-ui/src/components/Header.jsx`
    - ?곷떒 硫붾돱/?꾩껜硫붾돱??`二쇱감?? 硫붾돱 ?몄텧
  - `client/api-client-ui/src/pages/AllMenu.jsx`
    - `二쇱감??李얘린` 硫붾돱 ?몄텧 諛?源⑥쭊 臾몄옄???뺣━
- 寃利?
  - `client/api-client-ui`?먯꽌 `npm run build` ?깃났
  - `server`?먯꽌 `.\gradlew.bat compileJava` ?깃났
  - `server`?먯꽌 `.\gradlew.bat test` ?깃났 (UP-TO-DATE)

## 0-62) Parking CSV Encoding Fallback Fix (2026-02-25)
- 諛곌꼍:
  - ?댁쁺 CSV(`Parking_Dataset.csv`)媛 CP949(MS949) ?몄퐫?⑹씤 ?섍꼍?먯꽌, UTF-8 怨좎젙 ?뚯떛?쇰줈 ?ㅻ뜑 留ㅼ묶???ㅽ뙣???곸옱 嫄댁닔媛 0?쇰줈 ?⑥뼱吏????덈뒗 臾몄젣 ?뺤씤.
- 諛깆뿏??蹂寃?
  - `server/src/main/java/community/parking/service/ParkingService.java`
    - CSV ?곸옱瑜?`parseParkingCsv(path, charset)`濡?遺꾨━.
    - UTF-8 ?뚯떛 ???꾩닔 ?ㅻ뜑(`二쇱감?κ?由щ쾲??, `二쇱감?λ챸`, `?꾨룄`, `寃쎈룄`) 誘멸?異쒖씠硫?`IllegalStateException` 諛쒖깮.
    - ?ㅽ뙣 ??`MS949`濡??먮룞 ?ъ떆?꾪븯??fallback 異붽?.
    - UTF-8 ?붿퐫???④퀎?먯꽌 諛쒖깮?섎뒗 `MalformedInputException`(=`IOException`)??fallback ??곸쑝濡??ы븿??CP949 ?뚯씪???덉젙?곸쑝濡??ъ떆??
- ?댁쁺 硫붾え:
  - 怨듦났?곗씠?고룷??CSV??諛고룷/?섏쭛 寃쎈줈???곕씪 UTF-8/CP949媛 ?쇱옱?????덉쑝誘濡? ?꾩옱 ?곸옱 濡쒖쭅? ???몄퐫?⑹쓣 紐⑤몢 ?덉슜.
  - CSV ?먮낯???숈씪 `二쇱감?κ?由щ쾲?? 以묐났 ?됱씠 ?ы븿?????덉뼱, ?곸옱 ??以묐났 愿由щ쾲?몃? 嫄대꼫?곕룄濡?蹂댁젙(Oracle `UK_PARKING_LOT_TB_MGMT` 異⑸룎 諛⑹?).

## 0-63) Parking Map White-Screen Fix (2026-02-25)
- 諛곌꼍:
  - `https://ctfmon.shop/app/parking` 吏꾩엯 ??肄섏넄??`TypeError: ... isEmpty is not a function`??諛쒖깮?섎ŉ ???붾㈃ ?몄텧.
- ?꾨줎??蹂寃?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/ParkingFinder.jsx`
    - Naver bounds 媛앹껜??`isEmpty()` ?섏〈???쒓굅?섍퀬, 留덉빱 醫뚰몴媛 ?ㅼ젣濡?異붽??섏뿀?붿? `hasBoundsPoint` ?뚮옒洹몃줈 `fitBounds` ?ㅽ뻾 ?щ?瑜??먮떒?섎룄濡?蹂寃?
- 寃利?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build` ?깃났
  - 鍮뚮뱶 ?곗텧臾? `C:/compose/minio-data/client/dist`

## 0-64) Admin Parking CSV Path Fix (2026-02-25)
- 諛곌꼍:
  - ?댁쁺 愿由ъ옄 ?붾㈃?먯꽌 CSV ?ъ쟻??踰꾪듉 ?대┃ ??`csvPath=C:/compose/...`媛 ?꾨떖?섏뼱, 由щ늼??而⑦뀒?대꼫 ?대? 寃쎈줈 誘몄〈?щ줈 `500 Internal Server Error` 諛쒖깮.
- ?꾨줎??蹂寃?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/ParkingFinder.jsx`
    - 愿由ъ옄 ?ъ쟻??湲곕낯 寃쎈줈瑜?`C:/compose/minio-data/csv_data/Parking_Dataset.csv` -> `/data/csv_data/Parking_Dataset.csv`濡?蹂寃?
- 寃利?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build` ?깃났
  - 鍮뚮뱶 ?곗텧臾? `C:/compose/minio-data/client/dist`

## 0-65) Parking Map Manual Location Pick (2026-02-25)
- ?붿껌?ы빆 諛섏쁺:
  - ?쒕쾭 蹂寃??놁씠 ?꾨줎?몄뿉??吏??湲곗? ?꾩튂瑜?吏곸젒 ?좏깮??二쇰? 二쇱감?μ쓣 ?ш??됲븷 ???덈룄濡?援ы쁽.
- ?꾨줎??蹂寃?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/ParkingFinder.jsx`
    - PC `rightclick` ?대깽?몃줈 ?대┃ 醫뚰몴瑜?湲곗??먯쑝濡?諛섏쁺.
    - 紐⑤컮??`longtap` ?대깽?몃줈 湲멸쾶 ?꾨Ⅸ 醫뚰몴瑜?湲곗??먯쑝濡?諛섏쁺.
    - ?좏깮 醫뚰몴???꾩슜 留덉빱(珥덈줉?? ?쒖떆.
    - 醫뚰몴 諛섏쁺 ??湲곗〈 寃??濡쒖쭅(`latitude`, `longitude`)???ъ궗?⑺빐 ?먮룞 ?ъ“??
    - 吏???⑤꼸???ъ슜 媛?대뱶 臾멸뎄(?고겢由?湲멸쾶 ?꾨Ⅴ湲? 異붽?.
- 寃利?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build` ?깃났
  - 鍮뚮뱶 ?곗텧臾? `C:/compose/minio-data/client/dist`

## 0-66) Parking Long-Press Fallback (2026-02-25)
- 諛곌꼍:
  - ?쇰? 紐⑤컮??釉뚮씪?곗?/SDK 議고빀?먯꽌 Naver `longtap` ?대깽??誘몃컻??媛?μ꽦???덉뼱 湲멸쾶 ?꾨Ⅴ湲?湲곕컲 ?꾩튂 ?좏깮???숈옉?섏? ?딆쓣 ???덉쓬.
- ?꾨줎??蹂寃?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/ParkingFinder.jsx`
    - `touchstart/touchmove/touchend/touchcancel` 湲곕컲 long-press fallback 異붽?(650ms, ?대룞 ?꾧퀎媛?12px).
    - ?붾㈃ 醫뚰몴瑜?吏??醫뚰몴濡?蹂?섑빐(`projection.fromOffsetToCoord`/`fromPointToCoord`) 湲곗? ?꾩튂 ?좏깮 濡쒖쭅怨??곌껐.
    - 以묐났 ?대깽??湲곕낯 `longtap` + fallback)濡??명븳 以묐났 ?좎뒪??以묐났 ?좏깮???쒓컙+醫뚰몴 湲곗? dedupe 泥섎━.
    - 吏???곸뿭 湲곕낯 而⑦뀓?ㅽ듃 硫붾돱瑜?留됱븘 ?고겢由??좏깮 UX ?덉젙??
- 寃利?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build` ?깃났
  - 鍮뚮뱶 ?곗텧臾? `C:/compose/minio-data/client/dist`

## 0-67) Parking Selected-Lot Detail Panel (2026-02-25)
- ?붿껌?ы빆 諛섏쁺:
  - 二쇱감??由ъ뒪?멸? ?쒖떆???곹깭?먯꽌 ??ぉ ?대┃ ?? ?묐떟?쇰줈 ?대? 諛쏆? ?곸꽭 ?꾨뱶瑜??ы솢?⑺빐 ?곸꽭?뺣낫瑜?諛붾줈 ?몄텧.
- ?꾨줎??蹂寃?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/ParkingFinder.jsx`
    - `selectedLotId` 湲곗? `selectedItem` 怨꾩궛 濡쒖쭅 異붽?.
    - 吏???섎떒/由ъ뒪???곷떒 ?곸뿭??`?좏깮 二쇱감???곸꽭` ?⑤꼸 異붽?.
    - ?몄텧 ??ぉ:
      - 二쇱감?λ챸, 二쇱냼
      - ?붽툑?뺤콉(??臾대즺, 湲곕낯/異붽? ?붽툑 諛??쒓컙)
      - ?댁쁺?쒓컙(?됱씪/?좎슂??怨듯쑕??
      - 寃곗젣諛⑸쾿/?꾪솕踰덊샇
      - 二쇱감硫댁닔/?μ븷?멸뎄???щ?
- 寃利?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build` ?깃났
  - 鍮뚮뱶 ?곗텧臾? `C:/compose/minio-data/client/dist`

## 0-68) Mobile Detail Transition + Marker Cleanup (2026-02-25)
- 諛곌꼍:
  - 紐⑤컮?쇱뿉??湲멸쾶 ?꾨Ⅸ ??湲곗????좏깮 ??珥덈줉 留덉빱 ?놁뿉 二쇳솴 ?좏깮 留덉빱媛 ?꾩쟻?섏뼱 ?щ윭 媛?蹂댁씠???꾩긽.
  - 紐⑤컮??由ъ뒪???대┃ ???곸꽭?뺣낫瑜?媛숈? ?붾㈃ ?⑤꼸???꾨땶 蹂꾨룄 ?곸꽭 ?붾㈃泥섎읆 蹂닿퀬 ?띠? ?붽뎄?ы빆.
- ?꾨줎??蹂寃?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/ParkingFinder.jsx`
    - 留덉빱 ?뺣━ ??湲곗〈 二쇳솴 ?좏깮 留덉빱(`selectedMarkerRef`)瑜?`setMap(null)`濡?紐낆떆 ?쒓굅???꾩쟻 ?뚮뜑留?諛⑹?.
    - 由ъ뒪???대┃ ?몃뱾??`handleSelectLotFromList`) 異붽?.
    - 紐⑤컮??`lg:hidden`) ?꾩슜 ?곸꽭 ?ㅻ쾭?덉씠 ?⑤꼸 異붽?:
      - 由ъ뒪????ぉ ?대┃ ???곸꽭 ?⑤꼸 ?ㅽ뵂
      - ?リ린 踰꾪듉(`X`) ?쒓났
      - ?붽툑/?댁쁺?쒓컙/寃곗젣/?곕씫 ?뺣낫 ?쒖떆
    - ?좏깮 ??ぉ???щ씪吏硫?紐⑤컮???곸꽭 ?⑤꼸 ?먮룞 ?ロ옒 泥섎━.
- 寃利?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build` ?깃났
  - 鍮뚮뱶 ?곗텧臾? `C:/compose/minio-data/client/dist`

## 0-69) Parking Fee Filter 3-State + Enter Search (2026-02-25)
- ?붿껌?ы빆 諛섏쁺:
  - 寃??議곌굔???붽툑 ?꾪꽣瑜?`紐⑤몢 / 臾대즺 / ?좊즺` 3?④퀎濡??뺤옣.
  - ?ㅼ썙???レ옄 ?낅젰 ?꾨뱶?먯꽌 `Enter` ?낅젰 ??利됱떆 寃???ㅽ뻾.
- ?꾨줎??蹂寃?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/ParkingFinder.jsx`
    - 湲곗〈 `paidOnly` 泥댄겕諛뺤뒪瑜?`feeFilter` ??됲듃(`all`, `free`, `paid`)濡?援먯껜.
    - 諛깆뿏???붿껌? `paid_only`瑜?`feeFilter === "paid"`???뚮쭔 `true`濡??꾩넚.
    - `free` ?좏깮 ???묐떟 紐⑸줉?먯꽌 `fee_info === "臾대즺"` ??ぉ留??꾨줎?몄뿉??異붽? ?꾪꽣留?
    - `handleSearchEnter` 異붽?:
      - `Enter` ?낅젰(IME 議고빀 以??쒖쇅) ??`fetchLots()` 利됱떆 ?몄텧.
      - ?ㅼ썙?? 諛섍꼍, 理쒕?媛쒖닔 ?낅젰 ?꾨뱶??`onKeyDown` ?곌껐.
- 寃利?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build` ?깃났
  - 鍮뚮뱶 ?곗텧臾? `C:/compose/minio-data/client/dist`

## 0-70) Parking Keyword-to-Center Geocode (2026-02-25)
- ?붿껌?ы빆 諛섏쁺:
  - ?ㅼ썙??吏??챸/二쇱냼)瑜??⑥닚 ?꾪꽣媛 ?꾨땲??湲곗? ?꾩튂濡??ъ슜??諛섍꼍 寃?됲븷 ???덈룄濡?媛쒖꽑.
- ?꾨줎??蹂寃?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/ParkingFinder.jsx`
    - `?ㅼ썙??湲곗? ?꾩튂 ?ㅼ젙` 踰꾪듉 異붽?.
    - Naver Maps geocoder(`window.naver.maps.Service.geocode`)濡??ㅼ썙?쒕? 醫뚰몴濡?蹂??
    - 蹂?섎맂 醫뚰몴瑜?`center`濡?諛섏쁺?섍퀬 吏??以묒떖/以?媛깆떊, 湲곗? 留덉빱 ?쒖떆.
    - 湲곗〈 諛섍꼍 寃??濡쒖쭅? `center` 蹂寃??몃━嫄곕? ?ъ궗?⑺빐 ?먮룞 ?ъ“??
    - 吏?ㅼ퐫??吏꾪뻾 以?踰꾪듉 濡쒕뵫 ?곹깭(`?꾩튂 李얜뒗 以?..`) ?몄텧.
- 寃利?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build` ?깃났
  - 鍮뚮뱶 ?곗텧臾? `C:/compose/minio-data/client/dist`

## 0-71) Parking Action Button Layout Update (2026-02-25)
- ?붿껌?ы빆 諛섏쁺:
  - `?ㅼ썙??湲곗? ?꾩튂 ?ㅼ젙`怨?`寃?됲븯湲? 踰꾪듉????븷 援щ텇??吏곴??곸쑝濡?蹂댁씠?꾨줉 ?꾩튂 ?щ같移?
- ?꾨줎??蹂寃?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/ParkingFinder.jsx`
    - 醫뚯륫 寃??議곌굔 移대뱶:
      - `?ㅼ썙??湲곗? ?꾩튂 ?ㅼ젙` 踰꾪듉??二쇱슂(primary) ?≪뀡 ?ㅽ??쇰줈 ?좎?.
      - 湲곗〈 ?섎떒 `寃?됲븯湲? 踰꾪듉 ?쒓굅.
    - 吏???⑤꼸 ?곷떒:
      - 寃곌낵 嫄댁닔 諛곗? ?놁뿉 `寃?됲븯湲? 踰꾪듉 諛곗튂.
      - ?꾩옱 吏???꾪꽣 ?곹깭 湲곗? ?ъ“?뚮씪??留λ씫??吏???곸뿭?먯꽌 諛붾줈 ?ㅽ뻾 媛?ν븯?꾨줉 援ъ꽦.
- 寃利?
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build` ?깃났
  - 鍮뚮뱶 ?곗텧臾? `C:/compose/minio-data/client/dist`

## 0-11) Member Withdrawal Soft-Delete Update (2026-02-24)
- 諛곌꼍:
  - ?뚯썝?덊눜 ??臾쇰━ `DELETE`濡??명빐 Oracle FK ?쒖빟(?? `ORA-02292`)??諛쒖깮?????덉뼱 ?덊눜 泥섎━ 諛⑹떇???곹깭 ?꾪솚?쇰줈 蹂寃?
- 諛깆뿏??蹂寃?
  - `DELETE /members` ?몄텧 ???뚯썝 ?덉퐫?쒕? ??젣?섏? ?딄퀬 `member_status=MEMBER_QUIT`濡??꾪솚.
  - ?덊눜 怨꾩젙 ?ъ씤利?李⑤떒:
    - ?쇰컲 濡쒓렇??`MemberDetailsService`)?먯꽌 `MEMBER_QUIT` 怨꾩젙? `ACCOUNT_DISABLED` 泥섎━.
    - 由ы봽?덉떆 ?좏겙 ?щ컻湲?`auth/refreshtoken/AuthService`) 李⑤떒.
    - OAuth2 濡쒓렇???깃났 寃쎈줈(`Oauth2MemberSuccessHandler`)?먯꽌??李⑤떒.
  - ?좏겙 湲곕컲 ?ъ슜??議고쉶 寃쎈줈(`MemberService.loginMemberFindByToken`)?먯꽌 ?덊눜 怨꾩젙 ?묎렐 李⑤떒.
- ?꾨줎??蹂寃?
  - `client/api-client-ui/src/pages/Mypage.jsx` ?덊눜 踰꾪듉??泥섎━以??곹깭(`deletingAccount`) 異붽?.
  - 以묐났 ?대┃ 諛⑹?(`disabled`) 諛??깃났/?ㅽ뙣 ?좎뒪??硫붿떆吏 諛섏쁺.
- 寃利?
  - 諛깆뿏?? `server`?먯꽌 `.\gradlew.bat compileJava` ?깃났.
  - ?꾨줎?? `client/api-client-ui`?먯꽌 `npm run build` ?깃났.
  - 諛깆뿏???뚯뒪?? `server`?먯꽌 `.\gradlew.bat test` ?ㅽ뻾, `QueueControllerIntegrationTest.joinAndStatusTest` 1嫄??ㅽ뙣(?쇱씤 `63`, 湲곕? rank=0 遺덉씪移?, ?섎㉧吏 8嫄??듦낵/1嫄??ㅽ궢.

## 0-12) Member Reactivation Signup Update (2026-02-24)
- ?붽뎄?ы빆:
  - ?덊눜(`MEMBER_QUIT`) ?뚯썝???숈씪 ?대찓?쇰줈 ?ш??????좉퇋 row ?앹꽦???꾨땲??湲곗〈 怨꾩젙 蹂듦뎄 諛⑹떇?쇰줈 泥섎━.
- 諛깆뿏??蹂寃?
  - `MemberService.createMember`??遺꾧린 異붽?:
    - ?대찓??誘몄〈?? ?좉퇋 媛???좎?
    - ?대찓??議댁옱 + `MEMBER_QUIT`: 怨꾩젙 蹂듦뎄(`MEMBER_ACTIVE`) ???낅젰媛??대쫫/?꾪솕/鍮꾨?踰덊샇) 媛깆떊
    - ?대찓??議댁옱 + ?쒖꽦怨꾩젙: 湲곗〈?濡?`MEMBER_EXISTS(409)`
  - `/members/check-email`??媛?⑹꽦 ?먮떒?먯꽌 `MEMBER_QUIT`? 媛??媛??`available=true`)?쇰줈 泥섎━.
- 寃利?
  - `server`?먯꽌 `.\gradlew.bat compileJava` ?깃났.

## 0) API Collaboration Quick Start (2026-02-21)
- API ?⑥씪 ?뚯뒪??`OpenAPI`濡?愿由ы븳?? (`/swagger-ui/index.html`, `/v3/api-docs`)
- `README.md`??媛쒖슂/?댁쁺 ?뺤콉/留곹겕 以묒떖?쇰줈 ?좎??쒕떎.
- API 蹂寃?PR? ?꾨옒 臾몄꽌瑜??④퍡 媛깆떊?쒕떎.
  - `.github/PULL_REQUEST_TEMPLATE.md`
  - `docs/API_CHANGE_CHECKLIST.md`
- ?꾨줎?몄뿏?쒕뒗 諛깆뿏??肄붾뱶 吏곸젒 ?댁꽍 ???OpenAPI + ?덉떆 ?묐떟 湲곗??쇰줈 媛쒕컻?쒕떎.

## 0) Agent Collaboration Rules (2026-02-21)
- 紐⑤뱺 ?ㅽ뻾 紐낅졊 ??愿??蹂寃쎌궗???댁쁺 硫붾え瑜?`README.md`??諛섏쁺?쒕떎.
- 肄붾뱶 蹂寃????듭떖 濡쒖쭅/二쇱쓽?ы빆 二쇱꽍? ?쒓?濡??묒꽦?쒕떎.
- UI 援ы쁽 ???ъ슜???≪뀡?먮뒗 ?쇰뱶諛깆쓣 湲곕낯 ?쒓났?쒕떎. (泥섎━以?濡쒕뵫, ?깃났/?ㅽ뙣 硫붿떆吏, 以묐났 ?대┃ 諛⑹?)
- API JSON ?ㅼ씠諛띿? ?쒕쾭 ?ㅼ젙(`jackson.property-naming-strategy: SNAKE_CASE`)???곕Ⅸ?? 愿由ъ옄 API payload??snake_case瑜?湲곕낯?쇰줈 ?ъ슜?쒕떎.
- ?꾩옱 docker compose ?섍꼍 ?숈옉怨??ㅼ젣 ?댁쁺 ?꾨찓??`https://ctfmon.shop/`)??湲곗??쇰줈 媛쒕컻/?댁쁺?섎ŉ, ?꾨찓??諛고룷 ?ㅼ젙???뺤옣 媛?ν븯寃??좎??쒕떎.
- 援ы쁽 ?붿껌???꾨땶 ?섏궗寃곗젙/?섍껄 吏덈Ц? ?ㅼ쓬 4媛?愿?먯쑝濡?寃?좏븳??
  - 10?꾩감 ?댁긽 諛깆뿏??媛쒕컻??
  - 10?꾩감 ?댁긽 ?꾨줎?몄뿏??媛쒕컻??
  - 10?꾩감 ?댁긽 ?꾨줈?앺듃 湲고쉷??
  - 10?꾩감 ?댁긽 留덉???
- ??4媛?愿?먯쓽 ?쇱쓽 ?붿빟怨?理쒖쥌 ?쒖븞?덉쓣 ?쒓났?섎ŉ, 理쒖쥌 ?섏궗寃곗젙? ?ъ슜?먭? ?쒕떎.

## 0-2) 洹쒖튃 臾몄꽌 蹂寃??먯튃 (2026-02-21)
- 媛쒕컻/?뚯뒪??以?諛섎났 ?댁뒋, ?섍꼍 異⑸룎, 洹쒖튃-援ы쁽 遺덉씪移섍? 諛쒓껄?섎㈃ 洹쒖튃 臾몄꽌 媛깆떊??寃?좏븳??
- 洹쒖튃 臾몄꽌瑜?諛붽? ?뚮뒗 蹂寃??댁쑀? ?곹뼢 踰붿쐞瑜?癒쇱? 怨듭쑀?쒕떎.
- 蹂寃쎌? `AGENTS.md`, `skills/*/SKILL.md`, `README.md`瑜??④퍡 留욎떠 ?쇨??깆쓣 ?좎??쒕떎.
- 蹂寃??꾩뿉??臾댁뾿????諛붽엥?붿?? 湲곕? ?④낵(?덈갑?섎뒗 臾몄젣)瑜??④퍡 湲곕줉?쒕떎.

## 0-1) YAML 湲곕컲 肄붾뵫 泥댄겕?ъ씤??(2026-02-21)
- 湲곗? ?ㅼ젙 ?뚯씪:
  - `server/src/main/resources/application.yml`
  - `server/src/main/resources/application-api-key.yml`
  - `server/src/test/resources/application-test.yml`
- DB??Oracle(`Oracle12cDialect`) 湲곗??쇰줈 援ы쁽?쒕떎.
- Oracle ?덉빟?대? ?뚯씠釉?而щ읆紐낆쑝濡??ъ슜?섏? ?딅뒗??
- PK ?꾨왂? Oracle ?쒗???ъ슜???곗꽑 寃?좏븳??
- docker compose ?몄뒪??`oracle`, `redis`)? ?뚯뒪???몄뒪??`localhost`)瑜?遺꾨━???ㅻ，??
- `ddl-auto=update`??媛쒕컻 ?몄쓽 ?ㅼ젙?쇰줈 媛꾩＜?섍퀬, ?댁쁺 諛고룷??留덉씠洹몃젅?댁뀡 湲곕컲?쇰줈 ?ㅺ퀎?쒕떎.
- 鍮꾨???JWT/API ?ㅻ뒗 ?섎뱶肄붾뵫?섏? ?딄퀬 ?섍꼍蹂???먮뒗 ?쒗겕由?二쇱엯???곗꽑?쒕떎.
- ?뚯뒪???몄쓽濡?H2瑜??ъ슜???뚮룄 湲곕낯 `application.yml` Oracle ?ㅼ젙? ?좎??섍퀬, ?뚯뒪???꾩슜 ?ㅼ젙(`application-test.yml`)???ъ슜?쒕떎.
- ?뚯뒪??醫낅즺 ??Oracle 湲곕컲 濡쒓렇???숈옉 蹂듦뎄 ?щ?瑜??뺤씤?쒕떎.

## 0-3) Migration & Release Rules (2026-02-21)
- DB ?ㅽ궎留?蹂寃쎌? 留덉씠洹몃젅?댁뀡 ?뚯씪 湲곕컲?쇰줈 愿由ы븯怨?`ddl-auto` ?섏〈 諛고룷瑜?吏?묓븳??
- ?뷀떚??異붽?/?섏젙 ?붿껌 ??Flyway SQL ?앹꽦源뚯? 湲곕낯 ?묒뾽?쇰줈 ?ы븿?쒕떎.
- 由대━利???泥댄겕: 鍮뚮뱶/?뚯뒪???섍꼍媛?李⑥씠/濡ㅻ갚 寃쎈줈 ?뺤씤.
- 由대━利???泥댄겕: 濡쒓렇?? 沅뚰븳, ?듭떖 API ?ㅻえ???뚯뒪??湲곕줉.
- Flyway ?곸슜 ?곹깭(2026-02-21):
  - ?섏〈??異붽?: `org.flywaydb:flyway-core`
  - 寃쎈줈: `server/src/main/resources/db/migration`
  - 湲곕낯 ?ㅼ젙: `spring.flyway.enabled=true`, `baseline-on-migrate=true`
  - ?뚯뒪???ㅼ젙: `application-test.yml`?먯꽌 `spring.flyway.enabled=false`
  - 鍮뚮뱶 寃利? `server`?먯꽌 `.\gradlew.bat compileJava` ?깃났 (warning 5嫄? 而댄뙆???깃났)

## 0-4) API Contract & Error Code Rules (2026-02-21)
- API ?꾨뱶紐?????꾩닔媛?蹂寃쎌? 怨꾩빟 蹂寃쎌쑝濡?愿由ы븯怨??ъ쟾 怨듭쑀?쒕떎.
- ?섏쐞 ?명솚 遺덇? 蹂寃쎌? 踰꾩쟾 遺꾨━ ?먮뒗 ?좎삁 ?꾨왂???④퍡 ?쒖떆?쒕떎.
- ?좉퇋 ?먮윭肄붾뱶??湲곗〈 ?묐떟 洹쒖빟(`status`, `code`, `message`)???곕Ⅸ??

## 0-5) Observability & Incident Rules (2026-02-21)
- ?듭떖 ?쇰꼸 ?대깽??媛?? 濡쒓렇?? ?듭떖 ?꾪솚 湲곕뒫) 濡쒓퉭 ?ъ씤?몃? ?좎??쒕떎.
- ?꾨찓???꾨줉???섍꼍?먯꽌 異붿쟻 媛?ν븳 ?묎렐 濡쒓렇(`X-Forwarded-For`, origin ??瑜?怨좊젮?쒕떎.
- ?μ븷 怨듭???`?꾩긽/?곹뼢 踰붿쐞/?꾩떆 ????ㅼ쓬 怨듭? ?쒖젏` ?뺤떇?쇰줈 ?묒꽦?쒕떎.

## 0-6) UI Smoke Rules (2026-02-21)
- 由대━利???理쒖냼 ?ㅻえ???쒕굹由ъ삤:
  - 濡쒓렇??濡쒓렇?꾩썐 ?숈옉
  - 沅뚰븳 遺꾧린(`ROLE_USER`/`ROLE_ADMIN`)
  - ?듭떖 API 3媛??댁긽 ?뺤긽 ?묐떟
- ?ㅽ뙣 ??諛고룷瑜?蹂대쪟?섍퀬 ?먯씤/??묒쓣 湲곕줉?쒕떎.

## 0-7) Incident SLA (2026-02-21)
- ?μ븷 ?몄? ??15遺??대궡 1李?怨듭?.
- ?μ븷 吏꾪뻾 以?30遺??⑥쐞 ?꾩냽 怨듭?.
- 蹂듦뎄 ???먯씤/?곹뼢/?щ컻諛⑹? ?梨낆쓣 ?뺣━??怨듭쑀.

## 0-8) Release Note Template (2026-02-21)
- 諛고룷 ?좎쭨:
- ?ъ슜???곹뼢 ?붿빟:
- 二쇱슂 蹂寃??ы빆:
- API/DB/?ㅼ젙 蹂寃?
- 濡ㅻ갚 諛⑸쾿:
- 寃利?寃곌낵(而댄뙆???뚯뒪???ㅻえ??:

## 0-9) Queue/Ranking/Anomaly Update (2026-02-21)
- Queue 怨좊룄??(湲곗〈 API ?좎?):
  - `POST /api/queue/join`
  - `GET /api/queue/status`
  - `DELETE /api/queue/leave`
  - ?대? 媛쒖꽑: ?ъ젒???쒕쾲 蹂듦뎄(吏㏃? grace), ?쒖꽦 ?몄뀡 TTL, 湲곗븘 諛⑹? ?좊컻 濡쒖쭅
  - ?묐떟???좏깮 ?꾨뱶 異붽?: `waitedSeconds`, `priority`, `rejoinGraceSeconds`
- Ranking 怨좊룄??
  - `GET /boards/rankBoards` ?대? ?뺣젹???쒓컙 媛먯뇿 ?먯닔(Like/View + Age decay)濡?媛쒖꽑
  - 湲곗〈 endpoint/?묐떟 援ъ“???좎?
- ?댁긽?됰룞 ?먯? ?뚯씠?꾨씪??
  - Redis 湲곕컲 遺꾨떦 移댁슫??+ EWMA/Z-score ?먯?
  - ?곕룞 寃쎈줈: queue join/status, board like toggle
  - 議고쉶 API 異붽?: `GET /stats/anomalies?limit={1..200}`
  - 鍮뚮뱶 寃利? `server`?먯꽌 `.\gradlew.bat compileJava` ?깃났 (warning 5嫄? 而댄뙆???깃났)

## 0-10) Admin Messenger & Report Update (2026-02-22)
- DB 留덉씠洹몃젅?댁뀡 異붽?: `server/src/main/resources/db/migration/V3__admin_notification_and_report.sql`
  - `ADMIN_NOTIFICATION_TB`, `CONTENT_REPORT_TB` 諛??쒗???몃뜳???앹꽦
- 愿由ъ옄 硫붿떊? API:
  - `GET /admin/notifications?readYn=&page=&size=`
  - `PATCH /admin/notifications/{notification-id}/read`
  - `POST /admin/notifications/read-all`
  - `GET /admin/notifications/unread-count`
- ?좉퀬 API:
  - ?ъ슜?? `POST /reports`, `GET /reports/my`
  - 愿由ъ옄: `GET /admin/reports`, `GET /admin/reports/{report-id}`, `PATCH /admin/reports/{report-id}`
- ?댁긽?먯? ?곕룞:
  - Incident ?앹꽦/議곗튂 ??愿由ъ옄 ?뚮┝ ?먮룞 ?곸옱
- 蹂댁븞 ?뺤콉:
  - `POST /reports`, `GET /reports/my`??`ROLE_USER` ?꾩슂
- 寃利?
  - 諛깆뿏??`.\gradlew.bat compileJava` ?깃났
  - ?꾨줎??`npm run build` ?깃났(湲곗〈 `Mypage.jsx` JSX 寃쎄퀬 1嫄??좎?)

## 0-11) Role Management Update (2026-02-22)
- DB 留덉씠洹몃젅?댁뀡 異붽?: `server/src/main/resources/db/migration/V4__admin_role_management.sql`
  - `ADMIN_ROLE_AUDIT_TB` 諛??쒗???몃뜳???앹꽦
- 愿由ъ옄 沅뚰븳愿由?API:
  - `GET /admin/roles/members?keyword=&page=&size=`
  - `PATCH /admin/roles/members/{member-id}` (`roles`, `reason`)
  - `GET /admin/roles/audits?page=&size=`
- ?댁쁺 ?덉쟾 洹쒖튃:
  - ?먭린 ?먯떊??`ROLE_ADMIN` ?쒓굅 湲덉?
  - 留덉?留?愿由ъ옄 怨꾩젙??`ROLE_ADMIN` ?쒓굅 湲덉?
  - ?덉슜 role? ?꾩옱 `ROLE_USER`, `ROLE_ADMIN`?쇰줈 ?쒗븳
- 愿由ъ옄 硫붿떊? ?곕룞:
  - 沅뚰븳 蹂寃???`MEMBER_ROLE_CHANGED` ?뚮┝ ?먮룞 ?곸옱
- ?꾨줎??愿由ъ옄 ?붾㈃:
  - `/app/admin/anomalies`??沅뚰븳愿由?沅뚰븳蹂寃쎌씠???⑤꼸 異붽?

## 0-12) ROLE_MASTER Bootstrap Update (2026-02-22)
- 珥덇린 理쒓퀬沅뚰븳 遺?몄뒪?몃옪 ?ㅻ? `mail.address.master`濡??꾪솚
  - ?꾩옱 媛? `server/src/main/resources/application.yml`??`admin@gmail.com`
- `CustomAuthorityUtils` ?뺤콉 蹂寃?
  - master 硫붿씪? 媛??珥덇린 ?앹꽦 ??`ROLE_MASTER`, `ROLE_USER` 遺??
  - ?쇰컲 硫붿씪? `ROLE_USER` 遺??
- 蹂댁븞 ?뺤콉 蹂寃?
  - `/admin/roles/**`??`ROLE_MASTER`留??묎렐 媛??
  - `/admin/**`, `GET /stats/anomalies`??`ROLE_ADMIN` ?먮뒗 `ROLE_MASTER` ?덉슜
- OAuth 濡쒓렇???숆린??蹂寃?
  - 湲곗〈 DB???댁쁺 沅뚰븳(`ROLE_ADMIN`)??濡쒓렇??????뼱?곗? ?딅룄濡??섏젙
  - master 硫붿씪 怨꾩젙?먮뒗 濡쒓렇????`ROLE_MASTER`瑜???긽 蹂댁젙
- ?쇰컲 濡쒓렇???숆린??蹂寃?
  - `MemberDetailsService`?먯꽌 master 硫붿씪 怨꾩젙 濡쒓렇????`ROLE_MASTER`, `ROLE_USER` ?먮룞 蹂댁젙
- 愿由ъ옄 沅뚰븳 UI ?쇰뱶諛?媛쒖꽑:
  - `/app/admin/anomalies` 沅뚰븳愿由??⑤꼸?먯꽌 沅뚰븳 蹂寃??깃났/?ㅽ뙣 ?좎뒪???쒖떆
  - 沅뚰븳 遺議?403), ?좏슚???ㅻ쪟(400) ??利됱떆 ?ъ슜?먯뿉寃??먯씤 硫붿떆吏 ?몄텧
  - `??沅뚰븳 諛곗?`(MASTER/ADMIN) ?쒖떆 諛?MASTER媛 ?꾨땺 ??沅뚰븳遺??踰꾪듉 鍮꾪솢?깊솕
  - snake_case ?묐떟(`member_id`)???몄떇?섎룄濡?蹂댁젙??`member-id long` ?뚮씪誘명꽣 ?ㅻ쪟 ?섏젙

## 0-13) Security Smoke Test Update (2026-02-22)
- 沅뚰븳 API ?ㅻえ???뚯뒪??異붽?:
  - `server/src/test/java/community/admin/role/AdminRoleSecuritySmokeTest.java`
  - 寃利??쒕굹由ъ삤:
    - `ROLE_MASTER`??`GET /admin/roles/members`, `PATCH /admin/roles/members/{member-id}` ?묎렐 ?깃났
    - `ROLE_ADMIN`? ?숈씪 ?붾뱶?ъ씤???묎렐 ??`403` ?뺤씤
- ?뚯뒪???섍꼍 ?꾨줈?쇳떚 蹂닿컯:
  - `server/src/test/resources/application-test.yml`??`naver_open.*`, `naver.client.*` ?붾?媛?異붽?
- ?ㅽ뻾 寃利?
  - `.\gradlew.bat test --tests "community.admin.role.AdminRoleSecuritySmokeTest"` ?깃났

## 0-14) Admin Access Split Fix (2026-02-22)
- ?뺤콉 ?뺣젹:
  - `ROLE_ADMIN`: ?댁긽?먯?/?좉퀬/硫붿떊? 湲곕뒫 ?ъ슜 媛??
  - `ROLE_MASTER`: ??湲곕뒫 + 沅뚰븳愿由?`/admin/roles/**`) 湲곕뒫 ?ъ슜 媛??
- ?꾨줎???섏젙:
  - `AdminAnomalies` 吏꾩엯 ??MASTER ?꾩슜 API(`/admin/roles/members`, `/admin/roles/audits`)??`ROLE_MASTER`???뚮쭔 ?몄텧
  - `ROLE_ADMIN` 吏꾩엯 ??403?쇰줈 ?꾩껜 ?붾㈃ 濡쒕뵫 ?ㅽ뙣?섎뜕 臾몄젣 ?섏젙
  - 沅뚰븳愿由??뱀뀡? MASTER?먭쾶留??몄텧

## 0-15) Admin Core Ops Update (2026-02-22)
- DB 留덉씠洹몃젅?댁뀡 異붽?: `server/src/main/resources/db/migration/V5__admin_sanction_moderation_audit.sql`
  - ?좉퇋 ?뚯씠釉?
    - `ADMIN_SANCTION_TB` (?ъ슜???쒖옱/?댁젣 ?대젰)
    - `ADMIN_MODERATION_ACTION_TB` (肄섑뀗痢??④?/蹂듦뎄 ?대젰)
  - ?ㅽ궎留?蹂寃?
    - `BOARD`, `BOARD_COMMENT`??`HIDDEN_YN`, `MODERATED_BY`, `MODERATED_AT`, `MODERATE_REASON` 而щ읆 異붽?
- ?ъ슜???쒖옱 API:
  - `GET /admin/sanctions?status=ALL|ACTIVE|RELEASED&page=&size=`
  - `POST /admin/sanctions`
  - `PATCH /admin/sanctions/{sanction-id}/release`
  - 濡쒓렇??李⑤떒 ?곕룞:
    - ?쇰컲 濡쒓렇?? `MemberDetailsService`?먯꽌 ACTIVE ?쒖옱 怨꾩젙 李⑤떒
    - OAuth 濡쒓렇?? ?깃났 ?몃뱾?ъ뿉??ACTIVE ?쒖옱 怨꾩젙 李⑤떒(423)
- 肄섑뀗痢?紐⑤뜑?덉씠??API:
  - `GET /admin/moderation/boards?hiddenYn=&page=&size=`
  - `PATCH /admin/moderation/boards/{board-id}` (?④?/蹂듦뎄)
  - `GET /admin/moderation/comments?hiddenYn=&page=&size=`
  - `PATCH /admin/moderation/comments/{comment-id}` (?④?/蹂듦뎄)
  - 怨듦컻 議고쉶?먯꽌 ?④? ?쒖쇅:
    - 寃뚯떆湲/?볤? ?쇰컲 議고쉶/??궧/?닿? 議고쉶??`hiddenYn=false`留??몄텧
- ?듯빀 Audit API:
  - `GET /admin/audits?type=ALL|ROLE|REPORT|MODERATION|SANCTION|ANOMALY&page=&size=`
  - ROLE/REPORT/MODERATION/SANCTION/ANOMALY 濡쒓렇瑜??듯빀 議고쉶

## 0-16) Login Stability Fix (2026-02-22)
- 利앹긽: 濡쒓렇??遺덇?(蹂댁븞 ?ㅼ젙 蹂寃??댄썑)
- ?먯씤: `SecurityConfiguration`?먯꽌 OAuth ?깃났 ?몃뱾?щ? 吏곸젒 `new`濡??앹꽦?섎ŉ ?쒖옱 ?쒕퉬???섏〈?깃퉴吏 ?곌껐?섏뼱 鍮?珥덇린???쒖꽌媛 瑗ъ씪 ?꾪뿕???앷?
- 議곗튂:
  - `SecurityConfiguration`?먯꽌 湲곗〈 Spring Bean??`oauth2MemberSuccessHandler`瑜?吏곸젒 ?ъ슜?섎룄濡??섏젙
  - 遺덊븘?뷀븳 `AdminSanctionService` 吏곸젒 ?섏〈???쒓굅
- 寃利?
  - `server`?먯꽌 `.\gradlew.bat compileJava` ?깃났
  - ?꾨줎??`api-client-ui`?먯꽌 `npm run build` ?깃났
- ?꾨찓??沅뚰븳 寃??蹂닿컯:
  - 寃뚯떆湲/?볤?/泥⑤??뚯씪 ?섏젙쨌??젣 濡쒖쭅?먯꽌 `ROLE_MASTER`??愿由ъ옄 沅뚰븳?쇰줈 ?몄젙

## 0-17) OAuth2 Domain Redirect Compatibility Fix (2026-02-23)
- 利앹긽:
  - Google OAuth2 濡쒓렇????釉뚮씪?곗??먯꽌 ?좏겙 諛섏쁺???ㅽ뙣?섍굅??肄쒕갚 ?붾㈃??鍮꾩젙??醫낅즺??
  - Postman 湲곕컲 諛깆뿏???좏겙 諛쒓툒? ?뺤긽
- ?먯씤:
  - OAuth ?깃났 ??由щ떎?대젆??URI媛 FE 媛쒕컻 URL(`http://localhost:5173/oauth/success`)濡?怨좎젙?섏뼱 ?꾨찓???꾨줉???섍꼍?먯꽌 遺덉씪移?
  - 荑쇰━ ?뚮씪誘명꽣 ?대쫫??snake_case(`access_token`, `refresh_token`)留??꾨떖?섎뒗 寃쎌슦 FE ?뚯떛 ?꾨씫 媛??
- 議곗튂:
  - `Oauth2MemberSuccessHandler`?먯꽌 由щ떎?대젆?몃? ?붿껌 ?ㅻ뜑(`X-Forwarded-*`) 湲곕컲 ?숈쟻 ?꾨찓?몄쑝濡??앹꽦
  - 由щ떎?대젆??寃쎈줈瑜?`/login`?쇰줈 ?듭씪?섍퀬, ?좏겙 荑쇰━瑜?camelCase + snake_case ?숈떆 ?쒓났
  - FE `Login.jsx`?먯꽌 OAuth ?좏겙 ?뚯떛 ??camelCase/snake_case 紐⑤몢 ?덉슜
- 寃利?
  - `server`?먯꽌 `.\gradlew.bat compileJava` ?깃났

## 1) Goal
??臾몄꽌???꾨줎?몄뿏??援ы쁽 ???꾩슂???붾㈃, API, ?몄쬆/沅뚰븳 ?먮쫫??鍮좊Ⅴ寃??곌껐?섍린 ?꾪븳 媛쒕컻 臾몄꽌??

## 2) Auth and Token Rules
- Login endpoint: `POST /members/login`
- Access token: response header `Authorization: Bearer {token}`
- Refresh token: response header `Refresh: {token}`
- Logout endpoint: `POST /members/logout`

Frontend rule:
- ?붿껌 ?명꽣?됲꽣?먯꽌 `Authorization` ?ㅻ뜑 ?먮룞 遺李?
- `401` 諛쒖깮 ??refresh ?щ컻湲?濡쒖쭅(?먮뒗 ?щ줈洹몄씤) 泥섎━
- 濡쒓렇???깃났 ???ъ슜???뺣낫? `roles`瑜??곹깭 ???

## 3) Role Rules (USER / ADMIN)
- ?쇰컲 ?뚯썝媛?? `POST /members`
- ??븷? ?쒕쾭?먯꽌 ?대찓??湲곗??쇰줈 ?먮룞 遺??
- `application.yml`??`mail.address.admin`? ?숈씪???대찓?쇱씠硫?`ROLE_ADMIN`
- 洹??몃뒗 `ROLE_USER`

?뺤씤 諛⑸쾿:
- 濡쒓렇???묐떟 JSON??`roles` ?꾨뱶

沅뚰븳 UI 遺꾧린:
- `ROLE_ADMIN` ?ы븿 ??愿由ъ옄 ?꾩슜 踰꾪듉/硫붾돱 ?몄텧
- ?? ?꾩껜 寃뚯떆湲 ??젣 湲곕뒫

## 4) Page-by-Page API Mapping
### 4.1 Auth
- 濡쒓렇?? `POST /members/login`
- 濡쒓렇?꾩썐: `POST /members/logout`

### 4.2 Member
- ?뚯썝媛?? `POST /members`
- ???뺣낫 議고쉶: `GET /members`
- ?뚯썝 紐⑸줉/寃?? `GET /members/list?keyword={name|email}&page={n}&size={n}`
- ???뺣낫 ?섏젙: `PATCH /members/{member-id}`
- ?뚯썝 ?덊눜: `DELETE /members`
- ?꾨줈???낅줈?? `POST /members/uploadProfile` (multipart/form-data)

### 4.3 Board
- 寃뚯떆湲 紐⑸줉: `GET /boards`
- 寃뚯떆湲 ?곸꽭: `GET /boards/{board-id}`
- 寃뚯떆湲 ?묒꽦: `POST /boards/{free|eco|green}`
- 寃뚯떆湲 ?섏젙/??젣: `PATCH`, `DELETE /boards/{board-id}`
- 寃뚯떆湲 泥⑤??뚯씪 ??젣: `DELETE /boards/{board-id}/files/{file-id}`
- 寃뚯떆湲 醫뗭븘?? `POST /boards/{board-id}/Like`
- ??寃뚯떆湲 紐⑸줉: `GET /boards/myBoards`

### 4.4 Comment
- ?볤? ?묒꽦: `POST /comments`
- ?볤? ?④굔: `GET /comments/{comment-id}`
- ?볤? 紐⑸줉: `GET /comments?boardId={id}&page={n}&size={n}`
- ?볤? ?섏젙/??젣: `PATCH`, `DELETE /comments/{comment-id}`
- ?볤? 醫뗭븘?? `POST /comments/{comment-id}/Like`

### 4.5 Ranking
- ?먯쑀 寃뚯떆????궧: `GET /boards/rankFreeBoards`
- ?먯퐫 寃뚯떆????궧: `GET /boards/rankEcoBoards`
- 洹몃┛ 寃뚯떆????궧: `GET /boards/rankGreenBoards`
- ?덈꺼 ??궧: `GET /members/levelRanks`
- 湲곕? ??궧: `GET /members/donationRanks`

### 4.6 Other Features
- ?뚯씪 ?ㅼ슫濡쒕뱶: `GET /file/{file-id}`
- ?댁뒪 寃?? `GET /news`
- ?꾧린?붽툑 怨꾩궛湲? `POST /calculators`
- GPT 吏덈Ц: `POST /gpt/question`
- 二쇱궗??援대━湲?(1?④퀎): `POST /game/dice/roll`
- 二쇱궗???ш뎬由?(1.5?④퀎): `POST /game/dice/reroll` (Body: `[indices]`)
- ?뚮쭅肄??ㅽ뻾 (2?④퀎): `POST /game/plinko/play`

## 5) Recommended Frontend Structure
- `src/api/client.ts`: axios/fetch 怨듯넻 ?대씪?댁뼵??
- `src/api/endpoints.ts`: endpoint ?곸닔
- `src/features/auth/*`: login/logout, token store
- `src/features/member/*`
- `src/features/board/*`
- `src/features/comment/*`
- `src/features/ranking/*`

?곹깭 愿由?沅뚯옣:
- auth ?곹깭: 濡쒓렇???щ?, access token, roles, member summary
- ?쒕쾭 ?곹깭: React Query ?먮뒗 SWR 沅뚯옣

## 6) Implementation Order (Suggested)
1. 怨듯넻 API ?대씪?댁뼵??+ ?몄쬆 ?명꽣?됲꽣
2. 濡쒓렇??濡쒓렇?꾩썐 + 蹂댄샇 ?쇱슦??
3. ?뚯썝媛?????뺣낫
4. 寃뚯떆湲 紐⑸줉/?곸꽭
5. 寃뚯떆湲 ?묒꽦/?섏젙/??젣 + ?뚯씪 ?낅줈??
6. ?볤? CRUD + 醫뗭븘??
7. ??궧/?댁뒪/怨꾩궛湲?GPT 湲곕뒫
8. admin ?꾩슜 UI 遺꾧린

## 7) Error Handling Contract
湲곕낯 ?먮윭 ?묐떟 ?ㅽ궎留?
```json
{
  "status": 400,
  "code": "INVALID_INPUT_VALUE",
  "message": "Invalid input value"
}
```

Validation ?먮윭 ?묐떟 ??(`@Valid`, `BindingResult`):
```json
{
  "status": 400,
  "code": "INVALID_INPUT_VALUE",
  "message": "Invalid input value",
  "fieldErrors": [
    {
      "field": "email",
      "rejectedValue": "",
      "reason": "must not be blank"
    }
  ]
}
```

ConstraintViolation ?먮윭 ?묐떟 ??(`@RequestParam`, `@PathVariable`):
```json
{
  "status": 400,
  "code": "INVALID_INPUT_VALUE",
  "message": "Invalid input value",
  "violationErrors": [
    {
      "propertyPath": "getBoard.boardId",
      "rejectedValue": -1,
      "reason": "must be greater than 0"
    }
  ]
}
```

Frontend 泥섎━ 湲곗?:
- `400`: ???꾨뱶 ?먮윭 ?쒖떆
- `401`: 濡쒓렇??留뚮즺 泥섎━
- `403`: 沅뚰븳 ?놁쓬 ?덈궡
- `404`: 議댁옱?섏? ?딅뒗 由ъ냼???덈궡
- `500`: 怨듯넻 ?먮윭 ?좎뒪???섏씠吏

二쇱슂 ?먮윭 肄붾뱶 ?덉떆:
- `INVALID_INPUT_VALUE`
- `MISSING_REQUEST_PARAMETER`
- `MESSAGE_NOT_READABLE`
- `METHOD_ARGUMENT_TYPE_MISMATCH`
- `METHOD_NOT_ALLOWED`
- `UNSUPPORTED_MEDIA_TYPE`
- `NOT_ACCEPTABLE`
- `UNAUTHORIZED`
- `BAD_CREDENTIALS`
- `ACCESS_DENIED`
- `MEMBER_NOT_FOUND`, `BOARD_NOT_FOUND`, `COMMENT_NOT_FOUND`
- `MEMBER_EXISTS`, `DATA_INTEGRITY_VIOLATION`
- `INTERNAL_SERVER_ERROR`

## 8) Quick Test Checklist
- 濡쒓렇?????좏겙 ?ㅻ뜑 ????뺤씤
- `ROLE_ADMIN` 怨꾩젙 濡쒓렇????愿由ъ옄 UI ?몄텧 ?뺤씤
- 蹂댄샇 API ?몄텧 ???몄쬆 ?ㅻ뜑 ?ы븿 ?뺤씤
- 寃뚯떆湲/?볤? CRUD ??紐⑸줉 罹먯떆 媛깆떊 ?뺤씤
- ?뚯씪 ?낅줈???ㅼ슫濡쒕뱶 ?숈옉 ?뺤씤
- 泥⑤??뚯씪 ??젣 ??寃뚯떆湲 ?곸꽭??`uploadDto` 紐⑸줉/????대?吏 諛섏쁺 ?뺤씤

## 9) Notes
- CORS???꾩옱 ?꾩껜 ?덉슜 ?ㅼ젙(`*`) ?곹깭
- ?ㅼ젣 ?댁쁺 ?꾩뿉??origin ?쒗븳 ?꾩슂
- OAuth 濡쒓렇???ъ슜 ?쒖뿉??roles 媛믪쓣 湲곗??쇰줈 UI 遺꾧린

## 10) Authorization Policy Update (2026-02-17)
- 寃뚯떆湲 ?섏젙/??젣(`PATCH /boards/{board-id}`, `DELETE /boards/{board-id}`):
  - ?묒꽦??蹂몄씤 ?먮뒗 `ROLE_ADMIN`留?媛??
- 寃뚯떆湲 泥⑤??뚯씪 ??젣(`DELETE /boards/{board-id}/files/{file-id}`):
  - ?묒꽦??蹂몄씤 ?먮뒗 `ROLE_ADMIN`留?媛??
- ?볤? ?섏젙/??젣(`PATCH /comments/{comment-id}`, `DELETE /comments/{comment-id}`):
  - ?묒꽦??蹂몄씤 ?먮뒗 `ROLE_ADMIN`留?媛??

Frontend 沅뚯옣 泥섎━:
- ?섏젙/??젣 踰꾪듉? ?꾨옒 議곌굔?먯꽌留??몄텧
  - `currentUser.memberId === resource.member.member_id`
  - ?먮뒗 `roles`??`ROLE_ADMIN` ?ы븿
- ?쒕쾭媛 `403`??諛섑솚?섎㈃ "?섏젙/??젣 沅뚰븳???놁뒿?덈떎." 硫붿떆吏 ?쒖떆

## 10-1) Rank API Stabilization (2026-02-17)
- Board rank API???⑥씪 ?붾뱶?ъ씤?몃줈 ?듯빀:
  - `GET /boards/rankBoards?kind={FREE_BOARD|ADMIN_NOTICE|QUESTION_ANSWER}`
- Board rank ?뺣젹 湲곕낯媛?
  - `likeCount DESC`, `viewCount DESC`, `createdAt DESC`

- Member rank ?뺣젹 ?덉젙??媛쒖꽑:
  - 湲곕? ??궧(`GET /members/donationRanks`): `treeCount DESC`, `memberId DESC`
  - ?덈꺼 ??궧(`GET /members/levelRanks`): `totalExp DESC`, `level DESC`, `levelId DESC`
    - 援ы쁽 ?덉젙?? DB ?뺣젹 ?섏〈 ????쒕퉬???덉씠?댁뿉???뺣젹+?섏씠吏??섑뻾
- 紐⑹쟻:
  - ?숈젏??諛쒖깮 ???쒖꽌媛 留??붿껌留덈떎 諛붾뚮뒗 臾몄젣 諛⑹?
  - 寃뚯떆????궧 而⑦듃濡ㅻ윭瑜??⑥씪 API濡??좎???愿由?蹂듭옟??媛먯냼

## 10-2) Level Rank 500 Fix (2026-02-17)
- ?꾩긽:
  - `GET /members/levelRanks` ?몄텧 ??`500 INTERNAL_SERVER_ERROR`
- ?먯씤:
  - `LEVEL_TB.member_id`媛 ??젣???뚯썝??李몄“?섎뒗 源⑥쭊 FK ?곗씠?곌? 議댁옱??
    JPA 濡쒕뵫 ??`EntityNotFoundException` 諛쒖깮
- 議곗튂:
  - `Level.member` 留ㅽ븨??`@NotFound(action = NotFoundAction.IGNORE)` ?곸슜
  - `Level.member`瑜?`LAZY`濡??ㅼ젙??遺덊븘?뷀븳 利됱떆 濡쒕뵫 理쒖냼??
  - ?덈꺼 ??궧? ?쒕퉬???덉씠???뺣젹+?섏씠吏뺤쑝濡??덉젙???좎?
- docker compose 諛섏쁺:
  - `./gradlew clean bootJar`
  - 鍮뚮뱶 ?곗텧臾?`server/build/libs/app.jar`瑜?`C:\compose\backend\app.jar`濡?援먯껜
  - `docker restart spring-backend`
- 寃利?
  - `curl http://localhost:8080/members/levelRanks` -> `HTTP/1.1 200`

## 12) bootJar ?먮룞 諛고룷 ?뚯씪 援먯껜 (2026-02-17)
- 紐⑹쟻:
  - `bootJar` 鍮뚮뱶 ??docker compose 諛깆뿏??寃쎈줈??`app.jar`瑜??먮룞 ?앹꽦/援먯껜
- 蹂寃??뚯씪:
  - `server/build.gradle`
- ?곸슜 ?댁슜:
  - `copyBootJarToCompose` ?쒖뒪??異붽?
  - 蹂듭궗 寃쎈줈: `server/build/libs/app.jar` -> `C:/compose/backend/app.jar`
  - `bootJar.finalizedBy(copyBootJarToCompose)` ?ㅼ젙?쇰줈 鍮뚮뱶 ???먮룞 蹂듭궗
- ?ъ슜 諛⑸쾿:
  - `server` 寃쎈줈?먯꽌 `./gradlew bootJar` ?ㅽ뻾

## 11) Stats API Update (2026-02-17)
- ?듦퀎 ?붿빟 議고쉶: `GET /stats/summary`
- 諛⑸Ц??鍮꾧탳 議고쉶: `GET /stats/visitors/compare`
- 湲곌컙 異붿씠 議고쉶: `GET /stats/trend?days={1..365}`
- ?몄쬆: 遺덊븘??(`permitAll`)
- ?붿빟 ?묐떟 ?덉떆:
```json
{
  "data": {
    "total_members": 120,
    "total_boards": 430,
    "total_comments": 980,
    "today_visitors": 56,
    "active_members": 115,
    "quit_members": 5
  }
}
```

諛⑸Ц??鍮꾧탳 ?묐떟 ?덉떆:
```json
{
  "data": {
    "today_visitors": 56,
    "yesterday_visitors": 42,
    "day_over_day_change_rate": 33.33
  }
}
```

湲곌컙 異붿씠 ?묐떟 ?덉떆:
```json
{
  "data": {
    "days": 7,
    "items": [
      {
        "date": "2026-02-11",
        "new_boards": 12,
        "new_comments": 41,
        "visitors": 73
      }
    ]
  }
}
```

吏묎퀎 湲곗?(湲곕낯 ?듦퀎 湲곕뒫 ?ы븿):
- `total_members`: ?뚯썝 ?꾩껜 嫄댁닔
- `total_boards`: 寃뚯떆湲 ?꾩껜 嫄댁닔
- `total_comments`: ?볤? ?꾩껜 嫄댁닔
- `today_visitors`: Redis ?쇱옄蹂?Set 湲곕컲 怨좎쑀 諛⑸Ц????
- `active_members`: `MEMBER_ACTIVE` ?곹깭 ?뚯썝 ??
- `quit_members`: `MEMBER_QUIT` ?곹깭 ?뚯썝 ??
- `day_over_day_change_rate`: ?ㅻ뒛 諛⑸Ц???鍮??댁젣 諛⑸Ц??利앷컧瑜?%)
- `trend.items[].new_boards`: ?좎쭨蹂??좉퇋 寃뚯떆湲 ??
- `trend.items[].new_comments`: ?좎쭨蹂??좉퇋 ?볤? ??
- `trend.items[].visitors`: ?좎쭨蹂?怨좎쑀 諛⑸Ц????

諛⑸Ц???앸퀎 洹쒖튃:
- 濡쒓렇???ъ슜?? `MEMBER:{username}`
- 鍮꾨줈洹몄씤 ?ъ슜?? `ANON:{clientIp}`
- ?꾨줉???꾨찓??諛고룷 ?섍꼍 怨좊젮: `X-Forwarded-For` ?ㅻ뜑 ?곗꽑, ?놁쑝硫?`remoteAddr` ?ъ슜

?댁쁺 李멸퀬:
- ?꾩옱 `.docker compose` ?섍꼍?먯꽌 Redis(`redis:6379`)瑜??ъ슜
- ?쇱옄蹂?諛⑸Ц????`stats:visitors:yyyyMMdd`)??TTL 2?쇰줈 愿由?
- 湲곌컙 異붿씠 API??李⑦듃 ?뚮뜑留곸쓣 怨좊젮??`?ㅻ옒???좎쭨 -> 理쒖떊 ?좎쭨` ?쒖쑝濡?諛섑솚
- 鍮뚮뱶 寃利? `server`?먯꽌 `./gradlew compileJava` ?깃났(2026-02-17)
- 荑쇰━ ?뺤콉: `BoardRepository`??湲곌컙蹂?寃뚯떆湲 ??吏묎퀎 硫붿꽌??`countByCreatedAtBetween`)瑜??먮룞 ?뚯깮 荑쇰━?먯꽌 紐낆떆??JPQL(`@Query`)濡?蹂寃?2026-02-17)
- 媛?낆꽦 媛쒖꽑: `BoardRepository`??紐낆떆??JPQL??DB 荑쇰━ ?ㅽ??쇱쓽 以꾨컮轅??뺥깭濡??뺣━(2026-02-17)
- 荑쇰━ ?뺤콉 ?뺤옣: ?듦퀎 愿???섎㉧吏 ?먮룞 ?뚯깮 荑쇰━??紐낆떆??JPQL(`@Query`)濡?蹂寃?
  - `MemberRepository.countByMemberStatus`
  - `CommentRepository.countByCreatedAtBetween`
- 二쇱쓽?ы빆: `CommentRepository`??UTF-8 BOM ?댁뒋瑜??쒓굅?????ъ뺨?뚯씪?섏뿬 ?뺤긽 ?숈옉 ?뺤씤(2026-02-17)

## 15) Group Time Optimizer (Time Block Tetris)
?ㅼ닔??李몄뿬?먭? 紐⑥씪 ?? ?ㅼ젣 ?以묎탳???먮룞李??대룞 ?쒓컙??遺꾩꽍?섏뿬 媛??怨듭젙?섍퀬 理쒖쟻???쎌냽 ?μ냼瑜?異붿쿇?섎뒗 **怨좎꽦???꾩튂 理쒖쟻???붿쭊**?낅땲??

### 15.1 Key Features
- **Geocoding Engine**: ?띿뒪??二쇱냼瑜??뺣????꾨룄/寃쎈룄 醫뚰몴濡??ㅼ떆媛?蹂??
- **Fairness Scoring Algorithm**: ?⑥닚??嫄곕━媛 媛源뚯슫 怨녹씠 ?꾨땶, 李몄뿬???꾩썝??**?됯퇏 ?대룞 ?쒓컙**怨?**?쒓컙 ?몄감(Standard Deviation)**瑜?寃고빀??怨듭젙??吏???곗텧.
- **Multi-Candidate Evaluation**: 二쇱슂 嫄곗젏(Hubs)?ㅼ뿉 ????ㅼ젣 援먰넻 API ?곗씠?곕? ?꾩닔 遺꾩꽍?섏뿬 理쒖쟻吏 ?꾩텧.
- **Detailed Travel Report**: 媛?李몄뿬?먮퀎 ?덉긽 ?뚯슂 ?쒓컙怨?寃쎈줈 ?붿빟 ?곗씠???쒓났.

### 15.2 API Endpoints
| 湲곕뒫 | Method | Endpoint | Description |
| :--- | :--- | :--- | :--- |
| **理쒖쟻吏 異붿쿇** | `POST` | `/api/optimizer/optimize` | 二쇱냼 由ъ뒪?몃? ?낅젰諛쏆븘 理쒖쟻???μ냼? 由ы룷??諛섑솚 |

### 15.3 Technical Challenges
- **API Call Optimization**: N紐낆쓽 李몄뿬?먯? M媛쒖쓽 ?꾨낫吏?????湲고븯湲됱닔?곸씤 API ?몄텧??以꾩씠湲??꾪븳 2?④퀎 ?꾪꽣留??꾪궎?띿쿂.
- **Geometric Median ?곗궛**: 鍮꾩쑀?대━???됰㈃?먯꽌??嫄곕━ ??理쒖냼??濡쒖쭅 援ы쁽.
- **Exception Handling**: API ???쒗븳?대굹 二쇱냼 遺덈챸???쒖쓽 ?泥??곗궛(Euclidean Distance) 濡쒖쭅 ?ㅺ퀎.

### 14.1 Key Features
- **Fair Queueing**: Redis ZSet???쒖슜?섏뿬 1ms???ㅼ감 ?놁씠 怨듭젙???쒕쾲 蹂댁옣.
- **Real-time Status**: ???욎쓽 ?湲곗옄 ?섏? ?덉긽 ?湲??쒓컙???ㅼ떆媛?議고쉶 媛??
- **Dynamic Throughput**: 珥덈떦 ?낆옣 ?덉슜 ?몄썝???ㅼ떆媛꾩쑝濡?議곗젅 媛??
- **System Protection**: ?덇????좎?(Active Set)留??ㅼ젣 ?쒕퉬??API???묎렐 媛?ν븯?꾨줉 ?쒖뼱.

### 14.2 API Endpoints
| 湲곕뒫 | Method | Endpoint | Description |
| :--- | :--- | :--- | :--- |
| **?湲곗뿴 吏꾩엯** | `POST` | `/api/queue/join` | 以꾩꽌湲??쒖옉 諛?珥덇린 ?쒕쾲 諛쒓툒 |
| **?곹깭 議고쉶** | `GET` | `/api/queue/status` | ?꾩옱 ???쒕쾲 諛??낆옣 ?덉슜 ?щ? ?뺤씤 |
| **?쒖뒪???댁옣** | `DELETE` | `/api/queue/leave` | ?쒕퉬???댁슜 ?꾨즺 ???몄뀡 留뚮즺 泥섎━ |

### 14.3 Implementation Flow
1. ?좎???濡쒓렇????`/api/queue/join`???몄텧?섏뿬 ?湲곗뿴???깅줉?⑸땲??
2. `GET /api/queue/status`瑜?二쇨린?곸쑝濡??몄텧?섏뿬 `status`媛 `ALLOWED`媛 ???뚭퉴吏 ?湲고빀?덈떎.
3. `status`媛 `ALLOWED`媛 ?섎㈃ ?ㅼ젣 援щℓ/?덉빟 API瑜??몄텧?????덈뒗 沅뚰븳??媛吏묐땲??
4. 紐⑤뱺 ?묒뾽???앸굹硫?`/api/queue/leave`瑜??듯빐 紐낆떆?곸쑝濡??댁옣?섍굅?? ?ㅼ젙??TTL???섑빐 ?먮룞 留뚮즺?⑸땲??

### 14.4 Technical Stack
- **Backend**: Spring Boot 2.7.x
- **Infrastructure**: Redis (ZSet for Waiting, Set for Active)
- **Concurrency Control**: Distributed Lock (Redisson) 怨좊젮 媛??

### 13.1 Connection & Protocol
- **WebSocket Endpoint**: `ws://localhost:8080/ws/chat/websocket`
  - *以묒슂: ?쒕쾭??SockJS媛 ?ㅼ젙?섏뼱 ?덉쑝誘濡??쒖닔 WebSocket ?대씪?댁뼵??Postman ?? ?ъ슜 ??寃쎈줈 ?앹뿉 `/websocket`??諛섎뱶??遺숈뿬???⑸땲??*
- **Support**: SockJS ?ъ슜 沅뚯옣
- **Protocol**: STOMP
- **Headers**: ?몄쬆???꾪빐 `Authorization` ?ㅻ뜑 ?ы븿 ?꾩슂 (STOMP connect ??

### 13.2 Messaging Flow
- **援щ룆 (Subscribe)**: `/sub/chat/room/{roomId}`
  - ?뱀젙 梨꾪똿諛⑹쓽 硫붿떆吏瑜??섏떊?섍린 ?꾪빐 ?대떦 寃쎈줈瑜?援щ룆?쒕떎.
- **諛쒗뻾 (Publish)**: `/pub/chat/message`
  - 硫붿떆吏瑜?蹂대궪 ???꾨옒 JSON ?뺤떇???대떦 寃쎈줈濡??꾩넚?쒕떎.

**Message Payload (JSON)**:
```json
{
  "roomId": 1,
  "senderId": 10,
  "message": "?덈뀞?섏꽭??",
  "type": "TALK" // ENTER, TALK, LEAVE, FILE
}
```

### 13.3 Chat REST API
| 湲곕뒫 | Method | Endpoint | Description |
| :--- | :--- | :--- | :--- |
| 梨꾪똿諛??앹꽦 | `POST` | `/chat/room` | `title`, `type`, `memberIds`(Array) ?꾩넚 (蹂몄씤 ?먮룞 ?ы븿) |
| 梨꾪똿諛?紐⑸줉 | `GET` | `/chat/rooms` | ?닿? 李몄뿬 以묒씤 梨꾪똿諛?紐⑸줉 (???쎌? 硫붿떆吏 ???ы븿) |
| 諛?硫ㅻ쾭 議고쉶 | `GET` | `/chat/room/{roomId}/members` | ?뱀젙 諛⑹쓽 ?꾩껜 李몄뿬??紐⑸줉 議고쉶 |
| 諛??섍?湲?| `DELETE` | `/chat/room/{roomId}/leave` | 梨꾪똿諛??덊눜 諛??댁옣 ?뚮┝ ?꾩넚 |
| ?댁뿭 議고쉶 | `GET` | `/chat/room/{roomId}/messages` | 怨쇨굅 ????댁뿭 議고쉶 (?섏씠吏?吏?? |
| 硫ㅻ쾭 珥덈? | `POST` | `/chat/room/{roomId}/invite` | 湲곗〈 諛⑹뿉 ?덈줈??硫ㅻ쾭 異붽? (Body: `[memberId, ...]`) |
| ?뚯씪 ?꾩넚 | `POST` | `/chat/room/{roomId}/file` | 梨꾪똿 以??대?吏/?뚯씪 ?낅줈??(S3 URL 諛섑솚) |
| ?쎌쓬 泥섎━ | `PATCH` | `/chat/room/{roomId}/read` | ?대떦 諛⑹쓽 ???쎌? 硫붿떆吏 移댁슫??珥덇린??|

**梨꾪똿諛??앹꽦 ?붿껌 ?덉떆 (POST /chat/room)**:
```json
{
  "title": "?뚯뒪??梨꾪똿諛?,
  "type": "GROUP",
  "memberIds": [1, 2] 
}
```
*二쇱쓽: `memberIds`???ы븿???좎? ID媛 DB???ㅼ젣濡?議댁옱?댁빞 ?앹꽦???깃났?섎ŉ, 議댁옱?섏? ?딆쓣 寃쎌슦 ?먮윭媛 諛쒖깮?⑸땲??*

### 13.4 Message Types
- `ENTER`: 梨꾪똿諛??낆옣 (?쒖뒪??硫붿떆吏 泥섎━??
- `TALK`: ?쇰컲 ?띿뒪??硫붿떆吏
- `LEAVE`: 梨꾪똿諛??댁옣
- `FILE`: ?뚯씪/?대?吏 ?꾩넚 (message ?꾨뱶??S3 URL ?댁븘 ?꾩넚)

### 13.5 Troubleshooting (?먮윭 ?닿껐)
1. **400 Bad Request (WebSocket ?곌껐 ?ㅽ뙣)**:
   - 二쇱냼 ?앹뿉 `/websocket`??遺숈뿀?붿? ?뺤씤?섏꽭?? (?? `ws://localhost:8080/ws/chat/websocket`)
   - STOMP ?꾨줈?좎퐳 ?ㅼ젙???섏뼱 ?덈뒗吏 ?뺤씤?섏꽭??
2. **500 INTERNAL_SERVER_ERROR (梨꾪똿諛??앹꽦 ?ㅽ뙣)**:
   - ?붿껌 蹂몃Ц??`memberIds`媛 ?좏슚?쒖? ?뺤씤?섏꽭?? (`GET /members/{id}`濡??뺤씤 媛??
   - ?쒕쾭 ?섍꼍??Redis(?ы듃 6379)媛 ?뺤긽 ?ㅽ뻾 以묒씤吏 ?뺤씤?섏꽭??
3. **403 Forbidden**:
   - WebSocket ?곌껐 ??`Authorization` ?ㅻ뜑(Bearer ?좏겙)媛 ?щ컮瑜몄? ?뺤씤?섏꽭??

### 13.6 Frontend Tip
- **SockJS + StompJS** ?쇱씠釉뚮윭由??ъ슜 沅뚯옣.
- 梨꾪똿諛?吏꾩엯 ??`PATCH /chat/room/{roomId}/read`瑜??몄텧?섏뿬 ???쎌쓬 移댁슫?몃? 珥덇린?뷀븷 寃?
- ?덈줈??硫붿떆吏 ?섏떊 ??由ъ뒪?몄쓽 `lastMessage`瑜?媛깆떊?섍퀬 蹂몄씤???대떦 諛⑹뿉 ?녿떎硫??좎뒪???뚮┝ 泥섎━瑜?沅뚯옣.

## 0-10) Admin Anomaly UI Link (2026-02-21)
- Front route (ROLE_ADMIN): /app/admin/anomalies
- Backend API used: GET /stats/anomalies?limit={1..200}
- Purpose: 愿由ъ옄 ?붾㈃?먯꽌 ?댁긽?됰룞 ?먯? ?대깽?몃? 議고쉶/?덈줈怨좎묠

## 0-11) Verification Log (2026-02-21)
- Backend compile: `server`?먯꽌 `./gradlew.bat compileJava` ?깃났
- Frontend build: `C:/compose/minio-data/client/api-client-ui`?먯꽌 `npm run build` ?깃났 (湲곗〈 `src/pages/Mypage.jsx` JSX 寃쎄퀬 1嫄??좎?)




## 0-12) Admin Dashboard Composition (2026-02-21)
- Front route (ROLE_ADMIN): /app/admin/anomalies
- APIs combined in one screen: GET /stats/summary, GET /stats/anomalies?limit={1..200}
- Purpose: ?댁쁺 ?듦퀎? ?댁긽?먯? ?대깽?몃? ???붾㈃?먯꽌 紐⑤땲?곕쭅

## 0-13) Admin Anomaly Console Backend (2026-02-21)
- New admin endpoints (ROLE_ADMIN):
  - `GET /admin/anomalies/incidents`
  - `GET /admin/anomalies/incidents/{incident-id}`
  - `PATCH /admin/anomalies/incidents/{incident-id}`
  - `POST /admin/anomalies/incidents/{incident-id}/actions`
  - `GET /admin/anomalies/kpi?days={1..365}`
  - `GET /admin/anomalies/rules`
  - `PUT /admin/anomalies/rules`
  - `GET /admin/anomalies/report?days={1..365}`
- Security update:
  - `/admin/**` -> `ROLE_ADMIN`
  - `GET /stats/anomalies` -> `ROLE_ADMIN`
- Queue action integration:
  - `BLOCK_QUEUE_USER` ?곸슜 ??Redis `queue:block:user:{actorId}` TTL濡?利됱떆 李⑤떒
  - Queue join/status/allowEntry?먯꽌 李⑤떒 ?ㅻ? ?뺤씤
- Rule-driven detection:
  - `ANOMALY_RULE_TB` 洹쒖튃?쇰줈 metric蹂?hard limit / z-score threshold ?숈쟻 ?곸슜
- Persistent incident inbox:
  - ?먯? ?대깽?몃? Redis ?ㅼ떆媛??대깽?몄? 蹂꾧컻濡?Oracle ?ш굔???뚯씠釉붿뿉 ?곸냽??
- Flyway:
  - `server/src/main/resources/db/migration/V2__admin_anomaly_console.sql`
  - tables: `ANOMALY_INCIDENT_TB`, `ANOMALY_ACTION_LOG_TB`, `ANOMALY_RULE_TB`
  - sequences: `ANOMALY_INCIDENT_SEQ`, `ANOMALY_ACTION_LOG_SEQ`, `ANOMALY_RULE_SEQ`
- Verification:
  - `server` -> `./gradlew.bat compileJava` ?깃났
  - `C:/compose/minio-data/client/api-client-ui` -> `npm run build` ?깃났

## 0-21) Sanction Login UX Update (2026-02-23)
- Login lock response update:
  - When a sanctioned account tries to log in, API returns `423 ACCOUNT_LOCKED` with `sanction_info` (reason, starts_at, ends_at).
  - Username/password login uses `LockedException` path.
  - OAuth success handler now returns the same lock response shape.
- Release request API:
  - `POST /sanctions/release-request` (permitAll)
  - Body: `email`, `request_reason` (optional)
  - Behavior: creates admin notification `MEMBER_SANCTION_RELEASE_REQUESTED` when active sanction exists.
- Frontend login UX:
  - Shows lock popup when `ACCOUNT_LOCKED` response is received.
  - Popup includes reason/start/end and release-request action.
- Verification:
  - `server`: `./gradlew.bat compileJava` success
  - `client`: `npm run build` success

## 0-22) Admin Release Request Inbox (2026-02-23)
- Admin sanction API update:
  - `GET /admin/sanctions/release-requests?page={1..}&size={1..200}`
  - Returns unread release requests (`MEMBER_SANCTION_RELEASE_REQUESTED`) for direct admin handling.
- Payload enrichment:
  - `POST /sanctions/release-request` now stores `sanctionReason` and `requestReason` in notification `payload_json`.
- Admin UI behavior:
  - `/app/admin/anomalies` sanction card shows a dedicated `Pending Release Requests` inbox.
  - Each request provides `Release Now` (unban) and `Mark Read` actions with immediate refresh.
- Verification:
  - `server`: `./gradlew.bat compileJava` success
  - `client`: `npm run build` success

## 0-23) Sanction UX Hardening (2026-02-23)
- Duplicate ban prevention:
  - Backend now blocks sanction creation when target member already has an active sanction.
  - Error code: `ACTIVE_SANCTION_EXISTS` (409).
- Active ban list de-duplication:
  - `GET /admin/sanctions?status=ACTIVE` now returns only currently active sanctions.
  - Multiple active records for same member are collapsed to the latest one.
- Admin release UX:
  - `/app/admin/anomalies` sanction release uses a modal (reason required) instead of prompt.
  - Active sanctions include both `X` icon and `Release` action, and removed from active list immediately after release.
  - Release request inbox actions also open the same release modal.
- Verification:
  - `server`: `./gradlew.bat compileJava` success
  - `server`: `./gradlew.bat test --tests "community.admin.role.AdminRoleSecuritySmokeTest"` success
  - `client`: `npm run build` success

## 0-24) Release Request Parsing Fallbacks (2026-02-23)
- Frontend release-request rendering hardened for mixed payload formats:
  - Supports both camelCase and snake_case fields from API.
  - Falls back to parsing legacy notification `message` text for `sanctionId/member/requestReason`.
- Admin release actions:
  - `Release Now` and `Mark Read` now validate ids before request.
  - Active sanctions list also supports snake_case keys for stable rendering and release.
- Verification:
  - `client`: `npm run build` success

## 0-25) Moderation Hidden Payload Type Fix (2026-02-23)
- Admin moderation hide/show API expects boolean `hidden_yn`.
- Frontend was sending `"Y"` / `"N"` which caused `MESSAGE_NOT_READABLE` (400).
- Updated moderation actions to send boolean `hidden_yn: true|false` for both boards and comments.
- Verification:
  - `client`: `npm run build` success

## 0-26) Admin Notification Mark-Read Fix (2026-02-23)
- Fixed per-item `Mark as read` behavior in admin notifications.
- Request payload now uses boolean `read_yn: true` (was invalid string).
- Per-item read now removes the item from UI list immediately and updates unread counters.
- Notification id parsing supports both camelCase/snake_case fields.
- Verification:
  - `client`: `npm run build` success

## 0-27) Admin Operations Encoding Recovery (2026-02-23)
- Recovered broken mojibake text in `AdminOperations` page.
- Updated labels, placeholders, toasts, and section titles to readable ASCII text.
- No API contract changes; UI text-only recovery.
- Verification:
  - `client`: `npm run build` success

## 0-28) Member 360 Keyword Candidate Search (2026-02-23)
- Added real-time member candidate search in `Admin Operations > Member 360 Detail`.
- Typing name/email now fetches candidate list (debounced).
- Selecting a candidate auto-fills member ID and immediately loads member 360 detail.
- Existing direct member-ID lookup remains available.
- Verification:
  - `client`: `npm run build` success

## 0-29) Bulk Moderation Search-Select UX (2026-02-23)
- Reworked Admin Operations `Bulk Moderation` from manual ID input to search-select workflow.
- Added moderation candidate list loading (`BOARD` / `COMMENT`) with:
  - keyword filter (`id/title/content/writer`)
  - status filter (`All/Visible/Hidden`)
  - multi-select checkboxes
  - `Select Filtered` and `Clear Selected` actions
- Batch execution now uses selected IDs directly.
- Verification:
  - `client`: `npm run build` success

## 0-30) Bulk Moderation Action Buttons Split (2026-02-23)
- Replaced single `Run` flow with two explicit actions:
  - `Hide Selected`
  - `Recover Selected`
- Admin can now execute batch hide/show directly without switching an action selector.
- Verification:
  - `client`: `npm run build` success

## 0-31) Home Banner Slider + Admin Banner Management (2026-02-23)
- Backend banner domain added:
  - Public endpoint: `GET /banners?placement=HOME_HERO&target=GUEST|USER|ADMIN&limit=1..30`
  - Admin endpoints:
    - `GET /admin/banners`
    - `POST /admin/banners`
    - `PATCH /admin/banners/{banner-id}`
    - `PATCH /admin/banners/{banner-id}/active`
    - `DELETE /admin/banners/{banner-id}`
- Banner model supports:
  - `banner_type` (`NOTICE` / `AD`)
  - `placement` (`HOME_HERO`)
  - `title`, `description`, `image_url`, `link_url`, `cta_text`
  - `priority`, `start_at`, `end_at`, `target_audience`, `active_yn`
- Flyway migration:
  - `server/src/main/resources/db/migration/V7__admin_banner_management.sql`
  - table: `ADMIN_BANNER_TB`, sequence: `ADMIN_BANNER_SEQ`
- Frontend updates:
  - Home hero area now consumes `/banners` and displays auto-sliding banners with dots/arrows and CTA link.
  - Admin Operations includes `Banner Management` UI for create/update/activate/deactivate/delete.
- Verification:
  - `server`: `./gradlew.bat compileJava` success
  - `server`: `./gradlew.bat test --tests "community.admin.role.AdminRoleSecuritySmokeTest"` success
  - `client`: `npm run build` success

## 0-32) Banner Impression/Click Event Logging (2026-02-23)
- Added public banner event endpoint:
  - `POST /banners/events`
  - Body: `banner_id`, `event_type` (`IMPRESSION` / `CLICK`), `placement`
- Added event storage:
  - table: `ADMIN_BANNER_EVENT_TB`
  - sequence: `ADMIN_BANNER_EVENT_SEQ`
  - migration: `V8__admin_banner_event_log.sql`
- Home behavior:
  - sends one impression per banner id per page load
  - sends click event when CTA is clicked
- Verification:
  - `server`: `./gradlew.bat compileJava` success
  - `server`: `./gradlew.bat test --tests "community.admin.role.AdminRoleSecuritySmokeTest"` success
  - `client`: `npm run build` success

## 0-33) AdSense-Ready Banner Extension + List Selection Edit (2026-02-23)
- Banner model extended for ad rendering integration:
  - `render_mode` (`CONTENT` / `ADSENSE`)
  - `ad_provider` (e.g. `ADSENSE`)
  - `adsense_client`, `adsense_slot`
- Flyway:
  - `V9__admin_banner_adsense_columns.sql`
- Home banner rendering:
  - Supports `ADSENSE` mode banner block with `ins.adsbygoogle` attributes from banner data.
  - Keeps normal content-style banners for `CONTENT` mode.
- Admin banner management UX:
  - Banner list cards are directly selectable for edit (click row to load into form).
  - Existing edit/delete actions remain available.
  - Banner list now shows render/ad provider/client/slot summary.
- Verification:
  - `server`: `./gradlew.bat compileJava` success
  - `server`: `./gradlew.bat test --tests "community.admin.role.AdminRoleSecuritySmokeTest"` success
  - `client`: `npm run build` success

## 0-34) AdSense Consent + ads.txt Readiness (2026-02-23)
- Home AdSense runtime behavior refined:
  - Ads script is loaded only when an `ADSENSE` banner exists and a client id is available.
  - `requestNonPersonalizedAds` is synchronized from saved consent (`personalized` / `non_personalized`).
  - Prevents premature ad request push before script initialization.
- Public ads declaration file added:
  - `client/public/ads.txt`
  - Includes placeholder publisher id template for production replacement.
- Verification:
  - `server`: `./gradlew.bat compileJava` success
  - `server`: `./gradlew.bat test --tests "community.admin.role.AdminRoleSecuritySmokeTest"` success
  - `client`: `npm run build` success

## 0-35) Level System Upgrade (2026-02-23)
- XP ledger and anti-abuse:
  - Added `LEVEL_XP_LEDGER_TB` with Flyway `V10__level_experience_ledger.sql`.
  - Activity rewards are now persisted as event logs (board/comment/admin-adjust).
  - Rapid repeated same-type events receive automatic penalty to reduce abuse.
- Level progression model:
  - Level is now recomputed from cumulative XP ledger (with legacy board/comment fallback).
  - Auto legacy sync creates ledger entries when legacy counters are ahead, preventing empty XP history.
  - Added richer level payload fields: `current_exp`, `next_level_exp`, `remaining_exp`, `progress_percent`, `reward_tier`, `badge_code`.
- API extension:
  - `GET /members/level`
  - `GET /members/level/history?page=&size=`
  - `PATCH /admin/members/{member-id}/level-exp` (admin manual adjustment)
- Client mypage:
  - Added XP history panel using `/members/level/history`.
- Verification:
  - `server`: `./gradlew.bat compileJava` success
  - `server`: `./gradlew.bat test` success
  - `client`: `npm run build` success

## 0-18) Register Phone Auto-Format UX Fix (2026-02-23)
- ?뚯썝媛???붾㈃(`Register.jsx`) ?꾪솕踰덊샇 ?낅젰 UX 媛쒖꽑:
  - ?レ옄 ?낅젰 ???먮룞?쇰줈 ?섏씠??`010-1234-5678`) ?щ㎎ ?곸슜
  - ?レ옄 ??臾몄옄???쒓굅?섍퀬 理쒕? 11?먮━源뚯?留??덉슜
- ?덉젙??蹂댁젙:
  - `Register.jsx` ?좏슚??硫붿떆吏 臾몄옄???곗샂??源⑥쭚 1嫄?蹂듦뎄
- 寃利?
  - ?꾨줎??`api-client-ui`?먯꽌 `npm run build` ?깃났

## 0-19) OAuth Redirect URI Mismatch Hardening (2026-02-23)
- `redirect_uri_mismatch` ??묒쓣 ?꾪빐 Google OAuth ?깅줉 ?ㅼ젙 蹂닿컯:
  - `spring.security.oauth2.client.registration.google.redirect-uri` 異붽?
  - 媛? `${GOOGLE_REDIRECT_URI:{baseUrl}/login/oauth2/code/{registrationId}}`
- ?꾨줉???곕꼸 ?섍꼍?먯꽌 ?꾨찓???몄떇 媛뺥솕瑜??꾪빐:
  - `server.forward-headers-strategy: framework` 異붽?
- 寃利?
  - `server`?먯꽌 `./gradlew.bat compileJava` ?깃났

## 0-20) Comment Encoding Recovery (2026-02-23)
- ?몄퐫??源⑥쭚?쇰줈 蹂댁씠??二쇱꽍 臾멸뎄瑜?蹂듦뎄 (濡쒖쭅/?ㅼ젙 媛?蹂寃??놁쓬)
- ?섏젙 ?뚯씪:
  - `server/src/main/java/community/auth/oauth2/Oauth2MemberSuccessHandler.java`
  - `server/src/main/resources/application.yml`
  - `C:/compose/minio-data/client/api-client-ui/src/pages/Register.jsx`

## 0-21) 502 Bad Gateway Recovery (2026-02-23)
- 利앹긽: Cloudflare 502 (Browser/Cloudflare ?뺤긽, Host ?ㅻ쪟)
- ?먯씤:
  - `spring-backend` 而⑦뀒?대꼫 ?ъ떆??諛섎났
  - ?고???`application.yml` ?뚯떛 ?ㅽ뙣 (`special characters are not allowed`)
  - ?쇰? ?뚯씪 BOM/?몄퐫???ㅼ뿼?쇰줈 鍮뚮뱶 諛??ㅼ젙 ?뚯떛 遺덉븞??
- 議곗튂:
  - `Oauth2MemberSuccessHandler.java`, `application.yml` BOM ?쒓굅(UTF-8 without BOM)
  - 諛깆뿏??`clean bootJar` ?щ퉴????`C:/compose/backend/app.jar` ?щ같??
  - `spring-backend`, `nginx` ?ъ떆??
- 寃利?
  - `docker ps`?먯꽌 `spring-backend` ?뺤긽 `Up`
  - `http://localhost:8080/swagger-ui/index.html` -> `200`
  - `http://localhost/api/oauth2/authorization/google` -> `302`
  - `https://ctfmon.shop/api/oauth2/authorization/google` -> `302`

## 0-22) Google OAuth Auto-Provision & Link Fix (2026-02-23)
- 紐⑺몴:
  - Google 怨꾩젙 ?좏깮 ??利됱떆 濡쒓렇??
  - 湲곗〈 ?곌껐 怨꾩젙???놁쑝硫??먮룞 ?뚯썝 ?앹꽦 + 怨꾩젙 ?곌껐 泥섎━
- 諛깆뿏??蹂寃?
  - `CustomOauth2UserService`
    - 湲곗〈 ?뚯썝?쇰줈 OAuth 濡쒓렇????`google=true` ?먮룞 蹂댁젙(`ensureGoogleLinked`)
  - `Oauth2MemberSuccessHandler`
    - ?깃났 ?몃뱾?ъ뿉???뚯썝 議고쉶 ?ㅽ뙣 ??OAuth ?ъ슜???먮룞 ?앹꽦(`createOauthMember`)
    - ?대쫫 ?꾨씫 ???대찓??prefix 湲곕컲 湲곕낯 ?대쫫 ?앹꽦
- 寃利?
  - `server`?먯꽌 `./gradlew.bat compileJava` ?깃났
  - `server`?먯꽌 `./gradlew.bat clean bootJar` ?깃났
  - ?댁쁺 而⑦뀒?대꼫 ?щ컲????`GET /api/oauth2/authorization/google` -> `302`
  - `redirect_uri=https://ctfmon.shop/login/oauth2/code/google` ?뺤씤

## 0-23) Login 500 Recovery (AuthDto Class Loading) (2026-02-23)
- 利앹긽:
  - `POST /members/login` ?몄텧 ??500 諛쒖깮
  - backend 濡쒓렇: `ClassNotFoundException: community.auth.dto.AuthDto$Login`
- ?먯씤:
  - `JwtAuthenticationFilter`??DTO 吏곸젒 ??쭅?ы솕 寃쎈줈?먯꽌 ?대옒??濡쒕뵫 遺덉븞??諛쒖깮
- 議곗튂:
  - `JwtAuthenticationFilter.attemptAuthentication`瑜?DTO ?????쭅?ы솕?먯꽌 Map 湲곕컲 ?뚯떛?쇰줈 蹂寃?
  - ?뚯씪 BOM/源⑥쭊 二쇱꽍 ?뺣━ 諛??щ퉴???щ같??
- 寃利?
  - backend ?ш린???댄썑 釉뚮씪?곗? 濡쒓렇???붿껌 `POST /api/members/login` 200 ?뺤씤
  - OAuth 吏꾩엯/肄쒕갚 寃쎈줈 ?뺤긽 ?좎?

## 0-25) OAuth2 Redirect Loop Hardening (2026-02-23)
- 利앹긽:
  - Google 怨꾩젙 ?좏깮 ??`/login` ?붾㈃?쇰줈留?蹂듦??섎뒗 媛꾪뿉??猷⑦봽 諛쒖깮
- ?먯씤 ?꾨낫/由ъ뒪??
  - OAuth ?깃났 由щ떎?대젆??URL??`X-Forwarded-*` ?ㅻ뜑 湲곕컲 ?덈?寃쎈줈濡?議고빀???? ?꾨줉???곕꼸 ?ㅻ뜑 議고빀???곕씪 寃쎈줈 怨꾩궛???붾뱾由????덉쓬
- 議곗튂:
  - `Oauth2MemberSuccessHandler.memberCreateURI(...)`瑜?same-origin ?곷?寃쎈줈(`/login?...`)濡?怨좎젙
  - OAuth ?깃났 ???ㅼ젣 由щ떎?대젆??寃쎈줈瑜?濡쒓렇濡??④린?꾨줉 `log.info(...)` 異붽?
- 寃利?
  - `server`?먯꽌 `./gradlew.bat compileJava` ?깃났

## 0-26) Signup Password Validation Fix (2026-02-23)
- 利앹긽:
  - `/api/members` ?뚯썝媛?????좏슚??蹂댁씠??鍮꾨?踰덊샇媛 `INVALID_INPUT_VALUE`濡?400 諛섑솚
- ?먯씤:
  - `MemberDto.Post.password` ?뺢퇋?앹씠 紐⑦샇??臾몄옄???뺤쓽瑜??ъ슜???낅젰???곕씪 遺덊븘?뷀븯寃?寃利??ㅽ뙣 媛??
- 議곗튂:
  - 鍮꾨?踰덊샇 ?⑦꽩??紐낇솗???뺢퇋?앹쑝濡?援먯껜: `^[a-zA-Z0-9!@#\$%\^&*()_+\-=]{8,30}$`
  - 媛???섏젙 DTO??臾몄옄??硫붿떆吏 源⑥쭚(?ル뒗 ?곗샂???꾨씫 ?ы븿) 而댄뙆??媛???곹깭濡?蹂듦뎄
- 寃利?
  - `server`?먯꽌 `./gradlew.bat compileJava` ?깃났
  - 濡쒖뺄 API 寃利? `POST http://localhost/api/members` with `qjfRnfdhthfl12!` -> `201 Created`

## 0-27) Signup Email Duplicate Check + Stability Guard (2026-02-23)
- ?뚯썝媛???대찓??以묐났?뺤씤 API 異붽?:
  - `GET /members/check-email?email={email}`
  - ?묐떟: `data.email`, `data.available`, `data.duplicated`
- ?꾨줎???뚯썝媛???붾㈃ 媛쒖꽑:
  - ?대찓???낅젰 ??`CHECK` 踰꾪듉 異붽?
  - 以묐났?뺤씤 ?깃났 ?꾩뿉留?媛???쒖텧 媛??
  - ?대찓?쇱쓣 蹂寃쏀븯硫??뺤씤 ?곹깭 ?먮룞 珥덇린??
- ?덉젙??蹂닿컯:
  - `VisitorTrackingFilter`?먯꽌 Redis ?대옒??濡쒕뵫 ?ㅻ쪟(`NoClassDefFoundError`)媛 諛쒖깮?대룄 ?붿껌??500?쇰줈 以묐떒?섏? ?딅룄濡??덉쇅 踰붿쐞瑜?`Throwable`濡??뺤옣
- 寃利?
  - `server` `./gradlew.bat compileJava` ?깃났
  - `server` `./gradlew.bat bootJar` ?깃났
  - `GET http://localhost:8080/members/check-email?email=qa_check@example.com` -> 200
  - `GET http://localhost/api/members/check-email?email=qa_check@example.com` -> 200

## 0-36) Profile Image Proxy Rendering Fix (2026-02-23)
- 利앹긽:
  - ?쒕쾭/?꾨찓???섍꼍?먯꽌 ?꾨줈???대?吏媛 ?뺤긽 ?대?吏媛 ?꾨땲???뚯씪 ?꾩씠肄??뺥깭濡?蹂댁씠??耳?댁뒪 諛쒖깮
- ?먯씤:
  - ?꾨줈??URL??MinIO direct URL濡???λ릺???꾨줉???꾨찓???섍꼍?먯꽌 ?뚮뜑留??쇨??깆씠 源⑥쭏 ???덉쓬
  - ?쇰? 湲곗〈 ?ㅻ툕?앺듃??硫뷀??곗씠??content-type ?꾨씫 ??釉뚮씪?곗?媛 ?대?吏濡??댁꽍?섏? 紐삵븷 ???덉쓬
- 議곗튂:
  - `S3Service.userProfile` ?낅줈???ㅻ? `profile/{uuid}.{ext}`濡?蹂寃?
  - ?꾨줈???대?吏 ???URL??direct URL?먯꽌 `/api/image/view?path=...` same-origin proxy URL濡??꾪솚
  - ?꾨줈???낅줈?????대?吏 MIME ??낅쭔 ?덉슜 (`image/*`), 鍮꾩씠誘몄???`INVALID_INPUT_VALUE`
  - `MemberMapper`?먯꽌 湲곗〈 ?덈? URL(`http/https`) ?꾨줈??媛믪쓣 ?묐떟 ??proxy URL濡??뺢퇋??
  - `ImageController`?먯꽌 content-type ?꾨씫 ???뺤옣??湲곕컲 ?대?吏 MIME 異붾줎 fallback 異붽?
- 寃利?
  - `server`: `./gradlew.bat compileJava` ?깃났

## 0-37) Frontend Profile Image URL Normalization (2026-02-23)
- 紐⑹쟻:
  - ?꾨줈???대?吏媛 ?섍꼍蹂꾨줈 direct URL/minio URL ?뺥깭媛 ?욎뿬???붾㈃?먯꽌 ?덉젙?곸쑝濡??뚮뜑?섎룄濡??듭씪
- 議곗튂:
  - `api-client-ui/src/utils/profileImage.js` 異붽?
  - `normalizeProfileImageUrl(...)` ?좏떥濡??꾨옒 ?붾㈃???꾨줈???대?吏 src ?뺢퇋??
    - `src/components/Comments.jsx`
    - `src/pages/Mypage.jsx`
    - `src/pages/MypageEdit.jsx`
    - `src/pages/Ranks.jsx`
  - `/api/image/view?path=...` ?뺥깭??洹몃?濡??ъ슜?섍퀬, legacy ?덈? URL? proxy 寃쎈줈濡?蹂??
- 寃利?
  - `client/api-client-ui`: `npm run build` ?깃났

## 0-38) Blue-Green Semi-Auto Deploy Bootstrap (2026-02-24)
- ?곸슜 寃쎈줈(?댁쁺 ?몄뒪??:
  - `C:/compose/docker-compose.yml`
  - `C:/compose/nginx/nginx.conf`
  - `C:/compose/nginx/backend-upstream.inc`
  - `C:/compose/deploy/deploy.ps1`
  - `C:/compose/deploy/active-color.txt`
- 諛섏쁺 ?댁슜:
  - backend ?⑥씪 ?쒕퉬?ㅼ뿉??`spring-backend-blue` / `spring-backend-green` 2?щ’ 援ъ“濡??꾪솚
  - nginx upstream include(`backend-upstream.inc`)濡?active ?щ’ ?쇱슦??遺꾨━
  - `deploy.ps1`濡?inactive ?щ’ 諛고룷 -> readiness ?뺤씤 -> nginx switch/reload ?먮룞??
  - readiness 湲곕낯 寃쎈줈瑜?`/swagger-ui/index.html`濡??ㅼ젙 (`/actuator/health` 誘몃끂異??섍꼍 ???
- 珥덇린 寃利?
  - `docker compose -f C:/compose/docker-compose.yml config` ?깃났
  - `docker compose up -d backend-blue backend-green nginx` 湲곕룞 ?깃났
  - `http://localhost/api/swagger-ui/index.html` -> `200`
  - `powershell -ExecutionPolicy Bypass -File C:/compose/deploy/deploy.ps1 -JarPath C:/compose/backend/blue/app.jar` ?꾪솚 ?깃났
  - `powershell -ExecutionPolicy Bypass -File C:/compose/deploy/deploy.ps1 -JarPath C:/compose/backend/green/app.jar` ??쟾???깃났

## 0-39) Frontend Static Serving Migration (2026-02-24)
- ?곸슜 紐⑹쟻:
  - ?댁쁺 ?섍꼍?먯꽌 Vite dev ?쒕쾭瑜??쒓굅?섍퀬 Nginx ?뺤쟻 ?쒕튃?쇰줈 ?꾪솚??硫붾え由??덉젙??媛쒖꽑
- 諛섏쁺 ?뚯씪(?댁쁺 ?몄뒪??:
  - `C:/compose/docker-compose.yml`
  - `C:/compose/nginx/nginx.conf`
  - 諛깆뾽:
    - `C:/compose/docker-compose.yml.bak-static-20260224-035544`
    - `C:/compose/nginx/nginx.conf.bak-static-20260224-035544`
- 諛섏쁺 ?댁슜:
  - `nodeapp(vite-client)` ?쒕퉬???쒓굅
  - Nginx??`./minio-data/client/api-client-ui/dist:/usr/share/nginx/html:ro` 留덉슫??異붽?
  - `/` 寃쎈줈瑜?`try_files $uri /index.html;` 湲곕컲 SPA ?뺤쟻 ?쒕튃?쇰줈 蹂寃?
  - `/assets/` 罹먯떆 ?ㅻ뜑 異붽?
  - `docker compose ... up -d nginx --remove-orphans` ?ㅽ뻾?쇰줈 湲곗〈 `vite-client`, `spring-backend` orphan ?뺣━
- 寃利?
  - `npm run build` ?깃났 (`C:/compose/minio-data/client/api-client-ui`)
  - `docker exec nginx nginx -t` ?깃났
  - `GET http://localhost/` -> `200`
  - `GET http://localhost/api/swagger-ui/index.html` -> `200`
  - 硫붾え由?痢≪젙(?꾪솚 ??:
    - `nginx` ~ `3.77MiB`
    - `spring-backend-blue` ~ `464MiB`
    - `spring-backend-green` ~ `574.8MiB`
    - `oracle` ~ `1.033GiB`

## 0-40) Frontend Build OutDir Relocation (2026-02-24)
- ?붿껌 諛섏쁺:
  - ?꾨줎??鍮뚮뱶 ?곗텧臾?寃쎈줈瑜?`C:/compose/minio-data/client` 湲곗??쇰줈 怨좎젙
- 蹂寃??댁슜:
  - `C:/compose/minio-data/client/api-client-ui/vite.config.js`
    - `build.outDir: \"C:/compose/minio-data/client/dist\"`
    - `build.emptyOutDir: true`
  - `C:/compose/docker-compose.yml`
    - nginx ?뺤쟻 留덉슫??寃쎈줈瑜?`./minio-data/client/dist:/usr/share/nginx/html:ro`濡??숆린??
- 寃利?
  - `npm run build` ?깃났 (異쒕젰: `C:/compose/minio-data/client/dist`)
  - `GET http://localhost/` -> `200`

## 0-41) Current Ops Environment Summary (2026-02-24)
- 諛고룷/?고???援ъ“ ?붿빟:
  - 諛깆뿏?? blue/green (`spring-backend-blue`, `spring-backend-green`)
  - ?꾨줎?? Nginx ?뺤쟻 ?쒕튃 (`C:/compose/minio-data/client/dist`)
  - ?ㅼ??ㅽ듃?덉씠?? `C:/compose/docker-compose.yml`
- ?꾩옱 ?듭떖 ?뚯씪:
  - `C:/compose/deploy/deploy.ps1`
  - `C:/compose/deploy/active-color.txt`
  - `C:/compose/nginx/nginx.conf`
  - `C:/compose/nginx/backend-upstream.inc`
  - `C:/compose/minio-data/client/api-client-ui/vite.config.js`
- ?댁쁺 紐낅졊(諛깆뿏??:
  - 鍮뚮뱶: `server`?먯꽌 `./gradlew.bat clean bootJar`
  - 諛고룷 ?꾪솚: `powershell -ExecutionPolicy Bypass -File C:/compose/deploy/deploy.ps1`
  - ?뱀젙 JAR 吏?? `powershell -ExecutionPolicy Bypass -File C:/compose/deploy/deploy.ps1 -JarPath "C:/Users/honeybadger/Desktop/CommunityServer/server/build/libs/app.jar"`
- ?댁쁺 紐낅졊(?꾨줎??:
  - 鍮뚮뱶: `C:/compose/minio-data/client/api-client-ui`?먯꽌 `npm run build`
  - 異쒕젰 寃쎈줈: `C:/compose/minio-data/client/dist`
  - nginx ?ъ쟻???꾩슂 ??: `docker compose -f C:/compose/docker-compose.yml up -d nginx`
- ?먭? ?ъ씤??
  - ?꾨줎?? `GET http://localhost/` -> `200`
  - API: `GET http://localhost/api/swagger-ui/index.html` -> `200`

## 0-42) Frontend Source Path & Build Command Note (2026-02-23)
- ?꾩옱 ?꾨줎???뚯뒪 寃쎈줈(濡쒖뺄 ?묒뾽 湲곗?):
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client`
- ?대씪?댁뼵??鍮뚮뱶??`npm run build`瑜?湲곗??쇰줈 ?좎??쒕떎.
- docker compose ?고????뺤쟻 ?쒕튃 寃쎈줈??湲곗〈?濡?`C:/compose/minio-data/client/dist`瑜??ъ슜?쒕떎.
- ?댁쁺 諛섏쁺 ??泥댄겕:
  - ?뚯뒪 蹂寃???`C:/Users/honeybadger/Desktop/ctfmon_project/client`?먯꽌 `npm run build`
  - ?꾩슂 ??`docker compose -f C:/compose/docker-compose.yml up -d nginx`濡??뺤쟻 ?뚯씪 ?щ컲??

## 0-43) Image Upload 500 Fix (2026-02-24)
- ?댁뒋:
  - 寃뚯떆湲 蹂몃Ц ?대?吏(`/image/upload`)? 梨꾪똿 ?대?吏(`/chat/room/{roomId}/file`) ?낅줈?쒓? 怨듯넻?쇰줈 500 諛쒖깮
  - 怨듯넻 ?먯씤: `AWSConfig`?먯꽌 MinIO endpoint媛 `http://host.docker.internal:9000`?쇰줈 ?섎뱶肄붾뵫?섏뼱 ?ㅽ뻾 ?섍꼍怨?遺덉씪移???S3 PutObject ?덉쇅 諛쒖깮
- 蹂寃??뚯씪:
  - `server/src/main/java/community/config/AWSConfig.java`
  - `server/src/main/resources/application.yml`
- 蹂寃??댁슜:
  - MinIO endpoint ?섎뱶肄붾뵫 ?쒓굅
  - `cloud.aws.s3.endpoint` ?ㅼ젙媛?二쇱엯?쇰줈 ?섍꼍 遺꾨━
  - 湲곕낯媛? `${S3_ENDPOINT:http://${MINIO_HOST:minio}:9000}`
- ?댁쁺 硫붾え:
  - 濡쒖뺄?먯꽌 ?쒕쾭瑜?吏곸젒 ?ㅽ뻾???뚮뒗 ?꾩슂 ??`S3_ENDPOINT=http://localhost:9000`濡??ㅻ쾭?쇱씠??
  - docker compose ?섍꼍? 湲곕낯媛?`minio`) 洹몃?濡??ъ슜 媛??
- 寃利?
  - `cd server && .\gradlew.bat compileJava` ?깃났

## 0-44) Blue-Green Deploy Script Runtime Fix (2026-02-24)
- ?댁뒋:
  - `C:/compose/deploy/deploy.ps1` ?ㅽ뻾 ??jar 湲곕낯 寃쎈줈 蹂???좊떦 以꾩씠 源⑥쭊 二쇱꽍怨??⑹퀜??臾댁쨷??諛고룷媛 ?ㅽ뙣?????덈뒗 ?곹깭
- 蹂寃??뚯씪:
  - `C:/compose/deploy/deploy.ps1`
  - `README.md`
- 蹂寃??댁슜:
  - `Resolve-JarPath`??湲곕낯 寃쎈줈 ?좊떦(`$defaultLibPath`)???뺤긽 ?쇱씤?쇰줈 蹂듦뎄
  - ?ㅽ겕由쏀듃 二쇱꽍???쒓?+?곷Ц ?쇳빀?쇰줈 ?뺣━???몄퐫??源⑥쭚 ?щ컻 媛?μ꽦 異뺤냼
  - `ComposePath`, `UpstreamFilePath` ?ъ쟾 議댁옱 寃利?異붽?
  - `active-color.txt` ??μ쓣 UTF-8 BOM ?녿뒗 諛⑹떇?쇰줈 ?듭씪
- ?댁쁺 紐낅졊:
  - `powershell -ExecutionPolicy Bypass -File C:/compose/deploy/deploy.ps1`
  - ?꾩슂 ??jar 吏?? `powershell -ExecutionPolicy Bypass -File C:/compose/deploy/deploy.ps1 -JarPath "C:/compose/backend/app.jar"`
- 寃利?
  - `deploy.ps1` PowerShell ?뚯떛 寃利?`ScriptBlock::Create`) ?듦낵

## 0-45) Blue-Green Switching Failure Root Cause & Recovery (2026-02-24)
- ?μ븷 ?먯씤:
  - `C:/compose/backend/app.jar`??`BOOT-INF/classes/application.yml`??UTF-8 BOM???ы븿?섏뼱 Spring Boot 湲곕룞 ??`ReaderException: special characters are not allowed` 諛쒖깮
  - 寃곌낵?곸쑝濡?inactive ?щ’ readiness媛 怨꾩냽 ?ㅽ뙣?섏뿬 upstream ?꾪솚??以묐떒??
- 蹂寃??뚯씪:
  - `C:/compose/deploy/deploy.ps1`
  - `server/src/main/resources/application.yml`
  - `README.md`
- ?섏젙 ?댁슜:
  - `deploy.ps1` 諛고룷 ?쒖꽌瑜?`inactive stop -> jar copy -> force recreate`濡?蹂寃?
  - `server/src/main/resources/application.yml`??UTF-8 BOM ?녿뒗 ?뺤떇?쇰줈 ?뺢퇋??
  - `server`??`bootJar` ?щ퉴?쒕줈 `C:/compose/backend/app.jar` 媛깆떊
- 寃利?
  - `cd server && .\\gradlew.bat bootJar` ?깃났
  - `powershell -ExecutionPolicy Bypass -File C:/compose/deploy/deploy.ps1` ?깃났
  - ?곹깭 ?뺤씤:
    - `active-color.txt = green`
    - `backend-upstream.inc = spring-backend-green`
  - `http://localhost:18081/swagger-ui/index.html` -> `200`
  - `http://localhost:18082/swagger-ui/index.html` -> `200`
  - `http://localhost/api/swagger-ui/index.html` -> `200`

## 0-46) White Screen Mitigation (2026-02-24)
- 利앹긽:
  - ?댁쁺 ?붾㈃ 吏꾩엯 ??媛꾪뿉?곸쑝濡????붾㈃(White Screen) 諛쒖깮
- ?먭? 寃곌낵:
  - ?뺤쟻?뚯씪 ?먯껜(`index.html`, `assets/*.js`, `assets/*.css`)??`200` ?뺤긽 ?묐떟
  - `C:/compose/minio-data/client/dist` 湲곗? 鍮뚮뱶 ?곗텧臾??ъ깮????nginx ?뺤쟻 ?쒕튃 ?뺤긽 ?뺤씤
- 議곗튂:
  - ?꾨줎???댁쁺 鍮뚮뱶 ?ъ떎??
    - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build`
  - `C:/compose/nginx/nginx.conf`??SPA shell 罹먯떆 李⑤떒 洹쒖튃 異붽?
    - `location = /index.html`??`Cache-Control: no-store`
    - `location /`?먮룄 no-cache ?ㅻ뜑 ?곸슜
  - nginx 臾몃쾿寃??由щ줈???섑뻾
- 寃利?
  - `GET http://localhost/` ?묐떟 ?ㅻ뜑:
    - `Cache-Control: no-store, no-cache, must-revalidate`
    - `Pragma: no-cache`
    - `Expires: 0`
  - `GET /assets/index-okdnR0Sd.js` ???듭떖 ?뺤쟻?뚯씪 `200`

## 0-47) Module MIME Error Mitigation (2026-02-24)
- 利앹긽:
  - 釉뚮씪?곗? 肄섏넄: `Failed to load module script ... MIME type of "text/plain"`
- ???
  - ?꾨줎??鍮뚮뱶 ?ㅼ젙?먯꽌 dist ?뺣━ ?듭뀡 蹂寃?
    - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/vite.config.js`
    - `build.emptyOutDir: false`
  - 紐⑹쟻:
    - 罹먯떆??援щ쾭??`index.html`???덉쟾 ?댁떆 asset???붿껌?섎뜑?쇰룄 湲곗〈 ?뚯씪???좎???404/MIME ?ㅻ쪟 媛?μ꽦????땄
  - ?щ퉴???섑뻾:
    - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`?먯꽌 `npm run build`
- ?뺤씤:
  - 濡쒖뺄 湲곗? `GET /assets/*.js` ?묐떟 `Content-Type: application/javascript`

## 0-48) Nginx MIME Rule Hardening & Config Recovery (2026-02-24)
- ?댁뒋:
  - 紐⑤뱢 ?ㅽ겕由쏀듃(`utils-zHDQ676f.js`)?먯꽌 MIME ?ㅻ쪟媛 吏??諛쒖깮
  - 以묎컙 ?섏젙 怨쇱젙?먯꽌 `nginx.conf` 二쇱꽍 源⑥쭚?쇰줈 `location` 援щЦ ?ㅼ뿼 媛?μ꽦 ?뺤씤
- 議곗튂:
  - `C:/compose/nginx/nginx.conf` ?꾩껜瑜?clean ?ъ옉??
  - `.js/.mjs` ?붿껌?????MIME 媛뺤젣 洹쒖튃 異붽?:
    - `location ~* \\.m?js$` -> `application/javascript`
  - `/assets` 釉붾줉??`types` 紐낆떆 諛?`X-Content-Type-Options: nosniff` 異붽?
  - nginx `-t` ?듦낵 ??reload ?섑뻾
- 寃利?
  - `GET http://localhost/assets/index-okdnR0Sd.js` -> `200`, `Content-Type: application/javascript`
  - `GET http://localhost/assets/utils-zHDQ676f.js` -> `200`, `Content-Type: application/javascript`

## 0-49) Image Upload 500 (Multipart Header) Fix (2026-02-24)
- ?댁뒋:
  - 寃뚯떆湲/硫붿떊? ?대?吏 ?낅줈????`500`
  - 諛깆뿏??濡쒓렇: `MultipartException: Current request is not a multipart request`
- ?먯씤:
  - `client/api-client-ui/src/utils/api.js`??怨듯넻 axios ?ㅻ뜑(`Content-Type: application/json`)媛 FormData ?붿껌?먮룄 ?곸슜??
  - 寃곌낵?곸쑝濡?`/image/upload`媛 multipart濡??뚯떛?섏? ?딆븘 500 諛쒖깮
- 蹂寃??뚯씪:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/utils/api.js`
  - `README.md`
- 議곗튂:
  - ?붿껌 ?명꽣?됲꽣?먯꽌 `FormData` ?붿껌 媛먯? ??`Content-Type` ?쒓굅
  - ?쇰컲 ?붿껌?먮쭔 `application/json` 湲곕낯媛??곸슜
  - `uploadFiles`瑜?怨듯넻 `api` ?몄뒪?댁뒪 湲곕컲?쇰줈 ?듭씪
- 寃利?
  - `client/api-client-ui`?먯꽌 `npm run build` ?깃났
  - `server`?먯꽌 `./gradlew.bat compileJava` ?깃났

## 0-50) Withdrawn Member Reactivation Signup (2026-02-24)
- ?붽뎄?ы빆:
  - ?덊눜(`MEMBER_QUIT`) ?뚯썝???숈씪 ?대찓?쇰줈 ?ㅼ떆 媛?낇븷 ???좉퇋 ?뚯썝 ?앹꽦???꾨땲??湲곗〈 怨꾩젙 蹂듦뎄 諛⑹떇 ?곸슜.
- 諛깆뿏??蹂寃?
  - `MemberService.createMember` 遺꾧린:
    - ?대찓??誘몄〈?? 湲곗〈 ?좉퇋媛??泥섎━ ?좎?
    - ?대찓??議댁옱 + `MEMBER_QUIT`: 怨꾩젙 ?곹깭瑜?`MEMBER_ACTIVE`濡?蹂듦뎄?섍퀬 媛???낅젰媛??대쫫/?꾪솕/鍮꾨?踰덊샇) 媛깆떊
    - ?대찓??議댁옱 + ?쒖꽦怨꾩젙: `MEMBER_EXISTS(409)` ?좎?
  - `/members/check-email` 媛?⑹꽦 ?먮떒:
    - 湲곗〈: ?대찓??議댁옱 ??臾댁“嫄?遺덇?
    - 蹂寃? `MEMBER_QUIT` ?대찓?쇱? `available=true`
- 蹂寃??뚯씪:
  - `server/src/main/java/community/member/service/MemberService.java`
  - `README.md`
- 寃利?
  - `server`?먯꽌 `.\gradlew.bat compileJava` ?깃났

## 0-51) Reactivation E2E Test Added (2026-02-24)
- 異붽? ?뚯뒪??
  - `server/src/test/java/community/member/MemberReactivationIntegrationTest.java`
- 寃利??쒕굹由ъ삤:
  - 媛??`POST /members`)
  - ?덊눜(`DELETE /members`) -> `MEMBER_QUIT` ?곹깭 蹂寃??뺤씤
  - ?대찓??以묐났?뺤씤(`GET /members/check-email`) -> `available=true` ?뺤씤
  - ?숈씪 ?대찓???ш???`POST /members`) -> 湲곗〈 `member_id` ?좎? + `MEMBER_ACTIVE` 蹂듦뎄 ?뺤씤
  - 濡쒓렇??`POST /members/login`) -> `Authorization` ?ㅻ뜑 諛쒓툒 ?뺤씤
- ?ㅽ뻾 寃곌낵:
  - `server`?먯꽌 `.\gradlew.bat test --tests "community.member.MemberReactivationIntegrationTest"` ?깃났

## 0-52) OAuth2 Withdrawn Account Reactivation Fix (2026-02-25)
- ?댁뒋:
  - ?덊눜(`MEMBER_QUIT`) ???숈씪 援ш? 怨꾩젙?쇰줈 OAuth2 濡쒓렇????`ACCOUNT_DISABLED(403)` 諛섑솚.
- ?먯씤:
  - `Oauth2MemberSuccessHandler`媛 `MEMBER_QUIT` 怨꾩젙??李⑤떒留??섑뻾?섍퀬 蹂듦뎄 泥섎━?섏? ?딆쓬.
- 議곗튂:
  - OAuth2 濡쒓렇???깃났 ?몃뱾?ъ뿉??`MEMBER_QUIT` 媛먯? ???먮룞 蹂듦뎄:
    - `member_status` -> `MEMBER_ACTIVE`
    - `google=true` 蹂댁젙
    - roles 鍮꾩뼱?덉쑝硫?湲곕낯 role ?ъ꽭???????
  - ?댄썑 湲곗〈 OAuth2 ?좏겙 諛쒓툒 ?먮쫫 ?좎?.
- 蹂寃??뚯씪:
  - `server/src/main/java/community/auth/oauth2/Oauth2MemberSuccessHandler.java`
  - `README.md`
- 寃利?
  - `server`?먯꽌 `.\gradlew.bat compileJava` ?깃났

## 0-53) OAuth2 Reactivation Test Added (2026-02-25)
- 異붽? ?뚯뒪??
  - `server/src/test/java/community/auth/oauth2/Oauth2MemberSuccessHandlerTest.java`
- 寃利??댁슜:
  - `MEMBER_QUIT` + ?숈씪 援ш? ?대찓??OAuth2 濡쒓렇???깃났 ??
    - `member_status`媛 `MEMBER_ACTIVE`濡?蹂듦뎄?섎뒗吏
    - `google=true` 蹂댁젙?섎뒗吏
    - ?좏겙 ?ㅻ뜑(`Authorization`, `RefreshToken`)媛 諛쒓툒?섎뒗吏
- ?ㅽ뻾 寃곌낵:
  - `server`?먯꽌 `.\gradlew.bat test --tests "community.auth.oauth2.Oauth2MemberSuccessHandlerTest"` ?깃났

## 0-54) Reactivation Smoke Task Added (2026-02-25)
- Gradle ?쒖뒪??異붽?:
  - `server/build.gradle`
  - `reactivationSmokeTest` (verification 洹몃９)
- ?ы븿 ?뚯뒪??
  - `community.member.MemberReactivationIntegrationTest`
  - `community.auth.oauth2.Oauth2MemberSuccessHandlerTest`
- ?ㅽ뻾:
  - `cd server && .\gradlew.bat reactivationSmokeTest`
- 寃곌낵:
  - BUILD SUCCESSFUL

## 0-55) authProvider Conversion + OAuth Reauth Withdrawal (2026-02-25)
- 紐⑺몴:
  - 湲곗〈 `google` ?뚮옒洹몃? `authProvider`濡??꾪솚?섍퀬, ?뚯뀥 濡쒓렇???뚯썝 ?덊눜瑜?OAuth ?ъ씤利?湲곕컲?쇰줈 泥섎━.
- 諛깆뿏??蹂寃?
  - ?뷀떚??
    - `Member`??`AuthProvider { LOCAL, GOOGLE }` 異붽?
    - `google` ?꾨뱶 ?ъ슜 濡쒖쭅 ?쒓굅, `authProvider` 湲곗??쇰줈 ?꾪솚
  - ?뚯썝媛??蹂듦뎄:
    - ?쇰컲 媛??諛??덊눜怨꾩젙 ?ш???蹂듦뎄 ??`authProvider=LOCAL`
    - OAuth 媛??濡쒓렇??蹂듦뎄 ??`authProvider=GOOGLE`
  - ?덊눜 ?뺤콉:
    - LOCAL: 湲곗〈 ?먮쫫(鍮꾨?踰덊샇 ?뺤씤 ???덊눜)
    - GOOGLE: 理쒓렐 OAuth ?ъ씤利???5遺?TTL) ?놁쑝硫?`ACCOUNT_REAUTH_REQUIRED` 諛섑솚
  - OAuth ?깃났 泥섎━:
    - 濡쒓렇???깃났 ??`withdraw:reauth:{memberId}` ??5遺?諛쒓툒
  - ?ъ씤利??붾뱶?ъ씤??
    - `POST /members/withdraw/reauth` (GOOGLE ?뚯썝留??덉슜, ?ъ씤利???媛깆떊)
  - ?먮윭肄붾뱶:
    - `ACCOUNT_REAUTH_REQUIRED(403)` 異붽?
- DB 留덉씠洹몃젅?댁뀡:
  - `server/src/main/resources/db/migration/V2__member_auth_provider.sql`
  - `AUTH_PROVIDER` 而щ읆 異붽? + 湲곗〈 `google` ?뚮옒洹?湲곕컲 諛깊븘
- ?꾨줎??蹂寃?
  - `Mypage` ?덊눜 紐⑤떖 遺꾧린:
    - `auth_provider=LOCAL`: 鍮꾨?踰덊샇 ?낅젰
    - `auth_provider=GOOGLE`: Google ?ъ씤利?-> 理쒖쥌 ?덊눜
  - Google ?ъ씤利???
    - `/api/oauth2/authorization/google?prompt=select_account` ?대룞
    - 蹂듦? 寃쎈줈 `postOauthRedirect=/app/mypage?withdraw_reauth=1` ???
    - 蹂듦? ??`POST /members/withdraw/reauth` ?몄텧?섏뿬 ?ъ씤利??꾨즺 ?뚮옒洹??명똿
  - `AuthContext.loginWithTokens`??`postOauthRedirect` ?곗꽑 ?대룞 濡쒖쭅 異붽?
- 蹂寃??뚯씪:
  - `server/src/main/java/community/member/entity/Member.java`
  - `server/src/main/java/community/member/service/MemberService.java`
  - `server/src/main/java/community/member/controller/MemberController.java`
  - `server/src/main/java/community/member/dto/MemberDto.java`
  - `server/src/main/java/community/auth/oauth2/CustomOauth2UserService.java`
  - `server/src/main/java/community/auth/oauth2/Oauth2MemberSuccessHandler.java`
  - `server/src/main/java/community/exception/ExceptionCode.java`
  - `server/src/main/resources/db/migration/V2__member_auth_provider.sql`
  - `server/src/test/java/community/auth/oauth2/Oauth2MemberSuccessHandlerTest.java`
  - `client/api-client-ui/src/contexts/AuthContext.jsx`
  - `client/api-client-ui/src/pages/Mypage.jsx`
  - `README.md`
- 寃利?
  - `server`: `.\gradlew.bat compileJava` ?깃났
  - `server`: `.\gradlew.bat reactivationSmokeTest` ?깃났
  - `client/api-client-ui`: `npm run build` ?깃났
  - `server`: `.\gradlew.bat test` (?꾩껜 ?뚯뒪?? ?깃났

## 0-56) Legacy GOOGLE Column Drop Migration (2026-02-25)
- 諛곌꼍:
  - `auth_provider` ?꾪솚 ?꾨즺濡?`MEMBER.GOOGLE` ?덇굅??而щ읆??以묐났 ?곹깭媛 ?섏뼱 ?쒓굅.
- 留덉씠洹몃젅?댁뀡 異붽?:
  - `server/src/main/resources/db/migration/V3__drop_member_google_column.sql`
  - ?댁슜: `ALTER TABLE MEMBER DROP COLUMN GOOGLE`
- 寃利?
  - `server`?먯꽌 `.\gradlew.bat compileJava` ?깃났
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
