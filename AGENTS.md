# CommunityServer 에이전트 플레이북

## 1. Think Before Coding

**Don't assume. Don't hide confusion. Surface tradeoffs.**

Before implementing:
- State your assumptions explicitly. If uncertain, ask.
- If multiple interpretations exist, present them - don't pick silently.
- If a simpler approach exists, say so. Push back when warranted.
- If something is unclear, stop. Name what's confusing. Ask.

## 2. Simplicity First

**Minimum code that solves the problem. Nothing speculative.**

- No features beyond what was asked.
- No abstractions for single-use code.
- No "flexibility" or "configurability" that wasn't requested.
- No error handling for impossible scenarios.
- If you write 200 lines and it could be 50, rewrite it.

Ask yourself: "Would a senior engineer say this is overcomplicated?" If yes, simplify.

## 3. Surgical Changes

**Touch only what you must. Clean up only your own mess.**

When editing existing code:
- Don't "improve" adjacent code, comments, or formatting.
- Don't refactor things that aren't broken.
- Match existing style, even if you'd do it differently.
- If you notice unrelated dead code, mention it - don't delete it.

When your changes create orphans:
- Remove imports/variables/functions that YOUR changes made unused.
- Don't remove pre-existing dead code unless asked.

The test: Every changed line should trace directly to the user's request.

## 0) 작업경로
- 서버는 현재경로 : C:\Users\honeybadger\Desktop\ctfmon_project\CommunityServer
- 프론트엔드 경로 : C:\Users\honeybadger\Desktop\ctfmon_project\client\api-client-ui
- docker-compose 경로 : C:\compose
- 배포 도메인 : https://ctfmon.shop

## 1) 작업 범위
- 기본 코드베이스는 `server` (Spring Boot 백엔드)다.
- 기본 목표는 요청 기능을 안전하게 반영하고, 기존 동작 안정성을 유지하며, 검증 가능한 결과를 보고하는 것이다.

## 2) 환경 기준
- OS/Shell: Windows + PowerShell
- Java/Gradle 프로젝트 루트: `server`
- Frontend 소스 루트: `C:/Users/honeybadger/Desktop/ctfmon_project/client`
- 기본 컴파일 명령:
  - `cd server`
  - `.\gradlew.bat compileJava`
- 기본 테스트 명령:
  - `cd server`
  - `.\gradlew.bat test`
- 빌드 산출물 명령:
  - `cd server`
  - `.\gradlew.bat bootJar`
- 프론트 기본 빌드 명령:
  - `cd C:/Users/honeybadger/Desktop/ctfmon_project/client`
  - `npm run build`

## 3) 완료 기준 (DoD)
- 요청된 동작이 구현되어야 한다.
- `server`에서 `.\gradlew.bat compileJava`가 성공해야 한다.
- 변경 범위에 맞는 테스트를 실행하거나, 테스트 미실행 사유를 명확히 남겨야 한다.
- 변경 파일 목록과 검증 결과를 함께 보고해야 한다.
- 모든 실행 명령 이후 `README.md`에 관련 변경/운영 메모를 최신화해야 한다.

## 3-1) 착수 기준 (DoR)
- 아래 항목이 비어 있으면 대규모 구현을 시작하지 않는다.
  - 목표와 범위
  - 완료 조건(Acceptance Criteria)
  - API/DB/배포 영향 여부
- 불명확하면 구현 전에 질문으로 기준을 확정한다.

## 4) 코딩 규칙
- 기존 패키지 구조와 네이밍 규칙을 유지한다.
- 요청 없는 대규모 리팩터링은 피한다.
- 요청으로 계약 변경이 명시되지 않았다면 기존 API 호환성을 유지한다.
- 코드 변경 시 핵심 로직/주의사항 주석은 한글과 영어혼합으로 작성한다.
- UI 액션(버튼/폼 제출/상태 변경)은 사용자 피드백을 기본 제공한다. (예: 처리중 로딩, 성공/실패 메시지, 중복 클릭 방지)
- API payload 네이밍 규칙: 백엔드 `application.yml`이 `jackson.property-naming-strategy: SNAKE_CASE`이면 요청/응답 JSON 필드는 snake_case를 기본으로 사용한다. (호환 alias가 없는 DTO는 camelCase 사용 금지)
- DB 쿼리는 축약 기법보다 가독성과 명시성을 우선한다.
- DB 문법은 표준 SQL(ANSI SQL) 호환을 우선하고, 특정 DB 전용 문법은 불가피한 경우에만 최소 범위로 사용한다.
- DB 전용 문법을 사용할 때는 이유와 대체 가능성을 주석/마이그레이션 메모에 남겨, 향후 DB 전환(MySQL/PostgreSQL 등) 비용을 낮춘다.
- 공통 재사용 모듈은 `common` 폴더 하위에 작성한다.
  - 백엔드 공통 로직: `server/src/main/java/community/common/**`
  - 프론트 공통 컴포넌트: `client/api-client-ui/src/common/**`

