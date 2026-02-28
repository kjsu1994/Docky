# CommunityServer

Last updated: 2026-02-28
Backend base URL: `http://localhost:8080`

## Docs
- Change history: `docs/CHANGELOG.md`
- Project rules: `AGENTS.md`

## Paths
- Backend root: `server`
- Frontend root: `C:/Users/honeybadger/Desktop/ctfmon_project/client`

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
  - `cd C:/Users/honeybadger/Desktop/ctfmon_project/client`
  - `npm run build`

## Notes
- Keep detailed operation/change records in `docs/CHANGELOG.md`.
- Keep `README.md` as a short entry guide.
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
