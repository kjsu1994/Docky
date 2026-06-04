# CommunityServer

Last updated: 2026-06-04

## 2026-06-04 Good_ETC Video Game Port

- Added `/game/video/{game-code}` room APIs for Good_ETC video games (`arena`, `fortress`, `defense`, `kart`, `bomb`, `snake`, `coin`, `rpg`). Room metadata, membership, ready/start state, and chat linkage are stored in DB through `VIDEO_GAME_ROOM_TB` and `VIDEO_GAME_ROOM_MEMBER_TB`.
- Added `/pub/game/video/{gameCode}/room/{roomId}/signal` STOMP relay and `/sub/game/video/{gameCode}/room/{roomId}/signal` subscriptions for transient game input/snapshot traffic. The relay resolves sender member/seat from JWT and room membership; clients do not supply trusted actor ids.
- Storage policy: DB stores room/member lifecycle and initial game metadata; realtime video game frames are transient STOMP messages. RPG remains localStorage-first because it is a solo progression game.
- STOMP subscription authorization now covers video game room state and signal channels. WebSocket message size was raised to 512KB so large defense/party snapshots can pass without moving frame state into DB.
- Added poker result title/detail fields so the UI can explain who won and why after showdown, folded pots, or tournament finish.
- Verification: `.\gradlew.bat compileJava` passed.

## 2026-06-03 Security Hardening

