# Docky CommunityServer API

Docky 백엔드 API 서버입니다. Spring Boot 기반으로 인증, 커뮤니티, 채팅, 게임, 시설 검색, 투자 도구, 통계, 스트리밍, 관리자 운영 API를 제공합니다.

이 README는 GitHub 메인에 표시되는 API 개요 문서입니다. 날짜별 작업 로그, 검증 명령 누적 기록, 임시 운영 메모, PR 요약은 이 파일에 남기지 않습니다. 상세 요청/응답 스키마는 실행 중인 OpenAPI 문서를 기준으로 확인합니다.

## API 문서 기준

- Swagger UI: `http://localhost:8080/swagger-ui/index.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`
- 로컬 백엔드 기본 URL: `http://localhost:8080`
- 운영 도메인: `https://docky.co.kr`
- 프론트엔드 프록시: 브라우저 요청 `/api/*`는 백엔드 `/*`로 rewrite됩니다.

## 공통 계약

- 인증 헤더: `Authorization: Bearer {accessToken}`
- 토큰 재발급: `POST /auth/reissue`
- 로그아웃: `POST /members/logout`
- JSON 필드명: 백엔드 Jackson 설정 기준 `snake_case`
- 표준 오류 응답: `status`, `code`, `message`
- 주요 페이지네이션 헤더: `X-Total-Count`, `X-Total-Pages`, `X-Page-Number`, `X-Page-Size`
- 기본 권한: `ROLE_USER`, `ROLE_ADMIN`, `ROLE_MASTER`
- WebSocket/STOMP endpoint: `/ws/chat`

## 런타임 구성

- Java 11
- Spring Boot 2.7.9
- Spring Security + JWT + OAuth2
- Spring Data JPA, Querydsl, Flyway
- Oracle 기본 프로파일, H2 테스트 프로파일
- Redis
- MinIO/S3 호환 스토리지
- STOMP WebSocket
- FFmpeg 기반 스트리밍 처리

## 인증과 회원

| 기능 | 주요 API |
| --- | --- |
| 회원가입 | `POST /members` |
| 이메일 중복 확인 | `GET /members/check-email` |
| 이메일 인증 | `POST /members/email-verification/send`, `POST /members/email-verification/confirm` |
| 로그인 | `POST /members/login` |
| OAuth2 로그인 | `/oauth2/authorization/google`, `/oauth2/authorization/naver`, `/login/oauth2/code/{registrationId}` |
| 내 정보 | `GET /members` |
| 회원 수정 | `PATCH /members/{member-id}` |
| 프로필 이미지 | `POST /members/uploadProfile` |
| 회원 탈퇴 | `DELETE /members`, `POST /members/withdraw/reauth` |
| 랭킹 | `GET /members/levelRanks`, `GET /members/level`, `GET /members/level/history` |
| 제재 해제 요청 | `POST /sanctions/release-request` |

## 대기열

| 기능 | 주요 API |
| --- | --- |
| 대기열 진입 | `POST /queue/join` |
| 대기 상태 조회 | `GET /queue/status` |
| 대기열 이탈 | `DELETE /queue/leave` |

`/api/queue/*` 경로도 호환용으로 허용됩니다.

## 게시판, 댓글, 파일

| 기능 | 주요 API |
| --- | --- |
| 게시글 목록 | `GET /boards` |
| 최신 게시글 | `GET /boards/latest` |
| 게시글 랭킹 | `GET /boards/rankBoards` |
| 게시글 상세 | `GET /boards/{board-id}` |
| 내 게시글 | `GET /boards/myBoards` |
| 게시글 작성 | `POST /boards` |
| 게시글 수정 | `PATCH /boards/{board-id}` |
| 게시글 삭제 | `DELETE /boards/{board-id}` |
| 게시글 좋아요 | `POST /boards/{board-id}/Like` |
| 첨부 파일 삭제 | `DELETE /boards/{board-id}/files/{file-id}` |
| 첨부 파일 다운로드 | `GET /file/{file-id}` |
| 이미지 업로드 | `POST /image/upload` |
| 이미지 조회 | `GET /image/view` |
| 댓글 목록 | `GET /comments` |
| 댓글 상세 | `GET /comments/{comment-id}` |
| 댓글 작성 | `POST /comments` |
| 댓글 수정 | `PATCH /comments/{comment-id}` |
| 댓글 삭제 | `DELETE /comments/{comment-id}` |
| 댓글 좋아요 | `POST /comments/{comment-id}/Like` |
| 신고 | `POST /reports`, `GET /reports/my` |

