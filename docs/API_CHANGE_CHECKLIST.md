# API Change Checklist

## 1) Contract First
- [ ] OpenAPI 명세를 먼저 확정하거나 동시에 수정
- [ ] endpoint / method / path / query / body / response 변경점을 명확히 정리
- [ ] 에러코드(`status`, `code`, `message`) 규약 유지 여부 확인

## 2) Frontend Alignment
- [ ] 프론트 영향이 있으면 화면/상태/문구 변경 범위를 공유
- [ ] 성공 / 실패 / 권한없음 / 빈데이터 UI 시나리오 제공 여부 확인
- [ ] 하위 호환 불가 변경이면 유예 기간 또는 버전 분리 계획 명시

## 3) Backend Safety
- [ ] 인증 / 권한 / 입력검증 영향 여부 확인
- [ ] DB 영향(Flyway SQL 필요 여부) 확인
- [ ] 설정 영향(`application*.yml`) 확인

## 4) Verification
- [ ] compile / test 수행 또는 미실행 사유 기록
- [ ] 스모크 테스트 범위 확인(로그인 / 권한 / 핵심 API)
- [ ] README 운영 메모 업데이트

## 5) Handover
- [ ] PR 템플릿 작성 완료
- [ ] 릴리즈 노트 초안 반영

## 2026-06-04 Applied Notes

- [x] Added `/game/video/{game-code}/rooms/**` REST APIs for Good_ETC video game rooms and `V4__create_video_game_rooms.sql` for Oracle sequence/table metadata.
- [x] Added `/pub/game/video/{gameCode}/room/{roomId}/signal` and `/sub/game/video/{gameCode}/room/{roomId}/signal` STOMP relay channels. The backend resolves sender identity from JWT and verifies room membership before broadcasting.
- [x] STOMP subscription authorization now includes video game state and signal destinations; WebSocket message size limit is 512KB for transient game snapshots.
- [x] Verification: `.\gradlew.bat compileJava` passed.