- Removed hardcoded OAuth/JWT/S3 defaults from application config and added startup validation for docker/prod profiles. Production-like profiles now fail fast when local fallback secrets or known insecure MinIO credentials are used.
- Hardened JWT bearer parsing, OAuth authorization request cookies, OAuth success token redirects, token refresh cache headers, S3 upload ACLs, chat attachment authorization, and default API authorization.
- Added conservative login failure throttling across account/IP buckets. Repeated failed password attempts now receive `429 Too Many Requests`, successful login clears account-scoped failures, and locked-account responses can use the JSON login email for sanction details.
- Refresh tokens are now stored as SHA-256 hashes in the database. Existing plaintext refresh-token rows remain usable through a lookup fallback and are migrated to the hashed value when they are used.
- Refresh-token reissue now validates decoded JWT payload shape (`sub` and numeric `exp`) before repository lookup so malformed refresh tokens consistently return authentication failures instead of server errors.
- Refresh-token reissue/delete inputs now reject oversized token headers before JWT parsing, hashing, or repository lookup.
- Disabled Spring Data REST export for `BoardRepository` so `/api/boards` cannot bypass board service authorization, hidden-post filtering, and content sanitization rules.
- Added Redis-backed deduplication for public board detail view-count increments by board/client IP, reducing artificial rank manipulation while keeping the detail response available and falling back to the existing count behavior if Redis is unavailable.
- Added a Flyway V2 like-toggle integrity migration that removes duplicate board/comment like rows, recalculates visible like counts, drops redundant non-unique indexes, and enforces unique member/target constraints.
- Chat attachments are now fetched through authenticated same-origin `/api/chat/file/*` requests. The frontend no longer uses direct public attachment URLs and blocks accidental token-bearing requests to external attachment URLs.
- Capped chat attachment preview/download responses at the chat upload size so oversized legacy bucket objects cannot be streamed through authenticated chat file endpoints.
- Bound new chat attachment object keys to their room id (`chat/rooms/{roomId}/...`) and require room membership from the key before S3 lookup. Legacy chat keys still work when a saved chat message references them, while orphan legacy chat objects are denied.
- Sanitized chat attachment download filenames from the `name` query parameter before building `Content-Disposition`, preserving normal download names while bounding header size and removing path/control/header-risk characters.
- Added upload request pre-filtering for low-size multipart endpoints. Editor/profile images, chat files, and board attachments are rejected by path-specific `Content-Length` caps before multipart parsing, while admin streaming upload keeps its existing large-video path.
- Hardened S3 upload inputs: editor/profile images now verify raster file signatures against the declared image type, profile image upload accepts only one non-empty file per request, chat filenames are sanitized/truncated, missing chat extensions use `.bin`, and stored content types are normalized.
- Added request validation for chat room creation/invites and game room/action APIs, including tabletop/Telestrations payload size caps, Las Vegas/No Thanks settings ranges, and Lucky Plinko reroll index bounds. Las Vegas/No Thanks services keep null-body fallback defaults to avoid 500 errors.
- Hardened STOMP subscriptions so unknown `/sub/...` destinations are denied by default and tabletop game subscriptions must use a registered game path before room membership checks run.
- Limited `/auth/reissue` to POST and narrowed security `permitAll` from `/auth/**` to only the explicit refresh-token endpoints.
- Added docker/prod CORS startup validation so wildcard, localhost, 127.0.0.1, and non-HTTPS origins cannot be used in strict profiles.
- Restricted admin facility CSV imports to existing `.csv` files under `/data/csv_data`, the repo compose CSV folder, or the configured CSV directory. This keeps the existing admin reload workflow while blocking arbitrary server file paths and traversal attempts.
- Added an upper bound to admin CSV import path values so oversized path inputs are rejected before filesystem resolution.
- Neutralized formula-like cells in admin anomaly CSV exports so spreadsheet clients do not execute exported metric, actor, or assignee values as formulas.
- Bounded KIS master ZIP downloads and parsing with compressed response size, ZIP entry count, line count, and line length limits.
- Sanitized investment provider fallback messages so KIS/SEC/Naver upstream exception text is not copied into analysis `limitations`, and KIS API error responses now log only safe metadata before returning a generic user message.
- Sanitized KR investment news issue URLs from Naver responses. Unsafe `originallink` values now fall back to a safe `link`, and cards keep rendering without an external link when both provider URLs are unsafe.
- Tightened client IP resolution so proxy headers must contain IPv4/IPv6 literals. Non-IP, overlong, or obfuscated forwarded values are ignored and fall back to the servlet remote address.
- Hardened profile image URL normalization so unsafe schemes such as `javascript:`, `vbscript:`, `data:`, and protocol-relative URLs are not rendered as image sources. Profile URL storage normalization no longer treats every `:9000` host as trusted internal object storage, and mapper usage is constrained to profile URL fields so emails, names, and credentials are not URL-normalized.
- Reduced `/members/list` privacy exposure for regular users. Member search now returns only member id, display name, and normalized profile URL for non-admin callers, while admin/master callers keep email search and email display for operational screens.
- Added Redis-backed hourly caps for public `/members/check-email` lookups by email and client IP before the availability database query runs, reducing email-enumeration amplification while preserving the existing response shape.
- Hardened MASTER-only role update requests with DTO-level role-list bounds and element validation so oversized or malformed role payloads are rejected before service-side role normalization/audit logic.
- Hardened public `/sanctions/release-request` so it uses Redis-backed email/IP request caps, returns the same accepted response for missing members or members without active sanctions, and suppresses duplicate admin notifications for the same active sanction within a short cooldown window.
- Added a Redis-backed authenticated report submission cap (`admin.report.submission.max-per-member-per-hour`, default 60) before target lookup/save/notification. Redis failures fall back to allowing the report so normal moderation workflows remain available.
- Capped public `/image/view` proxy responses at the inline image upload size so legacy or manually inserted oversized bucket objects cannot be streamed through the public image endpoint.
- Capped public board attachment downloads at the board attachment upload size so oversized legacy bucket objects cannot be streamed through `/file/{file-id}`.
- Restricted the frontend Axios authorization interceptor so bearer tokens are attached only to same-origin `/api` requests and not to accidental external absolute URLs or public auth endpoints.
- Restricted post-OAuth redirect restoration to short internal `/app` and `/queue` routes, and clears invalid stored redirect values before falling back to the normal queue/app routing flow.
- Normalized home banner CTA links so external banner links must be `http/https` URLs and internal banner links must stay within the app's known frontend routes.
- Enforced the same banner CTA link policy on the server so stored/public banner links cannot point at internal API endpoints while banner image asset paths remain usable.
- Added a high-threshold actor-based cap for public banner event writes so anonymous click/impression event spam is dropped before DB writes while normal repeated clicks still work.
- Restricted public queue anonymous client ids to the browser-generated `web-...` pattern. Invalid or overlong `X-Queue-User` values now fall back to the resolved client IP instead of creating arbitrary queue identities.
- Added a Redis-backed per-IP cap for distinct public anonymous queue client ids so rotating `web-...` values cannot grow the queue unbounded, while repeated polling with the same browser id remains unaffected and Redis limiter failures fall back to allowing the request.
- Bounded login JSON request bodies, public signup/email/sanction DTO string lengths, and streaming video title/description values to reduce direct-backend request amplification without changing normal user flows.
- Added early JSON `Content-Length` caps for small public/action endpoints and cost-heavy optimizer/AI chat endpoints, rejecting oversized direct-backend requests before JSON deserialization while keeping normal UI payloads within generous limits.
- Bounded FFmpeg/FFprobe command output kept in memory and added a configurable 3-hour default process timeout so malformed videos cannot hold processing workers indefinitely.
- Hardened public streaming HLS/thumbnail file responses so only regular files are served after READY video checks and generated HLS segment filename validation.
- Updated the repo copy of docker compose/nginx security settings: localhost-only service port bindings, env-driven secrets, restricted CORS defaults, `server_tokens off`, HSTS, frame/content/referrer/permissions headers.
- Reduced nginx request body exposure for normal `/api/` calls to 25MB while keeping `/api/admin/streaming/videos` at 3GB for intended streaming uploads.
- Operational note: the live `C:\compose` config and secret rotation are not applied by this source update alone. Applying them requires an explicit maintenance action because JWT/MinIO secret changes can invalidate sessions or affect object storage access.
- Verification: `.\gradlew.bat compileJava`; `.\gradlew.bat test --tests "community.auth.refreshtoken.AuthServiceTest" --tests "community.auth.refreshtoken.AuthControllerTest" --tests "community.auth.oauth2.Oauth2MemberSuccessHandlerTest"`; `.\gradlew.bat test --tests "community.common.web.ClientIpResolverTest" --tests "community.config.SecurityAuthorizationSmokeTest"`; `.\gradlew.bat test --tests "community.auth.refreshtoken.AuthControllerTest" --tests "community.config.SecuritySecretsValidatorTest" --tests "community.config.SecurityAuthorizationSmokeTest"`; `.\gradlew.bat test --tests "community.game.GameRoomControllerValidationTest" --tests "community.chat.ChatRoomControllerValidationTest" --tests "community.game.tabletop.TabletopGameRoomControllerIntegrationTest"`; `.\gradlew.bat test --tests "community.common.csv.CsvImportPathResolverTest" --tests "community.facility.parking.service.ParkingServiceTest" --tests "community.facility.restroom.service.RestroomServiceTest" --tests "community.facility.medical.service.MedicalImportJobServiceTest"`; `.\gradlew.bat test --tests "community.stats.admin.AdminAnomalyServiceTest"`; `.\gradlew.bat test --tests "community.common.io.BoundedInputStreamTest" --tests "community.invest.service.KisSymbolDirectoryTimeoutTest" --tests "community.invest.service.KisDomesticSymbolDirectoryServiceTest"`; `.\gradlew.bat test --tests "community.board.controller.ImageControllerTest" --tests "community.board.controller.FileControllerTest"`; `.\gradlew.bat test --tests "community.chat.ChatRoomFilePathTest"`; `.\gradlew.bat test --tests "community.member.mapper.MemberMapperProfileUrlTest" --tests "community.auth.filter.JwtAuthenticationFilterLoginBodyTest" --tests "community.member.dto.MemberDtoContractTest" --tests "community.admin.sanction.dto.AdminSanctionDtoContractTest"`; `.\gradlew.bat test --tests "community.streaming.service.FfmpegStreamingTranscoderOutputTest" --tests "community.streaming.StreamingVideoServiceCacheTest"`; `.\gradlew.bat test --tests "community.admin.banner.service.AdminBannerServiceTest"`; `.\gradlew.bat test --tests "community.auth.login.LoginAttemptRateLimiterTest" --tests "community.auth.filter.JwtAuthenticationFilterLoginBodyTest" --tests "community.auth.handler.MemberAuthenticationFailureHandlerTest"`; `.\gradlew.bat test --tests "community.member.controller.MemberControllerPageSizeTest" --tests "community.member.service.MemberServiceTest"`; `node --input-type=module -e "globalThis.window={location:{origin:'https://ctfmon.shop'}}; const {isSameOriginApiRequest}=await import('./src/utils/api.js'); const cases=[isSameOriginApiRequest({baseURL:'/api',url:'/boards'}), isSameOriginApiRequest({baseURL:'/api',url:'https://ctfmon.shop/api/boards'}), !isSameOriginApiRequest({baseURL:'/api',url:'https://evil.example/api/boards'}), !isSameOriginApiRequest({baseURL:'/api',url:'https://evil.example/members/login'})]; if(cases.some(v=>!v)){throw new Error('api-origin-smoke-failed:'+cases.join(','));} console.log('api-origin-smoke-ok');"` in `client/api-client-ui`; `node --input-type=module -e "const {normalizePostOauthRedirect}=await import('./src/utils/authRedirect.js'); const longPath='/app/'+('a'.repeat(301)); const cases=[normalizePostOauthRedirect('/app/mypage?withdraw_reauth=1')==='/app/mypage?withdraw_reauth=1', normalizePostOauthRedirect('/queue')==='/queue', normalizePostOauthRedirect('https://evil.example')==='', normalizePostOauthRedirect('//evil.example')==='', normalizePostOauthRedirect('/admin')==='', normalizePostOauthRedirect(longPath)==='']; if(cases.some(v=>!v)){throw new Error('post-oauth-redirect-smoke-failed:'+cases.join(','));} console.log('post-oauth-redirect-smoke-ok');"` in `client/api-client-ui`; `node --input-type=module -e "globalThis.window={location:{origin:'https://ctfmon.shop'},localStorage:{getItem(){return ''}},navigator:{sendBeacon(){return true}},fetch(){return Promise.resolve({})},sessionStorage:{getItem(){return null},setItem(){},removeItem(){}}}; const {normalizeHomeBannerLinkUrl}=await import('./src/adapters/homeAdapter.js'); const longPath='/app/'+('a'.repeat(301)); const cases=[normalizeHomeBannerLinkUrl('https://example.com/a')==='https://example.com/a', normalizeHomeBannerLinkUrl('example.com/a')==='https://example.com/a', normalizeHomeBannerLinkUrl('/app/games')==='/app/games', normalizeHomeBannerLinkUrl('/queue?x=1')==='/queue?x=1', normalizeHomeBannerLinkUrl('javascript:alert(1)')==='', normalizeHomeBannerLinkUrl('//evil.example')==='', normalizeHomeBannerLinkUrl('/api/members')==='', normalizeHomeBannerLinkUrl(longPath)==='']; if(cases.some(v=>!v)){throw new Error('home-banner-link-smoke-failed:'+cases.join(','));} console.log('home-banner-link-smoke-ok');"` in `client/api-client-ui`; `npm run build` in `client/api-client-ui`; `docker compose -f compose\docker-compose.yml config --quiet`.
- Additional upload verification: `.\gradlew.bat test --tests "community.board.service.S3ServiceImageContentTypeTest" --tests "community.board.service.S3ServiceChatAttachmentTest" --tests "community.chat.ChatRoomFilePathTest" --tests "community.config.UploadRequestSizeFilterTest" --tests "community.chat.ChatRoomControllerValidationTest"`; `.\gradlew.bat test --tests "community.board.service.S3ServiceBoardAttachmentTest" --tests "community.board.service.S3ServiceBoardAttachmentLimitTest" --tests "community.board.controller.ImageControllerTest" --tests "community.chat.service.ChatServiceTest"`.
- Additional queue verification: `.\gradlew.bat test --tests "community.queue.controller.QueueControllerClientIpTest" --tests "community.queue.service.QueueAdmissionRateLimiterTest" --tests "community.queue.service.QueueServiceTest"`; `.\gradlew.bat test --tests "community.queue.QueueControllerIntegrationTest"`.
- Additional member verification: `.\gradlew.bat test --tests "community.member.controller.MemberControllerPageSizeTest" --tests "community.member.service.SignupVerificationServiceEmailCheckTest" --tests "community.config.SecurityAuthorizationSmokeTest" --tests "community.member.MemberReactivationIntegrationTest" --tests "community.member.mapper.MemberMapperProfileUrlTest"`.
- Additional role verification: `.\gradlew.bat test --tests "community.admin.role.dto.AdminRoleDtoContractTest" --tests "community.admin.role.service.AdminRoleServiceTest" --tests "community.admin.role.AdminRoleSecuritySmokeTest" --tests "community.admin.controller.AdminOperationalControllerValidationTest"`.
- Additional sanction verification: `.\gradlew.bat test --tests "community.admin.sanction.service.AdminSanctionServiceTest" --tests "community.admin.sanction.dto.AdminSanctionDtoContractTest" --tests "community.admin.pagination.AdminListPageSizeTest" --tests "community.config.SecurityAuthorizationSmokeTest"`.
- Additional board view verification: `.\gradlew.bat test --tests "community.board.controller.BoardControllerViewCountTest" --tests "community.board.service.BoardViewCountGuardTest" --tests "community.board.controller.BoardControllerPageSizeTest" --tests "community.board.controller.BoardControllerDeleteTest" --tests "community.config.SecurityAuthorizationSmokeTest"`.
- Additional like integrity verification: `.\gradlew.bat test --tests "community.like.entity.LikeSchemaIndexTest" --tests "community.like.service.BoardLikeServiceTest" --tests "community.like.service.CommentLikeServiceTest"`.
- Additional report verification: `.\gradlew.bat test --tests "community.admin.report.service.ReportServiceTest" --tests "community.admin.report.service.ReportSubmissionRateLimiterTest" --tests "community.admin.pagination.AdminListPageSizeTest"`.
- Additional streaming public file verification: `.\gradlew.bat test --tests "community.streaming.StreamingVideoControllerIntegrationTest" --tests "community.streaming.StreamingStorageServiceTest" --tests "community.streaming.StreamingVideoServiceCacheTest"`.
- Additional refresh-token verification: `.\gradlew.bat test --tests "community.auth.refreshtoken.AuthControllerTest" --tests "community.auth.refreshtoken.AuthServiceTest" --tests "community.config.SecurityAuthorizationSmokeTest"`.
- Additional STOMP verification: `.\gradlew.bat test --tests "community.chat.config.StompJwtAuthenticationInterceptorTest" --tests "community.chat.config.WebSocketConfigTest" --tests "community.chat.config.SafeStompErrorHandlerTest"`.
- Additional chat download filename verification: `.\gradlew.bat test --tests "community.chat.ChatRoomFilePathTest" --tests "community.chat.ChatRoomControllerValidationTest" --tests "community.chat.config.WebSocketConfigTest"`.
- Additional request-size verification: `.\gradlew.bat test --tests "community.config.UploadRequestSizeFilterTest" --tests "community.optimizer.controller.OptimizationControllerTest" --tests "community.optimizer.service.OptimizationServiceTest" --tests "community.ai.service.OllamaChatServiceTest"`.
- Additional location external-call verification: `.\gradlew.bat test --tests "community.common.location.service.LocationSearchServiceTest" --tests "community.common.location.service.NaverLocationResponseReaderContractTest"`.
- Additional investment provider-message verification: `.\gradlew.bat test --tests "community.invest.service.InvestAssistantUsSupplementalDataTest" --tests "community.invest.service.KisInvestPriceServiceResponseReaderTest" --tests "community.invest.service.InvestAssistantKrResilienceTest"`.
- Additional investment news URL verification: `.\gradlew.bat test --tests "community.invest.service.KrInvestNewsServiceTest" --tests "community.naver.service.NaverClientTest" --tests "community.invest.service.InvestAssistantKrResilienceTest"`.

## 2026-06-03 Invest Assistant Upgrade

- Invest portfolio valuation now stores quantity with each saved candidate and augments items with KIS-backed current quote, current value, unrealized P/L, current allocation, quote provider/date, and alert status when quote data is available; missing quote configuration returns provider warnings instead of failing the portfolio response.
- KR/US v3 analysis now adds `risk_adjusted_return_snapshot` from the same KIS daily history, including Sharpe, Sortino, Calmar, annualized return, downside deviation, and a `risk_adjusted_return` recommendation factor.
- Invest v3 decision support references SEC asset allocation, FINRA diversification/risk, and Fidelity stock-analysis basics; the frontend exposes those methodology links next to provider/section status.

- 국내 종목 검색은 KIS 국내 종목 마스터가 실패하거나 느릴 때도 대표 KRX 종목/ETF seed와 DART 기업 디렉터리 fallback으로 결과를 반환합니다. `/invest/symbols/suggest` 경로와 응답 shape은 유지했습니다.
- 국내 v3 분석은 KIS 일봉 히스토리가 있으면 SMA20/50/200, RSI14, MACD를 계산해 `technical_indicators`와 v3 `recommendation` 모멘텀 요인에 반영합니다. KIS가 미설정이면 기존처럼 limitations로 제공자 상태를 안내합니다.
- 국내/미국 v3 분석은 KIS 일봉 히스토리가 있으면 가격 리스크, 위험 대비 수익, 과거 최악 손실 시나리오, SMA20/SMA60 추세 필터 백테스트를 계산해 `price_risk_snapshot`, `risk_adjusted_return_snapshot`, `scenario_stress_snapshot`, `strategy_backtest_snapshot`, 추천 요인에 반영합니다.
- 로그인 사용자는 `/invest/portfolio`에서 관심/보유 후보를 저장하고, 매수 예정금액, 목표 비중, 손실 예산, 평균단가, 메모를 이어서 관리할 수 있습니다. 한 사용자당 최대 50개를 저장하며 같은 시장/종목은 upsert합니다.
- 투자 판단은 매수/매도 명령이 아니라 기초체력, 성장성, 밸류에이션, 모멘텀, 가격 리스크, 전략 검증, 뉴스 감성을 가중한 의사결정 보조 점수로 유지합니다.
- 검증: `.\gradlew.bat compileJava`, `.\gradlew.bat test --tests "community.invest.service.KisDomesticSymbolDirectoryServiceTest" --tests "community.invest.service.InvestSymbolSearchServiceTest" --tests "community.invest.service.InvestAssistantKrResilienceTest" --tests "community.invest.service.InvestOpinionEngineTest" --tests "community.invest.service.InvestPriceRiskCalculatorTest" --tests "community.invest.service.InvestStrategyBacktestCalculatorTest" --tests "community.invest.service.InvestPortfolioServiceTest" --tests "community.invest.controller.InvestAssistantControllerTest"` 통과.

