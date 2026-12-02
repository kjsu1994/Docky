---
name: community-server-preflight
description: Standard workflow for CommunityServer backend tasks in the server Gradle project. Trigger on feature implementation, bug fix, code review, release-safe patch, 백엔드 수정, 버그 수정, 리뷰 요청, compile/test 검증, README 업데이트.
---

# Community Server 사전 점검

## 작업 절차
1. 범위, 대상 모듈, 완료 조건을 먼저 확정한다.
2. `server/src`에서 영향 파일을 식별한다.
3. 최소 범위로 정확하게 수정한다.
4. 코드 변경 시 핵심 로직/주의사항 주석을 한글로 작성한다.
5. `server`에서 `.\gradlew.bat compileJava`로 검증한다.
6. 동작 영향이 있으면 관련 테스트를 실행한다.
7. 실행한 명령과 변경사항을 `README.md`에 반영한다.
8. 변경 파일과 실행 명령 결과를 함께 보고한다.
9. API 계약 변경, 에러코드 변경, 마이그레이션 필요 여부를 별도 항목으로 보고한다.
10. 엔티티 추가/수정이 포함되면 Flyway SQL(`V{버전}__{설명}.sql`)을 함께 생성한다.
11. API 변경 시 OpenAPI 명세와 `docs/API_CHANGE_CHECKLIST.md`를 함께 갱신/점검한다.

## 프롬프트 Prefix 규칙
- 반복 작업은 아래 고정 Prefix를 먼저 두고, 가변 요구사항을 뒤에 붙여 요청한다.
- 권장 Prefix 예시:
  - "Context: CommunityServer backend(Spring Boot, Oracle, docker compose). Goal: 최소 변경으로 안전하게 구현. Constraints: 한글 주석, README 업데이트, 테스트 후 Oracle 복구 확인."
- Prefix는 유지하고, 작업별 변수(대상 파일/요구사항)만 바꿔 재사용한다.

## 경량 Evals 루프
- 변경 전 최소 1개 기준 시나리오를 정한다(예: 로그인 성공, 권한 체크).
- 변경 후 동일 시나리오를 다시 실행해 회귀 여부를 확인한다.
- 실패 시 원인/재시도/보류를 짧게 기록하고, 통과 시 결과를 보고에 포함한다.

## 규칙 문서 갱신 절차
1. 규칙 문서 변경 필요 사유를 한 줄로 명확히 정리한다.
2. 사용자에게 변경 사유와 영향 범위를 먼저 공유한다.
3. `AGENTS.md`, 관련 `SKILL.md`, `README.md`를 함께 갱신한다.
4. 서로 충돌하는 문구가 없는지 확인하고 결과를 보고한다.

## 기본 명령
다음 명령을 기본으로 사용한다:

```powershell
cd server
.\gradlew.bat compileJava
.\gradlew.bat test
```

작은 변경에서는 `test`를 선택적으로 실행하되, 실행 여부와 결과는 항상 명시한다.

## 가드레일
- 명시 요청이 없으면 기존 API 계약을 유지한다.
- 작업과 무관한 리팩터링은 피한다.
- 에러 처리 패턴은 기존 코드와 일관되게 유지한다.
- docker compose 운영과 향후 도메인 배포를 고려해 환경 의존 코드를 최소화한다.
- DB 변경은 마이그레이션 스크립트 우선으로 처리하고 롤백 경로를 함께 준비한다.
- 핵심 퍼널 이벤트(가입/로그인/핵심 기능)의 로깅 영향이 있으면 함께 반영한다.

## 환경 설정 반영 규칙
- `application.yml`, `application-api-key.yml`, `application-test.yml`을 먼저 확인하고 구현 방향을 정한다.
- Oracle 사용 시 예약어 테이블/컬럼명은 피하고, 엔티티 매핑 이름을 명시적으로 관리한다.
- Oracle PK는 시퀀스 전략을 기본 검토 대상으로 두고, ID 생성 전략 변경 시 기존 데이터 영향도를 확인한다.
- Redis/DB 호스트는 docker compose(`redis`, `oracle`)와 테스트(`localhost`, H2) 차이를 분리해 처리한다.
- 비밀키/외부 API 키는 코드에 하드코딩하지 않고 설정 주입 기반으로 사용한다.
- H2 테스트는 `application-test.yml`/테스트 프로파일에서만 사용하고, 기본 `application.yml` Oracle 설정은 유지한다.
- 테스트 종료 전에 기본 프로파일 로그인 가능 상태(Oracle datasource + 운영 보안 설정) 복구 여부를 점검한다.