## 채팅과 AI

| 기능 | 주요 API |
| --- | --- |
| 채팅방 목록 | `GET /chat/rooms` |
| 채팅방 생성 | `POST /chat/room` |
| AI 채팅방 생성 | `POST /chat/ai/room` |
| 메시지 목록 | `GET /chat/room/{roomId}/messages` |
| 채팅방 멤버 | `GET /chat/room/{roomId}/members` |
| 읽음 처리 | `PATCH /chat/room/{roomId}/read` |
| 멤버 초대 | `POST /chat/room/{roomId}/invite` |
| 채팅방 나가기 | `DELETE /chat/room/{roomId}/leave` |
| 채팅 파일 업로드 | `POST /chat/room/{roomId}/file` |
| 채팅 파일 보기/다운로드 | `GET /chat/file/view`, `GET /chat/file/download` |
| AI 단일 질문 | `POST /ai/chat` |

STOMP 메시지:

- 일반 채팅 전송: `/pub/chat/message`
- 일반 채팅 구독: `/sub/chat/room/{roomId}`
- 게임 채팅 전송: `/pub/game/{gameCode}/room/{roomId}/chat`
- 게임 채팅 조회: `GET /game/{gameCode}/rooms/{roomId}/chat/messages`

## 게임

공통 룸 플로우는 방 생성, 목록, 내 방, 참가, 코드 참가, 퇴장, 설정 변경, 준비, 시작, 강제 종료, 재대결, 상태 조회로 구성됩니다.

| 영역 | 주요 API |
| --- | --- |
| 공통 보드게임 변형 | `GET /game/{game-code}/variants` |
| 공통 보드게임 룸 | `/game/{game-code}/rooms*` |
| 공통 보드게임 액션 | `POST /game/{game-code}/rooms/{roomId}/actions` |
| Las Vegas | `/game/las-vegas/rooms*` |
| No Thanks | `/game/no-thanks/rooms*` |
| Good_ETC 비디오 게임 목록 | `GET /game/video/games` |
| Good_ETC 비디오 게임 룸 | `/game/video/{game-code}/rooms*` |

STOMP 메시지:

- 공통 보드게임 액션: `/pub/game/{gameCode}/{roomId}/action` 또는 REST action API
- Las Vegas 액션: `/pub/game/las-vegas/{roomId}/action`
- No Thanks 액션: `/pub/game/no-thanks/{roomId}/action`
- Good_ETC 신호: `/pub/game/video/{gameCode}/room/{roomId}/signal`
- 구독 경로는 `/sub/game/...` 형식을 사용하며 서버가 방 멤버십을 검증합니다.

## 시설, 위치, 생활 도구

| 기능 | 주요 API |
| --- | --- |
| 주소 자동완성 | `GET /addresses/suggest` |
| 주소 좌표 변환 | `GET /addresses/geocode` |
| 주변 장소 | `GET /places/nearby` |
| 만남 장소 최적화 | `POST /optimizer/optimize` |
| 주차장 | `GET /parking/lots` |
| 화장실 | `GET /restrooms/lots` |
| 도서관 | `GET /libraries/lots` |
| 의료기관 | `GET /medical/lots`, `GET /medical/lots/{medicalLotId}` |
| 대피소 | `GET /bunkers/lots` |
| Todo | `GET /todos`, `POST /todos`, `PATCH /todos/{todo-id}`, `DELETE /todos/{todo-id}` |

## 뉴스와 투자

| 기능 | 주요 API |
| --- | --- |
| 뉴스 검색 | `GET /news` |
| 투자 분석 v1 | `GET /invest/analysis` |
| 투자 분석 v2 | `GET /invest/analysis/v2` |
| 투자 분석 v3 | `GET /invest/analysis/v3` |
| 투자 차트 | `GET /invest/chart` |
| 종목 제안 | `GET /invest/symbols/suggest` |
| 포트폴리오 | `GET /invest/portfolio`, `POST /invest/portfolio`, `PATCH /invest/portfolio/{item-id}`, `DELETE /invest/portfolio/{item-id}` |

외부 연동은 Naver, DART, KIS, SEC EDGAR 설정을 사용합니다. 운영 키는 코드에 넣지 않고 환경변수로 주입합니다.

## 스트리밍

| 기능 | 주요 API |
| --- | --- |
| 공개 영상 목록 | `GET /streaming/videos` |
| 영상 상세 | `GET /streaming/videos/{video-id}` |
| 재생 정보 | `GET /streaming/videos/{video-id}/play` |
| HLS playlist | `GET /streaming/videos/{video-id}/playlist.m3u8`, `GET /streaming/videos/{video-id}/hls/index.m3u8` |
| HLS segment | `GET /streaming/videos/{video-id}/hls/{file-name}` |
| 썸네일 | `GET /streaming/videos/{video-id}/thumbnail` |
| 관리자 업로드 | `POST /admin/streaming/videos`, `POST /admin/streaming/videos/batch` |
| 관리자 inbox | `GET /admin/streaming/videos/inbox`, `POST /admin/streaming/videos/inbox/import` |
| 관리자 삭제 | `DELETE /admin/streaming/videos/{video-id}` |

## 통계와 관리자

| 기능 | 주요 API |
| --- | --- |
| 통계 요약 | `GET /stats/summary` |
| 방문자 비교 | `GET /stats/visitors/compare` |
| 통계 대시보드 | `GET /stats/dashboard` |
| 추세 | `GET /stats/trend` |
| 이상 징후 | `GET /stats/anomalies` |
| 관리자 이상 징후 | `/admin/anomalies/*` |
| 관리자 신고 | `/admin/reports/*` |
| 관리자 제재 | `/admin/sanctions/*` |
| 관리자 알림 | `/admin/notifications/*` |
| 관리자 배너 | `/admin/banners/*` |
| 관리자 배너 이미지 업로드 | `POST /admin/banners/image` |
| 관리자 모더레이션 | `/admin/moderation/*` |
| 관리자 회원 | `/admin/members/*` |
| 관리자 권한 | `/admin/roles/*` |
| 관리자 감사 | `/admin/audits` |
| 관리자 시설 CSV import | `/admin/parking/import`, `/admin/restroom/import`, `/admin/library/import`, `/admin/bunker/import`, `/admin/medical/import`, `POST /admin/{parking,restroom,library,bunker,medical}/import-file` |

`/admin/roles/*`는 `ROLE_MASTER`, 그 외 관리자 API는 대체로 `ROLE_ADMIN` 또는 `ROLE_MASTER` 권한을 요구합니다.

## DB와 마이그레이션

- 기본 DB는 Oracle입니다.
- 마이그레이션 위치: `server/src/main/resources/db/migration`
- 파일명 규칙: `V{version}__{description}.sql`
- 운영 스키마 변경은 Flyway 마이그레이션으로 관리합니다.
- 테스트 전용 DB 설정은 `server/src/test/resources/application-test.yml`에 둡니다.

## 실행과 검증

```powershell
cd server
.\gradlew.bat compileJava
.\gradlew.bat test
.\gradlew.bat bootJar
```

`bootJar` 산출물은 `app.jar`입니다. Docker Compose 배포 구성은 별도 compose 저장소와 운영 환경 설정을 기준으로 관리합니다.