## 2026-06-03 Profile Avatars / Naver OAuth

- `Member.profileUrl` normalization을 공통 `ProfileUrlNormalizer`로 분리하고, 멤버 응답뿐 아니라 채팅 메시지와 Tabletop/Las Vegas/No Thanks 플레이어 DTO에 프로필 URL을 포함했습니다.
- OAuth provider에 `NAVER`를 추가하고 Naver OAuth2 registration/provider 설정을 추가했습니다. `NAVER_CLIENT_ID`/`NAVER_CLIENT_SECRET`이 없으면 기존 compose의 `NAVER_OPENAPI_CLIENT_ID`/`NAVER_OPENAPI_CLIENT_SECRET`을 fallback으로 사용합니다.
- OAuth 성공 핸들러와 사용자 정보 서비스가 Google/Naver provider, Naver `response.email/name/profile_image`, 탈퇴 계정 재활성화, OAuth 탈퇴 재인증을 공통 처리합니다.
- 검증: `.\gradlew.bat compileJava`, `.\gradlew.bat test --tests "community.auth.oauth2.Oauth2MemberSuccessHandlerTest" --tests "community.member.mapper.MemberMapperProfileUrlTest"` 통과.

## 2026-06-03 Citadels 메모

- `citadels` tabletop game code와 `CITADELS_BASE` variant를 추가했습니다.
- 서버는 `CitadelsRules`에서 기본 8개 캐릭터, 비공개 캐릭터 선택, 금화/구역 카드, 캐릭터 능력, 특수 구역 효과, 8구역 종료와 공식 동률 순서의 최종 점수를 판정합니다.
- 장군은 턴 끝 구역 파괴로 처리하며 자기 구역 파괴, 완성 도시/주교/성채 보호, 만리장성 비용 증가, 묘지의 선택적 회수를 서버 상태로 판정합니다.
- 기존 tabletop room API 계약을 유지하므로 create/join/ready/start/state/action/force-finish/rematch/leave 경로는 다른 tabletop 게임과 같습니다.
- 검증: `.\gradlew.bat compileJava`, `.\gradlew.bat test --tests "community.game.tabletop.service.CitadelsRulesTest" --tests "community.game.tabletop.TabletopGameRoomControllerIntegrationTest"` 통과.

## Flyway Reopen Baseline

시스템 재오픈 기준으로 Flyway 이력을 새 `V1__init_schema.sql` 하나로 재정리했다.

- 최종 Flyway 폴더는 `server/src/main/resources/db/migration`이며, 현재 기준선은 `V1__init_schema.sql` 하나만 유지한다.
- 기본 설정은 `spring.flyway.locations=classpath:db/migration`, `spring.flyway.baseline-on-migrate=false`, `spring.jpa.hibernate.ddl-auto=validate`이다.
- 기존 V1~V43 마이그레이션과 일회성 데이터 이관 스크립트는 새 V1 기준선 적용 및 데이터 검증 후 삭제했다.
- 재오픈 데이터 이관은 로컬 Oracle 기준 `SCOTT`에서 `SCOTT_V1`로 복사했고, 핵심 테이블 row count 검증과 sequence 보정을 완료했다.
- `REFRESH_TOKEN`, `SIGNUP_VERIFICATION`, `FLYWAY_SCHEMA_HISTORY`는 재오픈 안정성과 보안을 위해 기본 이관 대상에서 제외했다.
- MinIO/S3 실제 파일 객체는 DB metadata와 별도로 백업/복원해야 한다.
이 문서는 `CommunityServer`의 기능별 운영 요약이다. 날짜순 세부 작업 로그를 길게 쌓기보다, 실제 유지보수자가 기능 영역별로 현재 상태와 검증 명령을 빠르게 찾을 수 있게 정리한다.

## 문서와 경로

- 프로젝트 규칙: `AGENTS.md`
- 변경 이력: `docs/CHANGELOG.md`
- 보안 리뷰: `docs/SECURITY_REVIEW_2026-02-28.md`
- 테이블탑 게임 구현 메모: `docs/TABLETOP_GAMES_IMPLEMENTATION.md`
- 백엔드 루트: `server`
- 프론트엔드 루트: `C:/Users/honeybadger/Desktop/ctfmon_project/client`
- 프론트 앱 루트: `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`
- Docker Compose 운영 루트: `C:/compose`
- 운영 도메인: `https://ctfmon.shop`

## 실행과 검증

### 백엔드

```powershell
cd C:\Users\honeybadger\Desktop\ctfmon_project\CommunityServer\server
.\gradlew.bat compileJava
.\gradlew.bat test
```

권장 검증 방식:

- 변경한 기능의 targeted test를 먼저 실행한다.
- 공통 계약, JPA index metadata, 보안, WebSocket, Redis, 외부 API 변경은 관련 회귀 테스트를 함께 실행한다.
- schema 변경은 Flyway SQL과 엔티티 `@Table(indexes=...)` metadata가 서로 맞는지 테스트로 확인한다.

### 프론트엔드

```powershell
cd C:\Users\honeybadger\Desktop\ctfmon_project\client\api-client-ui
npm.cmd run build
```

주요 smoke:

- 전체 한글/텍스트 품질: `npm.cmd run smoke:text-quality`
- API 에러 메시지: `npm.cmd run smoke:api-errors`
- 홈/배너: `npm.cmd run smoke:home-ui`
- 게시판: `npm.cmd run smoke:boards-ui`
- 채팅: `npm.cmd run smoke:chat-ui`
- 게임: `npm.cmd run smoke:tabletop-ui`, `npm.cmd run smoke:las-vegas-ui`, `npm.cmd run smoke:no-thanks-ui`, `npm.cmd run smoke:plinko-ui`(레거시 Plinko 경로의 포커 전환 가드)
- 시설: `npm.cmd run smoke:facility-ui`, `npm.cmd run smoke:optimizer-ui`
- 관리자: `npm.cmd run smoke:admin-operations-ui`, `npm.cmd run smoke:admin-anomalies-ui`
- 투자/뉴스/통계/대기열: `npm.cmd run smoke:invest-ui`, `npm.cmd run smoke:news-ui`, `npm.cmd run smoke:stats-ui`, `npm.cmd run smoke:queue-ui`

## 운영 기준

- API 계약은 기존 응답 shape를 유지하는 것을 우선한다.
- JSON 필드는 백엔드 `SNAKE_CASE` 설정을 기준으로 snake_case를 기본으로 한다.
- DB는 Docker Compose Oracle 환경을 기준으로 한다.
- Redis hot path는 반복 round trip을 피하고 pipeline 또는 batch 처리를 우선한다.
- 외부 API는 connect/read timeout과 response size cap을 둔다.
- 클라이언트는 adapter 계층에서 API shape를 흡수하고 page component가 raw response를 직접 해석하지 않게 한다.
- 한글 UI/에러 문구는 UTF-8을 유지하고, 영어/기술 메시지가 사용자 화면에 새지 않게 한다.
- Docker Compose 빌드/재기동은 명시 요청이 있을 때만 진행한다.

## 기능별 현황

### 인증/회원/레벨

