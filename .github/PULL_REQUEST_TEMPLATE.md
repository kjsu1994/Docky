# PR Summary

- Goal:
- Scope (`server/` / `client/` / `deploy/`):

# Screen / UX Impact (`client/`)

- [ ] No user-visible screen change
- [ ] Screen behavior or design changed
- Affected routes:
- Mobile / desktop responsive check:
- Loading/empty/error/forbidden states checked:

# API & WebSocket Contract (`server/` <-> `client/`)

- [ ] No API/STOMP contract change
- [ ] API/STOMP contract changed
- Changed endpoints or topics:
- Request/response field changes:
- Auth/role impact:
- Backward compatibility impact:

# Docs

- [ ] OpenAPI/Swagger checked when API contract is involved
- [ ] Relevant `README.md` updated if commands, routes, or contracts changed
- [ ] No date-based work log or verification history added to `README.md`

# Validation

- [ ] Backend: `cd server && ./gradlew compileJava compileTestJava`
- [ ] Backend tests: relevant JUnit tests run
- [ ] Frontend: `cd client && npm run build`
- [ ] Frontend smokes: `cd client && npm run smoke:all`
- Validation notes:

# Release / Risk

- DB / Flyway impact: Yes / No
- Config / Secret impact: Yes / No
- Deploy impact (`backend` / `nginx` / both):
- Rollback plan:
