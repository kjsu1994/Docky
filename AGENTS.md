# CommunityServer Agent Playbook

## 경로

- 서버 저장소: `C:\Users\honeybadger\Desktop\ctfmon_project\CommunityServer`
- 백엔드 루트: `CommunityServer\server`
- 클라이언트 저장소: `C:\Users\honeybadger\Desktop\ctfmon_project\client`
- 운영 compose: `C:\compose`
- 운영 도메인: `https://docky.co.kr`

## 작업 원칙

- 요청 범위 밖의 기능, 리팩터링, 문서 추가를 하지 않는다.
- 기존 패키지 구조, 네이밍, API 응답 형식, 권한 모델을 우선한다.
- API/DB/배포 영향이 불확실하면 구현 전에 확인한다.
- 사용자 변경으로 보이는 파일은 되돌리지 않는다.
- 시크릿, 운영 자격 증명, 배포 파일은 명시 요청 없이 수정하지 않는다.
- 목표는 현재 운영중인 다른 대규모서비스에 준하는 수준의 서비스 운영이므로 성능, 속도, 신뢰성, 사용자편의 외에도 다양한 관점에서 높은 구현을 제공하도록 고려한다.
  Behavioral guidelines to reduce common LLM coding mistakes. Merge with project-specific instructions as needed.

Tradeoff: These guidelines bias toward caution over speed. For trivial tasks, use judgment.

1. Think Before Coding
   Don't assume. Don't hide confusion. Surface tradeoffs.

Before implementing:

State your assumptions explicitly. If uncertain, ask.
If multiple interpretations exist, present them - don't pick silently.
If a simpler approach exists, say so. Push back when warranted.
If something is unclear, stop. Name what's confusing. Ask.
2. Simplicity First
   Minimum code that solves the problem. Nothing speculative.

No features beyond what was asked.
No abstractions for single-use code.
No "flexibility" or "configurability" that wasn't requested.
No error handling for impossible scenarios.
If you write 200 lines and it could be 50, rewrite it.
Ask yourself: "Would a senior engineer say this is overcomplicated?" If yes, simplify.

3. Surgical Changes
   Touch only what you must. Clean up only your own mess.

When editing existing code:

Don't "improve" adjacent code, comments, or formatting.
Don't refactor things that aren't broken.
Match existing style, even if you'd do it differently.
If you notice unrelated dead code, mention it - don't delete it.
When your changes create orphans:

Remove imports/variables/functions that YOUR changes made unused.
Don't remove pre-existing dead code unless asked.
The test: Every changed line should trace directly to the user's request.

4. Goal-Driven Execution
   Define success criteria. Loop until verified.

Transform tasks into verifiable goals:

"Add validation" → "Write tests for invalid inputs, then make them pass"
"Fix the bug" → "Write a test that reproduces it, then make it pass"
"Refactor X" → "Ensure tests pass before and after"
For multi-step tasks, state a brief plan:

1. [Step] → verify: [check]
2. [Step] → verify: [check]
3. [Step] → verify: [check]
   Strong success criteria let you loop independently. Weak criteria ("make it work") require constant clarification.

These guidelines are working if: fewer unnecessary changes in diffs, fewer rewrites due to overcomplication, and clarifying questions come before implementation rather than after mistakes.

## README 규칙

`README.md`는 서버 API 문서로만 관리한다.

- 포함: API 그룹과 endpoint, 인증/권한/오류 계약, Swagger/OpenAPI 위치, DB/Flyway 기준, 실행/검증 명령
- 제외: 날짜별 작업 로그, PR 요약, 회고, 인수인계, 임시 TODO, 검증 이력 누적, 구현 과정 설명, 프론트 화면 설명
- API 계약이 바뀐 경우에만 관련 endpoint 설명을 갱신한다.
- 세부 요청/응답 스키마는 README에 복사하지 않고 OpenAPI를 기준으로 한다.

## API와 DB

- API 단일 기준은 OpenAPI다.
- JSON 필드는 `spring.jackson.property-naming-strategy: SNAKE_CASE` 기준으로 `snake_case`를 우선한다.
- 오류 응답은 `status`, `code`, `message` 형식을 유지한다.
- 권한/인증/정합성/트랜잭션/외부 API 키가 관련되면 백엔드에서 검증한다.
- 운영 DB는 Oracle 기준이다.
- 스키마 변경은 Flyway로 관리하고 파일은 `server/src/main/resources/db/migration/V{version}__{description}.sql` 형식을 쓴다.
- `ddl-auto`에 기대어 운영 스키마를 바꾸지 않는다.

## 검증

```powershell
cd server
.\gradlew.bat compileJava
.\gradlew.bat test
.\gradlew.bat bootJar
```

- 최소 기준은 `compileJava` 성공이다.
- 변경 범위에 맞는 테스트를 실행한다.
- 테스트를 실행하지 못하면 이유를 보고한다.

## 완료 보고

- 변경 파일
- 사용자 영향
- 검증 결과
- API/DB/설정/배포/문서 영향: 있음/없음

## 스킬

- 기본 작업: `skills/community-server-preflight/SKILL.md`
- 코드 리뷰: `skills/community-server-code-review/SKILL.md`