- OAuth2 로그인 복귀 흐름과 인증 에러 응답은 한국어 사용자 메시지를 우선한다.
- refresh token 재발급/삭제는 헤더 처리와 실패 응답을 강화했다.
- 회원 목록, 기부 랭킹, 레벨 랭킹, 레벨 이력은 page size cap과 서버 승인 sort guard를 적용했다.
- 레벨 경험치 ledger는 `createdAt DESC, ledgerId DESC` 기준 안정 정렬과 Flyway read index를 갖는다.
- 공개 랭킹은 `MEMBER(tree_count, member_id)`, `LEVEL_TB(total_exp, level_value, level_id)` 계열 index로 고트래픽 정렬을 지원한다.

### 홈/배너/대기열/통계

- 홈 데이터는 최신 게시글, 통계, 배너 요청을 캐시/경량화해 초기 화면 부담을 낮춘다.
- 홈 최신 게시글은 persistent board id가 있는 항목만 렌더링하고, React key도 board id만 사용해 부분 갱신 중 remount 흔들림을 줄인다.
- 공개/관리자 배너는 priority, created-at, banner-id tie-breaker로 안정 정렬한다.
- queue join/status/promote/cleanup 경로는 Redis pipeline과 browser-scoped anonymous id를 사용한다.
- active session cleanup은 batch 단위로 제한한다.
- `/stats/trend`는 일별 visitor Redis 조회를 pipeline으로 묶고, board/comment trend는 DB aggregate를 사용한다.

### 게시판/댓글/좋아요/신고/파일

- 게시판 목록, 최신글, 랭킹, 내 글은 page size cap, sort guard, stable tie-breaker를 적용했다.
- 게시판 목록 응답은 thumbnail/summary 중심으로 줄여 list rendering과 JSON payload를 경량화했다.
- 게시글 본문은 서버 create/update boundary에서 jsoup sanitizer를 통과한다.
- 첨부파일은 UUID 기반 object key를 사용하며, 게시글당 5개, 파일당 20MB 제한을 둔다.
- 숨김 게시글의 첨부 직접 다운로드와 댓글 노출을 차단한다.
- 게시글 삭제 시 MinIO/S3 object cleanup을 수행한다.
- 댓글 목록은 page size cap과 comment-id tie-breaker를 적용하고, 필요한 member association fetch graph를 사용한다.
- 좋아요 토글은 target row lock으로 포인트 보상/회수 경쟁을 줄인다.
- 신고/관리자 신고 조회는 reporter fetch graph, report-id tie-breaker, status/target/admin summary index를 갖는다.

### 채팅/AI/실시간

- `/chat/rooms`는 최신 참여 방 기준 최대 100개를 반환하고, 새 메시지 저장 시 참여자 room activity timestamp를 갱신한다.
- 채팅 메시지는 server id, temp id, deterministic fingerprint 기반 key와 chronology comparator를 사용한다.
- 일반 채팅과 floating chat의 메시지 row는 normalized deterministic key만 사용하며, index fallback 회귀는 `smoke:chat-ui`에서 막는다.
- 일반 채팅과 floating chat은 서버 `messageId`가 있는 메시지는 persistent id로 중복 판정하고, fingerprint dedupe는 id 없는 fallback payload에만 적용한다.
- AI 채팅 응답은 transaction commit 이후 bounded executor에서 실행하며, room-level lock으로 중복 응답을 막는다.
- STOMP는 JWT 인증과 room member subscription guard를 적용한다.
- STOMP ERROR frame은 `SafeStompErrorHandler`를 통해 기술 메시지를 한국어 안내로 정제한다.
- WebSocket inbound/outbound channel은 explicit executor와 bounded queue를 사용하고, message size/send buffer/send time 제한을 둔다.
- 모바일 floating chat은 bottom navigation과 겹치지 않도록 위치/노출을 조정했고, long-press timer cleanup을 적용했다.

### 게임

- Tabletop, Las Vegas, No Thanks는 방 목록/내 활성 방 조회에 page cap, primary-key tie-breaker, matching read index를 적용했다.
- inactive room cleanup은 서비스별 최대 100개 batch로 제한한다.
- Las Vegas와 No Thanks STOMP action은 client `member_id` 대신 JWT principal 기준으로 행위자를 판정한다.
- game/chat subscription은 room member만 허용한다.
- 게임 채팅 UI는 normalized deterministic key를 사용해 같은 시각 메시지 append/sort 중 remount를 줄인다.
- 게임 허브 목록은 최소 참여 인원 오름차순, 같으면 최대 참여 인원이 적은 순으로 정렬한다.
- `smoke:tabletop-ui`는 게임 허브 DOM의 인원 범위 metadata를 읽어 위 정렬 규칙을 desktop/tablet/mobile에서 검증한다.
- Lucky Plinko는 per-member Redis action lock으로 중복 roll/reroll/play 요청의 이중 처리 위험을 줄인다.

### 시설/지도/CSV

- 주차장, 화장실, 도서관, 대피소, 의료기관 검색은 bounding-box candidate window로 DB 후보를 제한한 뒤 실제 거리로 정렬한다.
- 검색 radius와 limit는 서버/클라이언트 모두에서 clamp한다.
- 공공데이터 CSV는 UTF-8 실패 시 MS949 fallback을 사용한다.
- 좌표 보강은 missing-id cursor batch로 처리해 전체 row scan을 피한다.
- 의료기관 import는 기존 좌표 재사용을 현재 import bundle의 institution code로 제한하고 Oracle-safe chunk 조회를 사용한다.
- 의료기관 import worker는 bounded queue/start lock/status message를 갖는다.
- 의료기관 상세 장비 목록은 top-100 detail query와 별도 DB count를 사용하고, UI에서 일부 표시 안내를 제공한다.
- Naver geocode/reverse-geocode/directions/place-search 응답은 bounded UTF-8 reader로 크기를 제한한다.

### 만남 장소 최적화