## 5) 배포 고려사항
- 현재 docker compose 환경 동작을 기본 전제로 구현한다.
- 실제 운영 도메인은 `https://ctfmon.shop/`이며, 도메인 운영 환경을 기준으로 경로, URL, CORS, 프록시 헤더 처리를 유지/확장 가능하게 관리한다.
- 로컬 전용 하드코딩(절대 경로, 고정 호스트, 임시 토큰)은 지양한다.

## 5-1) YML 기반 코딩 체크포인트
- DB는 Oracle(`Oracle12cDialect`) 기준으로 작성한다.
- Oracle 예약어를 엔티티/테이블/컬럼명으로 쓰지 않는다. 불가피하면 `@Table`, `@Column`으로 명시하고 이름 충돌을 회피한다.
- Oracle은 시퀀스 기반이 안정적이므로 PK 전략은 `SEQUENCE` 우선으로 검토한다.
- 대용량 텍스트/파일 메타데이터는 Oracle LOB(CLOB/BLOB) 특성을 고려해 지연 로딩/조회 범위를 제한한다.
- `spring.jpa.hibernate.ddl-auto=update`는 로컬/개발 편의 설정으로 간주하고, 스키마 변경은 마이그레이션 방식 우선으로 설계한다.
- docker compose 네트워크 기준 호스트(`oracle`, `redis`)와 로컬 테스트 호스트(`localhost`) 차이를 코드/설정에서 분리한다.
- `spring.profiles.include=api-key` 구조를 유지하고, 비밀키/외부 API 키는 코드 하드코딩 대신 환경변수/시크릿 주입 방식으로 우선 처리한다.
- JWT/외부 API/S3 설정값은 환경별로 달라질 수 있으므로 상수 박제 대신 설정 바인딩 클래스로 관리한다.

## 5-2) 테스트 DB 전환 안전 규칙
- 테스트를 위해 H2를 사용할 때 `application.yml`의 기본 Oracle 설정을 직접 바꾸지 않는다.
- 테스트 DB 변경은 `application-test.yml` 또는 테스트 전용 프로파일/오버라이드로 처리한다.
- 테스트 종료 전 아래 복구 검증을 수행한다.
  - 기본 실행 프로파일에서 datasource가 Oracle(`oracle`, `Oracle12cDialect`)인지 확인
  - 로그인 관련 설정(JWT/보안 설정)이 테스트용 더미로 남아있지 않은지 확인
- 설정 파일을 건드린 경우 작업 보고에 “복구 확인 결과”를 반드시 포함한다.

## 5-3) 마이그레이션/릴리즈 규칙
- DB 스키마 변경은 `ddl-auto`에 의존하지 않고 마이그레이션 스크립트 기반으로 관리한다.
- 마이그레이션 파일은 버전 규칙을 지키고, 롤백/복구 방법을 함께 남긴다.
- Flyway 파일명 규칙은 `V{버전}__{설명}.sql` 형식을 사용한다.
- 엔티티 추가/수정 요청이 있으면 Flyway SQL 생성까지 기본 작업 범위로 포함한다.
- 릴리즈 전 체크리스트(빌드, 테스트, 설정 차이, 롤백 경로)를 확인한 뒤 배포한다.
- 릴리즈 후 핵심 기능(로그인/권한/주요 API) 스모크 테스트 결과를 기록한다.

## 5-4) API 계약/에러코드 규칙
- API 요청/응답 필드 변경(이름, 타입, 필수 여부)은 계약 변경으로 간주하고 사전 공유한다.
- 하위 호환 불가 변경은 대체 경로(버전 분리/유예 기간)를 먼저 제시한다.
- 신규 에러코드는 기존 형식(`code`, `message`, `status`)을 따르고 중복을 피한다.
- 에러코드 추가/변경 시 프론트 영향과 사용자 메시지 정책을 함께 점검한다.
- API 단일 소스는 OpenAPI로 유지하고, README는 개요/운영 정책 중심으로 관리한다.
- API 변경 시 PR 템플릿과 `docs/API_CHANGE_CHECKLIST.md`를 함께 확인한다.
- 계약 충돌 우선순위:
  - 데이터 스키마/필수값/권한/에러코드 해석은 OpenAPI 우선
  - 화면 구성/카피/동선 의도는 UI Contract 우선
  - 두 문서가 충돌하면 구현 전에 충돌 내용을 보고하고 확정 후 진행

## 5-5) 이벤트 로깅/장애 공지 규칙
- 핵심 퍼널 이벤트(가입, 로그인, 게시글 작성, 결제/전환 대상 기능)는 추적 포인트를 정의하고 유지한다.
- 도메인 배포를 고려해 `X-Forwarded-For`, origin, callback URL 관련 로그를 점검 가능하게 남긴다.
- 장애 발생 시 공지 템플릿(현상, 영향 범위, 임시 대응, 다음 공지 시점)으로 커뮤니케이션한다.

