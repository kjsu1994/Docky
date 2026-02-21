# API Change Checklist

## 1) Contract First
- [ ] OpenAPI 명세 먼저 확정 또는 동시 수정
- [ ] endpoint/method/path/query/body/response 타입 명확화
- [ ] 에러코드(`status`, `code`, `message`) 규약 준수

## 2) Frontend Alignment
- [ ] 프론트 영향 화면 식별
- [ ] 성공/실패/권한없음/빈데이터 예시 제공
- [ ] 하위 호환 불가 변경 시 유예/버전 전략 명시

## 3) Backend Safety
- [ ] 인증/권한 영향 점검
- [ ] DB 영향(Flyway SQL 필요 여부) 점검
- [ ] 설정 영향(`application*.yml`) 점검

## 4) Verification
- [ ] compile/test 통과
- [ ] 스모크 테스트(로그인/권한/핵심 API)
- [ ] README 운영 메모 업데이트

## 5) Handover
- [ ] PR 템플릿 작성 완료
- [ ] 릴리즈 노트 초안 반영