- `/optimizer/optimize`는 참여 주소를 normalize/deduplicate한다.
- 참여자는 최대 8명, 주소는 120자, hub keyword 결과는 최대 5개, 후보 지점은 최대 8개로 제한한다.
- 한 요청의 route-time lookup 상한을 둬 외부 API 폭주와 request thread 장기 점유를 줄인다.
- validation/type mismatch 오류는 한국어 사용자 메시지로 반환한다.

### 투자/뉴스/AI 분석

- KIS, DART, SEC EDGAR, Naver news 외부 API는 timeout과 response size cap을 적용했다.
- SEC EDGAR 미국 회사 profile lookup은 10분/128-symbol cache와 per-symbol load lock을 사용한다.
- DART corp-code XML/ZIP/JSON은 압축/본문 크기 제한과 secure XML parser setting을 사용한다.
- 투자 분석 limitation과 KIS 직접 오류 응답은 외부 제공자 원문 오류를 화면에 노출하지 않고, 섹션별 generic provider issue copy로 안내한다.
- 국내 투자 뉴스 URL은 서버에서 `http/https` 외 scheme, protocol-relative URL, control-character URL을 제거하고 가능한 경우 안전한 Naver fallback link를 사용한다.
- 국내 종목 검색은 KIS 마스터 다운로드 실패 시 대표 KRX seed와 DART 기업 디렉터리 fallback을 사용해 `/invest/symbols/suggest` 응답 shape을 유지한다.
- 국내 v3 분석은 KIS 일봉 히스토리가 있을 때 SMA/RSI/MACD 기술지표를 계산해 `technical_indicators`와 추천 모멘텀 요인에 반영한다.
- 국내/미국 v3 분석은 KIS 일봉 히스토리가 있을 때 연환산 변동성, 최대낙폭, 95% 일간 VaR, 최근 수익률을 `price_risk_snapshot`으로 제공하고 추천의 `price_risk` 요인에 반영한다.
- 국내/미국 v3 분석은 같은 일봉 히스토리로 Sharpe, Sortino, Calmar, 하방 변동성, 상승일 비율을 계산한 `risk_adjusted_return_snapshot`을 제공하고 추천의 `risk_adjusted_return` 요인에 반영한다.
- 국내/미국 v3 분석은 같은 일봉 히스토리로 1/5/20거래일 과거 최악 손실 구간을 계산한 `scenario_stress_snapshot`을 제공하고 추천의 `scenario_stress` 요인에 반영한다.
- 국내/미국 v3 분석은 같은 일봉 히스토리로 SMA20/SMA60 추세 필터와 단순 보유 성과를 비교한 `strategy_backtest_snapshot`을 제공하고 추천의 `strategy_backtest` 요인에 반영한다.
- `/invest/portfolio`는 로그인 사용자의 관심/보유 후보, 매수 예정금액, 목표 비중, 손실 예산, 평균단가, 메모를 저장한다. 같은 `member_id, market, symbol` 조합은 중복 생성하지 않는다.
- 투자 UI는 BUY/SELL/HOLD 같은 provider raw code를 한국어 label로 보여준다.
- 뉴스 source fallback, chart empty state, limitation copy는 한국어로 정리했다.

### 관리자 운영

- admin anomaly/report/sanction/moderation/role/banner 목록은 page size cap과 stable ordering을 적용했다.
- admin audit `ALL` feed는 source별 merge 후 timestamp 동률 tie-breaker를 사용한다.
- anomaly KPI는 status/actor count를 DB aggregate로 계산하고, 평균 처리 시간은 최신 5,000 resolved window만 표본으로 읽는다.
- anomaly CSV export는 row cap을 둔다.
- admin notification/sanction/role/moderation/action log 계열은 최신순 index와 id tie-breaker를 갖는다.
- 제재/알림/해제/권한/감사 UI의 주요 copy는 한국어 기준으로 정리했다.

### 스트리밍

- 공개/관리자 streaming video list는 `createdAt DESC, videoId DESC` 안정 정렬과 read index를 사용한다.
- batch upload/inbox import는 batch size를 제한한다.
- per-file full inbox rescan 대신 direct metadata lookup을 사용한다.
- ready video list는 cache와 page cap을 사용한다.

### Todo

- `/todos` range는 최대 93일 조회, 최대 500개 반환으로 제한한다.
- 정렬은 DB에서 `dueDate ASC`, 미완료 우선, `createdAt ASC`, `todoId ASC` 기준으로 맞춘다.
- due-date binding은 snake_case와 camel alias 호환을 유지한다.
- 클라이언트는 optimistic update와 action-pending guard로 중복 클릭을 줄인다.

### 프론트엔드 UX/품질

- 주요 API 호출은 adapter 계층을 통해 normalize한다.
- loading, empty, error, forbidden 상태를 화면별 smoke에서 확인한다.
- 모바일 bottom navigation, floating chat, help icon은 화면 겹침을 줄이도록 조정했다.
- React list key는 random/index fallback을 줄이고 deterministic key를 우선한다.
- `smoke:home-ui`는 홈 최신 게시글 카드가 index fallback 없이 persistent board id key를 쓰는지 source guard로 확인한다.
- 홈은 progressive section rendering, cached return UX, offscreen/hidden-tab banner pause, route prefetch를 적용했다.
- `smoke:text-quality`로 깨진 한글, 기술 메시지, provider raw code 노출을 지속 점검한다.

## DB와 마이그레이션

최근 Flyway read/index 계열은 다음 영역을 포함한다.

- 채팅 메시지/채팅방 멤버
- 게시판/댓글/첨부파일/신고
- 관리자 알림/제재/감사/이상징후
- 스트리밍 비디오
- 게임 방/방 멤버
- 레벨 경험치 ledger와 공개 랭킹
- Todo range
- 의료 장비 상세 조회
- 공개/관리자 배너

원칙:

- 재오픈 이후 schema 변경은 `server/src/main/resources/db/migration/V{버전}__{설명}.sql`로 관리한다.
- 엔티티 index metadata와 Flyway SQL column list를 함께 맞춘다.
- Oracle 기준으로 `IN` 절은 900개 이하 chunk를 우선한다.
- 정렬 기준이 있는 pageable query는 tie-breaker와 matching index를 함께 검토한다.

