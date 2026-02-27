# CommunityServer

Last updated: 2026-02-27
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
