---
name: community-server-code-review
description: Code review workflow for CommunityServer backend changes. Trigger on review requests, PR checks, regression-risk inspection, test-gap analysis, 버그 위험 점검, 회귀 검토, 리뷰 요청.
---

# Community Server 코드리뷰

## 리뷰 절차
1. 변경 범위와 의도를 먼저 확인한다.
2. 동작 회귀 가능성이 높은 부분부터 우선 점검한다.
3. API 계약, 예외 처리, 권한 처리, 데이터 정합성을 확인한다.
4. 테스트 커버리지와 누락된 시나리오를 점검한다.
5. `README.md` 반영 누락 여부를 확인한다.
6. 이슈를 심각도 순서로 정리해 보고한다.

## 우선 점검 항목
- 권한 검증 누락 (`@AuthenticationPrincipal`, 역할 조건, 작성자 검증)
- 입력 검증 누락 (`@Valid`, 파라미터 범위, null 처리)
- 트랜잭션 경계 문제 (부분 성공, 롤백 누락)
- N+1/불필요 조회 등 성능 저하 가능성
- API 응답 스키마 변경으로 인한 호환성 리스크
- docker compose 및 향후 도메인 배포 시 설정 충돌 가능성
- Oracle 예약어 충돌 가능 테이블/컬럼명 사용 여부
- Oracle/H2 환경 차이로 인한 쿼리/DDL 동작 불일치 가능성
- 테스트 편의를 위해 `application.yml`이 H2/더미 설정으로 오염되지 않았는지 여부
- 설정 파일(`application*.yml`)과 코드 상수 하드코딩 불일치 여부
- `AGENTS.md`/`SKILL.md`/`README.md` 규칙 간 불일치 여부
- 최근 변경된 운영 규칙이 실제 구현/테스트 절차에 반영되었는지 여부
- DB 스키마 변경이 마이그레이션 없이 코드/ddl-auto에만 의존하지 않았는지 여부
- API 계약 변경이 프론트 영향 및 호환성 계획과 함께 제시되었는지 여부
- 신규/변경 에러코드가 기존 응답 규약과 일치하는지 여부
- 핵심 퍼널 이벤트 로깅 누락 또는 장애 공지 기준 누락 여부

## 결과 보고 형식
- Findings 먼저 제시한다.
- 각 항목은 `심각도 / 파일 경로 / 문제 / 영향` 순서로 작성한다.
- Findings가 없으면 없다고 명시하고, 남은 테스트 리스크를 짧게 덧붙인다.