## 최근 검증 요약

최근 반복적으로 통과한 검증 범위:

- 백엔드: `.\gradlew.bat compileJava`
- 백엔드 targeted tests: chat, game, admin, board, comment, member/rank, queue, stats, facility, invest, streaming, todo
- 프론트 build: `npm.cmd run build`
- 프론트 smoke: `smoke:text-quality`, `smoke:api-errors`, `smoke:home-ui`, `smoke:chat-ui`, `smoke:boards-ui`, `smoke:facility-ui`, `smoke:admin-operations-ui`, `smoke:admin-anomalies-ui`, `smoke:las-vegas-ui`, `smoke:no-thanks-ui`, `smoke:tabletop-ui`

2026-06-03 투자 분석 추가 검증:

- 백엔드: `.\gradlew.bat compileJava`
- 백엔드 targeted tests: `.\gradlew.bat test --tests "community.invest.service.InvestPriceRiskCalculatorTest" --tests "community.invest.service.InvestStrategyBacktestCalculatorTest" --tests "community.invest.service.InvestPortfolioServiceTest" --tests "community.invest.controller.InvestAssistantControllerTest" --tests "community.invest.service.InvestOpinionEngineTest" --tests "community.invest.service.InvestAssistantKrResilienceTest" --tests "community.invest.service.InvestAssistantUsSupplementalDataTest"`
- 프론트: `npm.cmd run build`, `npm.cmd run smoke:invest-ui`, `npm.cmd run smoke:text-quality`

주의:

- sandbox 안에서는 Gradle wrapper distribution 다운로드가 막혀 첫 실행이 실패하는 경우가 있었다.
- wrapper 다운로드 실패는 코드 실패가 아니며, elevated retry가 가능했던 경우 targeted test와 compile은 통과했다.
- 문서만 수정한 경우에는 build/test 대신 UTF-8 표시와 markdown 구조를 확인한다.

## 변경 시 보고 형식

완료 보고에는 아래 항목을 포함한다.

- 변경 파일
- 사용자가 체감하는 영향
- 실행한 검증 명령
- API 영향: 있음/없음
- DB 영향: 있음/없음
- 설정 영향: 있음/없음
- 배포 영향: 있음/없음
- 문서 영향: 있음/없음

## 2026-06-03 게임 룸 업데이트

- Tabletop에 `6 nimmt!`와 `텔레스트레이션`을 추가했다.
- `6 nimmt!`는 104장/4행/66벌점 종료 규칙과 동시 선택, 행 선택, 비공개 손패 sanitizing을 서버에서 처리한다.
- 텔레스트레이션은 문장/그림/추측 릴레이와 공개 리플레이 단계를 서버 상태로 관리하며, 호스트가 종료하면 `GAME_STATE_JSON`을 `null`로 비워 그림/문장 데이터를 삭제한다.
- 미활동 방 정리는 기존 정책대로 `WAITING`, `PLAYING`, `FINISHED` 방을 1일 기준으로 삭제한다.
- 검증: `.\gradlew.bat test --tests "community.game.tabletop.service.SixNimmtRulesTest"`, `.\gradlew.bat test --tests "community.game.tabletop.service.TelestrationsRulesTest"`, `.\gradlew.bat compileJava`.

## 2026-06-03 포커 룰 업데이트

- Tabletop에 `poker` 게임 코드를 추가하고, 리밋 텍사스 홀덤 규칙을 서버 판정으로 구현했다.
- 방 규칙은 `SHORT` 100칩, `BASE` 200칩, `DEEP` 500칩 프리셋으로 시작 칩/블라인드를 선택한다.
- 1~8명 방을 지원하며, 혼자 시작하면 AI 봇 3명이 자동으로 채워진다.
- 서버는 홀카드 2장, 커뮤니티 카드, 블라인드, 체크/콜/레이즈/폴드/올인, 사이드팟 포함 핸드별 칩 정산, 최종 승자를 관리한다.
- 뷰어별 상태 sanitizing으로 본인 홀카드만 공개하고, 쇼다운/종료 시 필요한 카드만 공개한다.
- 검증: `.\gradlew.bat compileJava`, `.\gradlew.bat test --tests "community.game.tabletop.service.PokerRulesTest"`.

## 2026-06-03 최종 배포 검증 메모

- Lucky Plinko는 별도 화면/API로 노출하지 않고, 레거시 `/app/plinko` 진입은 `/app/poker`로 리다이렉트한다.
- 포커는 게임 허브 카드, Tabletop 포커 로비, 텍사스 홀덤/5장 드로우 선택, 내 족보/추천 판단 UX를 중심으로 유지한다.
- 검증: `.\gradlew.bat compileJava`, `.\gradlew.bat test`, `npm.cmd run smoke:all`, `npm.cmd run build`.
## 2026-06-03 live security deploy helper

- `server/scripts/prepare-live-security-deploy.ps1` prepares `C:/compose` for the hardened backend runtime.
- The script backs up `.env`, `docker-compose.yml`, and `nginx/nginx.conf` before writing.
- It fills missing strict runtime keys without printing secret values: CORS origins, JWT secret, MinIO/S3 credentials, Google OAuth, and Naver OAuth aliases.
- Google OAuth is recovered from existing env values or the currently deployed jar; if it cannot be recovered, the script stops instead of writing fake credentials.
- It also changes live compose MinIO credentials from hard-coded defaults to `.env` and passes strict backend env vars to both blue/green slots.
- Validation performed: PowerShell parser check and a disposable compose-root dry run with dummy credentials.

## 2026-06-04 6 nimmt realtime rule verification

- `6 nimmt!` row choice remains optional when several rows can accept the selected card; the backend rules engine applies the closest-row placement when the client submits only the card.
- Sanitized viewer state now has regression coverage for hiding already selected cards from the viewer hand before every player reveals.
- Verification: `.\gradlew.bat test --tests "community.game.tabletop.service.SixNimmtRulesTest"` and `.\gradlew.bat compileJava` passed.
- API impact: none. DB impact: none. Deployment impact: frontend bundle refresh and compose restart only.