## 6) 안전 규칙
- 시크릿/인프라 자격 증명은 수정하지 않는다.
- 작업과 무관한 파일은 삭제하지 않는다.
- 명시 요청 없는 파괴적 git 명령은 실행하지 않는다.
- 예상치 못한 외부 변경을 발견하면 중단 후 확인한다.
- AI가 생성한 코드라도 기본적으로 신뢰하지 않고, 리뷰/테스트를 거쳐 반영한다.

## 6-1) AI 코드 게이트
- 코드 생성 후 반드시 다음을 점검한다.
  - 컴파일/테스트 통과
  - 보안/권한/입력검증 누락 여부
  - 운영 설정(Oracle, Redis, JWT, profile) 충돌 여부
- 게이트를 통과하지 못하면 코드 반영 대신 수정 또는 롤백한다.

## 7) 요청 접수 규칙
- 구현/리뷰 요청은 `TASK_REQUEST_TEMPLATE.md` 형식을 우선 사용한다.
- 요구사항이 모호하면 대규모 수정 전에 완료 기준을 먼저 확정한다.

## 7-3) FE/BE 책임 분리 판단 규칙
- 새 기능 요청 시 구현 전에 아래 기준으로 FE/BE 위치를 먼저 판단한다.
  - 백엔드 우선:
    - 권한/인증/보안 검증이 필요한 경우
    - 데이터 정합성, 트랜잭션, 동시성 제어가 필요한 경우
    - 외부 API 키/시크릿이 필요한 경우
    - 여러 클라이언트(웹/앱)에서 공통으로 써야 하는 규칙인 경우
  - 프론트엔드 우선:
    - 화면 표현/상태 전환/입력 UX 중심 기능인 경우
    - 서버 진실값을 바꾸지 않는 정렬/필터/포맷팅인 경우
    - 클라이언트 단 인터랙션/애니메이션/폼 가이드인 경우
  - 분리 구현:
    - 백엔드가 규칙/검증/계산 결과를 제공하고 프론트가 표현/상호작용을 담당
- 판단 결과는 작업 시작 전에 한 줄로 보고한다. (예: \"BE 70 / FE 30, 이유: 권한+정합성\")

## 7-2) 변경 영향표 규칙
- 구현/리뷰 결과에는 아래 영향표를 포함한다.
  - API 영향: 있음/없음
  - DB 영향: 있음/없음
  - 설정 영향(`application*.yml`): 있음/없음
  - 배포 영향(docker compose/도메인): 있음/없음
  - 문서 영향(README/AGENTS/SKILL): 있음/없음

## 7-1) 규칙 문서 변경 관리
- 개발/테스트 중 아래 상황이 발생하면 규칙 문서 변경을 검토한다.
  - 반복적으로 같은 실수가 발생하는 경우
  - 환경 차이(로컬/docker compose/배포)로 재현 이슈가 생기는 경우
  - 기존 규칙이 현재 코드/설정(`application*.yml`)과 충돌하는 경우
  - 리뷰에서 같은 지적이 2회 이상 반복되는 경우
- 규칙 문서를 변경할 때는 먼저 변경 이유와 영향 범위를 사용자에게 알린다.
- 변경 시 `AGENTS.md`, 관련 `SKILL.md`, `README.md`를 함께 맞춰 불일치가 없게 유지한다.
- 변경 후에는 다음 항목을 보고한다.
  - 왜 바꿨는지
  - 어떤 파일을 바꿨는지
  - 어떤 리스크를 줄이는지

## 7-4) 대화 인수인계 규칙
- 긴 작업을 새 대화로 넘길 때 `HANDOFF_TEMPLATE.md` 형식으로 요약을 남긴다.
- 인수인계에는 목표, 결정사항, 주요 경로, 남은 작업, 리스크를 포함한다.

## 8) 비구현 질문 응답 규칙
- 사용자가 "구현 요청"이 아닌 의견/의사결정 질문을 하면 아래 4개 관점으로 각각 의견을 제시한다.
  - 15년차 이상 백엔드 개발자 관점
  - 15년차 이상 프론트엔드 개발자 관점
  - 15년차 이상 프로젝트 기획자 관점
  - 15년차 이상 마케터 관점
- 관점별 의견을 바탕으로 짧은 의논/조율 과정을 요약하고, 최종 제안안을 제시한다.
- 최종 의사결정 권한은 사용자에게 있음을 명시한다.

## 9) 스킬
- 기본 프로젝트 스킬: `skills/community-server-preflight/SKILL.md`
- 백엔드 구현/버그수정/리뷰 작업에 이 스킬을 우선 적용한다.
- 코드리뷰 전용 스킬: `skills/community-server-code-review/SKILL.md`
- 리뷰 요청 시에는 코드리뷰 스킬을 적용해 이슈를 심각도 순으로 보고한다.
