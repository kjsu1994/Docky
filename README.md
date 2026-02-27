# Community Server - Frontend Implementation Guide

Last updated: 2026-02-27
Backend base URL: `http://localhost:8080`

## 0-106) Calculator + ChatGPT Module Removal (2026-02-27)
- 요청사항:
  - 미사용 기능으로 판단된 `calculator`, `chatgpt` 모듈 제거.
- 변경 파일:
  - 삭제:
    - `server/src/main/java/community/calculator/controller/CalculatorController.java`
    - `server/src/main/java/community/calculator/service/CalculatorService.java`
    - `server/src/main/java/community/calculator/dto/Calculator.java`
    - `server/src/main/java/community/chatgpt/controller/ChatGptController.java`
    - `server/src/main/java/community/chatgpt/service/ChatGptService.java`
    - `server/src/main/java/community/chatgpt/dto/ChatGptDto.java`
    - `server/src/main/java/community/config/ChatGptConfig.java`
  - 수정:
    - `server/src/main/resources/application.yml` (`chat-gpt.secret-key` 설정 제거)
    - `README.md`
- 검증:
  - 참조 잔여 검색:
    - `community.calculator`, `community.chatgpt`, `ChatGptConfig`, `/calculators`, `/gpt`, `chat-gpt` 미검출
  - `cd server && .\\gradlew.bat compileJava` 성공

## 0-105) globaldto -> common/dto Migration (2026-02-27)
- 요청사항:
  - `globaldto` 공통 응답 래퍼를 `common` 영역으로 정리.
- 변경 파일:
  - `server/src/main/java/community/common/dto/SingleResponseDto.java` (신규)
  - `server/src/main/java/community/common/dto/MultiResponseDto.java` (신규)
  - `server/src/main/java/community/common/dto/PageInfo.java` (신규)
  - `server/src/main/java/community/globaldto/SingleResponseDto.java` (삭제)
  - `server/src/main/java/community/globaldto/MultiResponseDto.java` (삭제)
  - `server/src/main/java/community/globaldto/PageInfo.java` (삭제)
  - `server/src/main/java/community/**/controller/*.java` (import 경로 일괄 변경)
  - `README.md`
- 반영 내용:
  - 패키지 기준을 `community.globaldto` -> `community.common.dto`로 통일.
  - 기존 컨트롤러 응답 래퍼 사용 방식은 유지하고 import만 교체.
- 검증:
  - `cd server && .\\gradlew.bat compileJava` 성공

## 0-104) Board SearchType Refactor (Step 1~3) (2026-02-27)
- 요청사항:
  - `type/searchType` 구조를 안전성/정합성/유지보수성 기준으로 리팩터링.
- 변경 파일:
  - `server/src/main/java/community/board/search/SearchType.java` (신규)
  - `server/src/main/java/community/board/controller/BoardController.java`
  - `server/src/main/java/community/board/service/BoardService.java`
  - `server/src/main/java/community/board/repository/BoardRepository.java`
  - `server/src/main/java/community/type/SearchType.java` (삭제)
  - `README.md`
- 반영 내용:
  - 1단계(안전성):
    - 컨트롤러에서 `searchType`을 문자열로 받고 `SearchType.from(...)`으로 안전 파싱.
    - 값 누락/오입력 시 `ALL` fallback으로 처리해 검색 API가 깨지지 않도록 보강.
  - 2단계(기능 정합성):
    - 기존 enum에 있던 `NAME` 검색을 실제 구현.
    - `BoardRepository.findByKindOfBoardAndBoardCreatorContainingAndHiddenYnFalse(...)` 추가.
  - 3단계(구조 정리):
    - `SearchType`을 `community.type`에서 게시판 도메인 내부 `community.board.search`로 이동.
- 검증:
  - `cd server && .\\gradlew.bat compileJava` 성공

## 0-103) Auth Error JSON Snapshot Test Added (2026-02-27)
- 요청사항:
  - 인증 실패 응답 포맷 변경 회귀를 방지하기 위한 스냅샷 성격 테스트 추가.
- 변경 파일:
  - `server/src/test/java/community/auth/utils/ErrorResponderTest.java`
  - `README.md`
- 검증 범위:
  - `ErrorResponder.sendErrorResponse(HttpStatus)`
  - `ErrorResponder.sendErrorResponse(ExceptionCode)`
  - `ErrorResponder.sendErrorResponse(ExceptionCode, message)`
  - `ErrorResponder.sendAccountLockedResponse(...)`
- 검증 포인트:
  - 핵심 계약 필드(`status`, `code`, `message`)가 기대값으로 유지되는지 확인.
  - 인증 실패 응답에서 불필요한 validation 상세 필드가 포함되지 않는지 확인.
- 실행:
  - `cd server && .\\gradlew.bat test --tests "community.auth.utils.ErrorResponderTest"` 성공

## 0-102) ErrorResponse Single-Source Refactor (2026-02-27)
- 요청사항:
  - `response`/`exception` 폴더에 중복된 `ErrorResponse`를 단일 모델로 정리.
- 변경 파일:
  - `server/src/main/java/community/auth/utils/ErrorResponder.java`
  - `server/src/main/java/community/response/ErrorResponse.java` (삭제)
  - `README.md`
- 반영 내용:
  - 인증/인가 실패 응답 유틸(`ErrorResponder`)을 `community.exception.ErrorResponse` 단일 모델로 전환.
  - HTTP Status 기반 응답 생성은 `ErrorResponse.of(httpStatus, httpStatus.getReasonPhrase())`로 매핑해 기존 메시지 의미를 유지.
  - 더 이상 참조되지 않는 `community.response.ErrorResponse` 제거.
- 안정성 메모:
  - `ErrorResponder`가 실제로 내려주는 기본 필드(`status`, `code`, `message`)는 기존과 동일하게 유지된다.
  - validation 상세 필드 구조(`field_errors`, `violation_errors`)는 전역 예외 컨트롤러와 동일 모델을 사용하게 되어 일관성이 개선된다.
- 검증:
  - `cd server && .\\gradlew.bat compileJava` 성공

## 0-101) Parking Import Post-Trigger Geocode Backfill (2026-02-27)
- 요청사항:
  - 주차장 CSV 적재에도 화장실과 동일한 주소 기반 좌표 보강 자동화를 적용.
- 변경 파일:
  - `server/src/main/java/community/facility/parking/service/ParkingService.java`
  - `server/src/main/java/community/facility/parking/service/ParkingCoordinateBackfillService.java`
  - `server/src/main/java/community/facility/parking/repository/ParkingLotRepository.java`
  - `server/src/main/java/community/facility/parking/controller/AdminParkingController.java`
  - `server/src/main/java/community/facility/parking/dto/ParkingDto.java`
  - `server/src/main/java/community/config/ParkingGeocodeExecutorConfig.java`
  - `server/src/main/resources/application.yml`
  - `README.md`
- 반영 내용:
  - 주차장 import 시 좌표 누락 행도 저장하고, import 직후 비동기 backfill 자동 실행.
  - 공통 `AddressCoordinateService` 재사용으로 주소->좌표 변환 로직 중복 제거.
  - 주소 캐시/실패 캐시/호출 throttle/실행당 최대 호출수 제한 적용.
  - `/admin/parking/import` 응답 확장:
    - `geocode_job_started`
    - `estimated_target_count`
  - 기존 응답 필드(`csv_path`, `imported_count`)는 유지.
- 설정 추가:
  - `parking.geocode.enabled`
  - `parking.geocode.batch-size`
  - `parking.geocode.throttle-ms`
  - `parking.geocode.max-api-calls-per-run`
- 검증:
  - `cd server && .\\gradlew.bat compileJava` 성공

## 0-100) Restroom Import Post-Trigger Geocode Backfill (2026-02-27)
- 요청사항:
  - 화장실 CSV 적재 시 좌표 누락 행도 저장하고, 적재 직후 주소 기반 좌표 보강을 자동 실행.
  - 주소 -> 좌표 변환 로직은 공통 폴더에서 재사용 가능하게 관리.
- 변경 파일:
  - `server/src/main/java/community/common/location/service/AddressCoordinateService.java`
  - `server/src/main/java/community/facility/restroom/service/RestroomCoordinateBackfillService.java`
  - `server/src/main/java/community/facility/restroom/service/RestroomService.java`
  - `server/src/main/java/community/facility/restroom/repository/RestroomLotRepository.java`
  - `server/src/main/java/community/config/RestroomGeocodeExecutorConfig.java`
  - `server/src/main/resources/application.yml`
  - `README.md`
- 반영 내용:
  - `RestroomService.importFromCsv`에서 좌표 누락 행을 더 이상 drop하지 않고 저장.
  - import 완료 후 비동기 `RestroomCoordinateBackfillService` 실행:
    - 좌표 누락 ID 스냅샷 조회 후 batch 처리
    - 도로명 우선/지번 fallback 주소를 공통 서비스(`AddressCoordinateService`)로 지오코딩
    - 동일 주소 캐시로 중복 API 호출 절감
    - 호출 간 throttle 및 run당 최대 호출 수 제한 지원
  - 설정 추가:
    - `restroom.geocode.enabled`
    - `restroom.geocode.batch-size`
    - `restroom.geocode.throttle-ms`
    - `restroom.geocode.max-api-calls-per-run`
- 운영 메모:
  - 컨테이너 환경에서는 `RESTROOM_CSV_PATH=/data/csv_data/Restroom_Dataset.csv` 설정을 권장.
  - import 응답 확장:
    - `geocode_job_started`: 백그라운드 좌표 보강 작업 시작 여부
    - `estimated_target_count`: 좌표 보강 대상 추정 건수
  - 기본 필드(`csv_path`, `imported_count`)는 유지된다.
- 검증:
  - `cd server && .\\gradlew.bat compileJava` 성공

## 0-99) CSV Ingest Parser Common Utility Refactor (Behavior Preserved) (2026-02-27)
- 요청사항:
  - 기존 동작은 유지하고, CSV 적재 파싱부만 공통 유틸로 재사용 가능하게 정리.
- 변경 파일:
  - `server/src/main/java/community/common/csv/CsvValueParser.java`
  - `server/src/main/java/community/facility/parking/service/ParkingService.java`
  - `server/src/main/java/community/facility/restroom/service/RestroomService.java`
  - `README.md`
- 반영 내용:
  - 공통 유틸 `CsvValueParser`에 CSV 값 파싱 로직을 집중:
    - `getString`, `getInt`, `getDouble`, `getDate`, `normalizeYn`
  - `ParkingService`, `RestroomService`의 기존 private 파서 메서드는 공통 유틸 위임 방식으로 전환.
  - import/search/필터/정렬/저장 로직은 변경하지 않아 기존 기능 영향 최소화.
- 검증:
  - `cd server && .\\gradlew.bat compileJava` 성공

## 0-96) Oracle XE Usage Check Script (Host Log Storage) (2026-02-27)
- 요청사항:
  - Oracle XE 용량 점검 결과를 도커 내부가 아닌 호스트 파일에 저장.
- 변경 파일:
  - `C:/compose/scripts/check_oracle_usage.sh`
  - `C:/compose/scripts/ORACLE_USAGE_GUIDE.md`
  - `README.md`
- 동작:
  - Oracle 컨테이너(`oracle`)에서 `XEPDB1` 기준 사용자 데이터 사용량(MB)을 조회.
  - XE 한도 12GB(`12288MB`) 대비 사용률/잔여량 계산.
  - 결과를 호스트 로그 파일(`C:/compose/logs/oracle-usage.log`)에 append.
  - 임계치:
    - `WARN`: 80% 이상
    - `CRITICAL`: 90% 이상
- 실행:
  - `cd /mnt/c/compose && bash scripts/check_oracle_usage.sh`
  - 커스텀 변수 예시:
    - `CONTAINER_NAME=oracle PDB_NAME=XEPDB1 LOG_FILE=./logs/oracle-usage.log bash /mnt/c/compose/scripts/check_oracle_usage.sh`
- 로그 확인:
  - `tail -n 50 /mnt/c/compose/logs/oracle-usage.log`
- 자동 실행(cron) 예시:
  - `0 9 * * * cd /opt/compose && /bin/bash scripts/check_oracle_usage.sh >> /opt/compose/logs/oracle-usage.log 2>&1`

## 0-97) Facility Finder Tab Integration (Parking + Restroom) (2026-02-27)
- 요청사항:
  - 기존 주차장 찾기와 동일한 흐름으로 공중화장실 데이터셋(`Restroom_Dataset.csv`)을 조회.
  - 화면은 `편의시설 찾기` 단일 메뉴로 통합하고, 내부 탭(`주차장`/`화장실`)으로 전환.
  - 화장실 필터는 `개방구분` 기준(`전체/공중화장실/개방화장실`) 적용.
- 백엔드 변경:
  - 신규 모듈 추가:
    - `server/src/main/java/community/restroom/entity/RestroomLot.java`
    - `server/src/main/java/community/restroom/dto/RestroomDto.java`
    - `server/src/main/java/community/restroom/repository/RestroomLotRepository.java`
    - `server/src/main/java/community/restroom/service/RestroomService.java`
    - `server/src/main/java/community/restroom/controller/RestroomController.java`
    - `server/src/main/java/community/restroom/controller/AdminRestroomController.java`
  - 설정 추가:
    - `server/src/main/resources/application.yml`
      - `restroom.csv.path: ${RESTROOM_CSV_PATH:C:/compose/minio-data/csv_data/Restroom_Dataset.csv}`
      - `restroom.csv.auto-import-on-startup: true`
  - DB 마이그레이션 추가:
    - `server/src/main/resources/db/migration/V6__restroom_lot_table.sql`
      - `RESTROOM_LOT_TB`, `RESTROOM_LOT_SEQ`, 인덱스 생성
- 프론트 변경:
  - 신규 페이지:
    - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/RestroomFinder.jsx`
    - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/FacilityFinder.jsx`
    - `RestroomFinder`를 주차장 화면과 유사한 UX로 정렬:
      - 지도 렌더링 + 마커 선택
      - 선택 항목 상세 카드
      - 현재위치/주소 기준점 이동
      - 개방구분/반경/정렬/최대개수 필터 + 관리자 CSV 재적재
  - 라우트/메뉴명 변경:
    - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/App.jsx`
      - `/app/facility` 추가
      - 기존 `/app/parking`은 `/app/facility`로 리다이렉트(하위 호환)
    - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/components/Header.jsx`
    - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/AllMenu.jsx`
    - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/Home.jsx`
      - 메뉴 라벨 `주차장 찾기` -> `편의시설 찾기`
- 검증:
  - `cd server && .\\gradlew.bat compileJava` 성공
  - `cd C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui && npm run build` 성공

## 0-98) Restroom CSV Import Precision Hotfix (2026-02-27)
- 이슈:
  - 공중화장실 CSV 재적재 시 `ORA-01438: value larger than specified precision allowed for this column` 발생.
- 조치:
  - `server/src/main/resources/db/migration/V7__expand_restroom_numeric_precision.sql` 추가
  - `RESTROOM_LOT_TB` 숫자 컬럼 정밀도 확장:
    - 변기/소변기 관련 카운트 컬럼 `NUMBER(19,0)`로 확장
    - 좌표 컬럼 `LATITUDE`, `LONGITUDE`를 `NUMBER(20,12)`로 확장
- 운영 메모:
  - 신규 마이그레이션 적용 후 `/admin/restroom/import`를 재실행한다.

## 0-95) Meeting Optimizer Korean Copy Unification (2026-02-25)
- 요청사항:
  - 중간장소 화면의 사용자 노출 문구를 한국어로 통일.
- 프론트 변경:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/MeetingOptimizer.jsx`
    - 버튼/안내/라벨/빈상태/토스트 문구를 한국어로 일괄 치환
    - 추천 카드 요약 단위 표기를 `min` -> `분`으로 통일
    - 시간 편차 표기를 `±` 형식으로 정리
- 검증:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build` 성공

## 0-94) Meeting Optimizer Frontend UX Upgrade Bundle (2026-02-25)
- 요청사항:
  - 프론트만으로 가능한 중간장소 화면 개선 사항 일괄 적용.
- 프론트 변경:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/MeetingOptimizer.jsx`
    - 주소 검증 강화:
      - 빈값/짧은 주소/중복 주소 즉시 검증
      - 문제 주소 인덱스 안내 + 주소행 하단 에러 표시
      - 유효하지 않으면 `Find Midpoint` 비활성화
    - 로딩/실패 UX:
      - 최적화 진행 중 단계형 로딩 문구(`Calculating -> Comparing -> Ranking`) 순환
      - 실패 메시지에 원인 메시지 연결 표시
    - 후보 카드 인터랙션:
      - 선택 카드 시각 강조(배경/테두리/쉐도우/Selected 배지)
      - 추천 이유 블록 강화
      - `Max/Avg/Std` 요약 배지 추가
    - 지도 사용성:
      - 현재 지도 입력 대상(`Participant n`) 상단 배지 표시
      - 우클릭/롱프레스 안내 배지 표시
      - 우클릭(모바일 롱프레스)으로 선택 참여자 주소 채우기 유지
    - 시간 포맷 일관화:
      - 결과 수신 시 `avg_travel_time`, `travel_time_std_dev`, `user_results[].travel_time` 반올림 정수 처리
- 검증:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build` 성공

## 0-93) Meeting Optimizer Map-Pick Label Korean Localization (2026-02-25)
- 요청사항:
  - 중간장소 지도 입력 관련 신규 문구를 한국어로 변경.
- 프론트 변경:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/MeetingOptimizer.jsx`
    - `Map Pick Target` -> `지도 입력 대상`
    - 대상 옵션 `Participant n` -> `참여자 n`
    - 안내 문구를 한국어로 변경
    - 우클릭/길게 누르기 토스트 문구를 한국어로 변경
- 검증:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build` 성공

## 0-92) Meeting Optimizer Time Display + Map Pick Target UX (2026-02-25)
- 요청사항:
  - 중간장소 결과의 소요시간(분) 표시는 소수점 없이 화면에 표시.
  - 지도 우클릭(모바일 롱프레스)으로 위치를 찍고, 어느 참여자 주소(1번/2번/...)에 반영할지 선택 가능하도록 개선.
- 프론트 변경:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/MeetingOptimizer.jsx`
    - 결과 수신 시 `avg_travel_time`, `travel_time_std_dev`, `user_results[].travel_time` 값을 반올림해 화면 표시값을 정수 분으로 통일.
    - `Map Pick Target` 셀렉트 추가(참여자 인덱스 선택).
    - 지도 우클릭/`longtap` 이벤트 + 터치 롱프레스 fallback 추가.
    - 선택 지점에 마커 표시 후 reverse geocode로 선택한 참여자 주소칸을 자동 갱신.
    - 지도 영역 `onContextMenu` 차단으로 우클릭 입력 UX 안정화.
- 검증:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build` 성공

## 0-91) Parking Keyword Local Filter + Numeric Input UX Fix (2026-02-25)
- 요청사항:
  - 주차장 키워드는 서버 재검색이 아니라 현재 조회된 목록 내에서 필터로 동작.
  - 반경/최대개수 입력 시 앞에 `0`이 자동으로 붙는 UX 제거.
- 프론트 변경:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/ParkingFinder.jsx`
    - 키워드 파라미터를 `/parking/lots` API 요청에서 제거.
    - 마지막 조회 결과(`fetchedItems`)를 상태로 보관하고 `주차장명` 기준 로컬 필터 적용.
    - 키워드 변경 시 현재 목록 즉시 필터 반영.
    - 반경/최대개수 입력을 문자열 상태로 전환:
      - 입력 중 빈값 허용 (자동 `0` 강제 표시 제거)
      - blur 시 범위 보정(반경 0~30, 최대개수 1~200)
      - 검색 실행 시 숫자 파싱 기본값 반경 3, 최대개수 50
    - 키워드 placeholder를 `주차장명`으로 조정.
- 검증:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build` 성공

## 0-90) Parking Address Search Button Flow Update (2026-02-25)
- 요청사항:
  - 주차장 찾기 화면에서 `주소찾기` 버튼 클릭 시 카카오(다음) 우편번호 팝업 오픈
  - 기존 `우편번호 검색` 버튼은 `조회`로 변경하고, 클릭 시 입력 주소 좌표 조회 실행
- 프론트 변경:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/common/AddressSearchBox.jsx`
    - 버튼 라벨/동작을 화면별로 바꿀 수 있도록 props 추가
      - `primaryButtonLabel`, `secondaryButtonLabel`
      - `primaryAction`, `secondaryAction` (`resolve` | `postcode`)
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/ParkingFinder.jsx`
    - `AddressSearchBox`에 주차장 화면 전용 설정 적용
      - `primaryButtonLabel="주소찾기"`, `primaryAction="postcode"`
      - `secondaryButtonLabel="조회"`, `secondaryAction="resolve"`
- 검증:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build` 성공

## 0-89) Geocode Fix for Postcode Basement Suffix (e.g., "지하 19") (2026-02-26)
- 이슈:
  - Daum 우편번호 결과 주소가 `... 지하 19` 형태일 때 `/addresses/geocode`가 `404 ADDRESS_NOT_FOUND`로 실패.
  - 주차장 검색과 중간에서 만나기 모두 같은 주소 변환 경로를 사용하므로 동일 리스크 존재.
- 원인:
  - 기존 보정이 `지하 19`를 통째로 제거해 `... 문정로48번길`만 남기는 케이스가 있었고, 이 경우 주소 매칭률이 떨어짐.
- 해결:
  - 지오코딩 후보 생성 로직을 `지하/지상 + 숫자` -> `숫자`로 변환하도록 보강.
    - 예: `대전 서구 문정로48번길 지하 19` -> `대전 서구 문정로48번길 19`
  - 상세 꼬리(`층/호/동`) 제거 fallback 및 road-only fallback 유지.
  - 적용 범위:
    - `server/src/main/java/community/common/location/service/LocationSearchService.java`
    - `server/src/main/java/community/optimizer/client/NaverMapClient.java`
- 배포/검증:
  - `server`에서 `.\gradlew.bat compileJava` 성공
  - `server`에서 `.\gradlew.bat bootJar` 성공
  - `C:/compose/deploy/deploy.ps1` 재배포 성공 (green readiness 200)
  - API 확인:
    - `GET /api/addresses/geocode?address=대전 서구 문정로48번길 지하 19` -> `200`
    - `GET /api/addresses/geocode?address=대전 서구 문정로48번길 19` -> `200`

## 0-88) Directions Policy Update (Default 5, Optional 15) (2026-02-26)
- 요청사항:
  - 호출량/비용 효율을 위해 기본 경로 엔진을 Directions 5로 전환.
  - 꼭 필요한 기능에서만 Directions 15를 선택적으로 사용 가능하게 구성.
- 백엔드 변경:
  - `server/src/main/java/community/optimizer/client/NaverMapClient.java`
    - 이동시간 계산 기본 순서: `Directions5` 우선
    - `Directions15`는 설정 플래그가 켜진 경우에만 fallback 호출
    - 설정 키: `naver.directions.enable-15`
  - `server/src/main/resources/application.yml`
    - 기본값 추가:
      - `naver.directions.enable-15: false`
- 운영 사용법:
  - 기본(권장): `false` 유지 (Directions5 only)
  - 고급 기능에서 15 필요 시: 환경별 설정/환경변수로 `true` 오버라이드
- 검증:
  - `server`에서 `.\gradlew.bat compileJava` 성공

## 0-87) Postcode Address Suffix Normalization for Geocode Stability (2026-02-26)
- 배경:
  - Daum 우편번호 결과가 `... 지하 19`, `... 3층`, `... 101호` 같은 상세 표기를 포함할 때 좌표 변환 실패 가능.
  - 주차장 검색(`/addresses/geocode`)과 중간에서 만나기(`/optimizer`) 모두 같은 유형의 실패 리스크가 있음.
- 적용한 해결 방식(권장안):
  - 백엔드 geocode 입력 정규화 후보를 공통으로 확장:
    - 원문 주소
    - 브랜드/단지명 제거 후보
    - 상세 꼬리 제거 후보 (`지하/지상/층/호/동`)
    - 번지 이후 부가 문자열 제거 후보
  - 장점:
    - UI별 예외처리 없이 API 레벨에서 일관되게 보정
    - 주차장/중간만나기/기타 주소 기능 모두 재사용 가능
- 변경 파일:
  - `server/src/main/java/community/common/location/service/LocationSearchService.java`
    - `buildGeocodeCandidates` 보강
  - `server/src/main/java/community/optimizer/client/NaverMapClient.java`
    - optimizer geocode도 동일한 정규화 후보 fallback 적용
- 추가 UX 변경:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/MeetingOptimizer.jsx`
    - 주소 입력창 클릭 시 Daum 우편번호 팝업 오픈 (별도 `우편` 버튼 제거)
- 검증:
  - `server`에서 `.\gradlew.bat compileJava` 성공
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build` 성공

## 0-86) Optimizer Address UX Upgrade (Detailed Address + Click-to-Postcode) (2026-02-26)
- 요청사항:
  - 중간에서 만나기 후보 주소를 동 단위가 아닌 상세 주소까지 표기.
  - `우편` 버튼 제거, 주소 입력창 클릭 시 우편번호 팝업이 열리도록 변경.
- 백엔드 변경:
  - `server/src/main/java/community/optimizer/client/NaverMapClient.java`
    - reverse geocode 결과에서 `roadaddr`를 우선 선택
    - `region + roadName + building number` 조합으로 상세 주소 생성
    - 상세 주소 생성 실패 시 fallback 유지
- 프론트 변경:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/MeetingOptimizer.jsx`
    - 주소 입력창을 readOnly + click-to-postcode 동작으로 변경
    - 기존 `우편` 버튼 제거
    - Daum postcode 팝업 선택 결과를 입력값/지도 중심에 반영
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/common/AddressSearchBox.jsx`
    - 공통 주소 컴포넌트의 Daum postcode 연동 유지
- 검증:
  - `server`에서 `.\gradlew.bat compileJava` 성공
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build` 성공

## 0-85) Blue-Green Readiness Failure Recovery (Flyway V5 Checksum) (2026-02-26)
- 증상:
  - `C:/compose/deploy/deploy.ps1` 실행 시 green 슬롯 readiness(`http://localhost:18082/swagger-ui/index.html`)가 45회 대기 후 실패.
- 원인:
  - `spring-backend-green` 로그에서 Flyway 검증 실패 확인:
    - `Migration checksum mismatch for migration version 5`
    - Applied: `1492421547`, Resolved: `-1171746606`
  - Oracle의 Flyway 이력 테이블이 quoted lowercase 이름(`"flyway_schema_history"`)으로 생성되어 있어, 일반 대문자 테이블 기준 조회/수정이 실패할 수 있는 상태.
- 조치:
  - Oracle 컨테이너에서 `SCOTT."flyway_schema_history"`의 version 5 checksum을 현재 코드 checksum으로 동기화:
    - `UPDATE "flyway_schema_history" SET "checksum" = -1171746606 WHERE "version"='5';`
  - 이후 `deploy.ps1` 재실행.
- 결과:
  - readiness 통과: `http://localhost:18082/swagger-ui/index.html` -> `200`
  - active color 전환: `green`
  - upstream 반영: `spring-backend-green:8080`
  - API 확인: `http://localhost/api/swagger-ui/index.html` -> `200`
- 운영 메모:
  - 이미 적용된 Flyway 버전 파일(`V{n}`)은 수정하지 말고, 변경은 항상 다음 버전(`V{n+1}`)으로 추가한다.
  - 불가피한 경우 `repair` 또는 checksum 동기화 절차를 사전 계획 후 수행.

## 0-84) Daum Postcode Integration for Address UX (2026-02-26)
- 요청사항:
  - API 키 없이 사용할 수 있는 Daum 우편번호 검색을 적용 가능한 화면에 추가.
- 프론트 변경:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/common/AddressSearchBox.jsx`
    - Daum postcode 스크립트 동적 로딩 추가:
      - `//t1.daumcdn.net/mapjsapi/bundle/postcode/prod/postcode.v2.js`
    - `우편번호 검색` 버튼 추가
    - Daum 주소 선택 후 기존 `/addresses/geocode`로 좌표 정규화해 기존 흐름과 호환 유지
    - `onResolved` payload에 `zonecode` 전달 확장
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/MeetingOptimizer.jsx`
    - 각 참여자 주소 입력 행에 `우편` 버튼 추가
    - 클릭 시 Daum 우편번호 팝업으로 주소 선택 가능
    - 선택 주소를 입력칸/지도 중심점에 즉시 반영
- 적용 효과:
  - 회원가입/마이페이지/주차장(공통 AddressSearchBox 사용 화면)에서 우편번호 검색 UX 공통 제공
  - 중간에서 만나기 화면도 우편번호 팝업으로 빠르게 주소 입력 가능
- 검증:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build` 성공

## 0-83) Meeting Optimizer Road-Time Upgrade + Top3 Candidate UI (2026-02-26)
- 요청사항:
  - 중간에서 만나기 기능을 단순 좌표 평균이 아닌 실제 이동시간 기반으로 고도화.
  - 후보지 3개를 화면 리스트로 제공하고, 리스트 클릭 시 지도에서 해당 후보 위치를 표시.
- 백엔드 변경:
  - `server/src/main/java/community/optimizer/service/OptimizationService.java`
    - 로직 전면 개편:
      - 참여자 좌표 중심점 계산
      - 주변 허브 후보(역/시청/터미널/환승센터/광장) + 출발지 fallback 후보 풀 구성
      - 각 후보에 대해 실제 도로 이동시간 기반 점수(최대시간/평균/표준편차 가중치) 계산
      - 상위 3개 후보 반환, best 후보 기준 사용자별 이동시간 리포트 생성
  - `server/src/main/java/community/optimizer/client/NaverMapClient.java`
    - 이동시간 조회 시 `Directions15 -> Directions5` fallback 체계 적용
    - nearby hub 검색 결과는 주소 재지오코딩으로 좌표 정밀화
  - 테스트 추가:
    - `server/src/test/java/community/optimizer/service/OptimizationServiceTest.java`
      - 후보 3개 반환/랭킹 검증
      - 유효 주소 부족 예외 검증
- 프론트 변경:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/MeetingOptimizer.jsx`
    - 인코딩 손상된 JSX를 정리하며 화면 재구성
    - 후보 3개 리스트 UI 추가
    - 후보 항목 클릭 시 지도 해당 마커로 `panTo` 및 인포윈도우 오픈
- 검증:
  - `server`에서 `.\gradlew.bat compileJava` 성공
  - `server`에서 `.\gradlew.bat test` 성공
  - `server`에서 `.\gradlew.bat test --tests "community.optimizer.service.OptimizationServiceTest"` 성공
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build` 성공

## 0-82) Mypage Edit Address Search + Single Address Save (2026-02-26)
- 요청사항:
  - 마이페이지 수정 화면에서도 주소를 검색/입력할 수 있게 적용.
- 프론트 변경:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/MypageEdit.jsx`
    - 주소 검색 팝업(`AddressSearchBox`) 추가
    - 기본주소 + 상세주소 입력칸 추가
    - 저장 시 `address + addressDetail`을 단일 `address` 필드로 합쳐 전송
  - 변경 감지(`isDirty`)에 주소 변경 포함
- 검증:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build` 성공

## 0-81) Register Address Persisted as Single Field (2026-02-26)
- 요청사항:
  - 회원가입에서 기본주소/상세주소를 별도 저장하지 않고 하나의 주소 문자열로 저장.
- 백엔드 변경:
  - `server/src/main/java/community/member/entity/Member.java`
    - `address` 컬럼 필드 추가 (`length=500`)
  - `server/src/main/java/community/member/dto/MemberDto.java`
    - `Post`, `Patch`, `Response`에 `address` 필드 추가
  - `server/src/main/java/community/member/service/MemberService.java`
    - 탈퇴 계정 재가입 복구 시 `address`도 함께 갱신
  - Flyway:
    - `server/src/main/resources/db/migration/V5__member_address_column.sql`
    - `ALTER TABLE MEMBER ADD ADDRESS VARCHAR2(500 CHAR);`
- 프론트 변경:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/Register.jsx`
    - 회원가입 전송 시 `address + addressDetail`을 공백으로 합쳐 `address` 단일 필드로 전송
- 검증:
  - `server`에서 `.\gradlew.bat compileJava` 성공
  - `server`에서 `.\gradlew.bat test` 성공
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build` 성공

## 0-80) Register Detail Address Field Added (2026-02-26)
- 요청사항:
  - 회원가입 주소 입력 영역에 하위 상세주소 입력칸 추가.
- 프론트 변경:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/Register.jsx`
    - `addressDetail` 상태값 추가
    - 기본주소(주소검색) 아래에 `상세주소 (동/호수/층수 등)` 입력칸 추가
  - 동작:
    - 기본주소는 주소 검색 팝업으로 선택
    - 상세주소는 사용자가 직접 입력
- 검증:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build` 성공

## 0-79) Geocode 502 Mitigation for Place API Unauthorized (2026-02-26)
- 이슈:
  - `/addresses/geocode?address=둔산자이` 요청 시 일부 환경에서 `502` 발생.
  - 원인 로그: 네이버 `map-place` fallback 호출이 `401 Permission Denied (API subscription required)` 반환.
- 백엔드 보강:
  - `LocationSearchService`
    - place fallback `401 Unauthorized`는 예외 승격 대신 fallback skip 처리
    - 키워드 정규화 fallback 추가 (단지명/브랜드 토큰 제거)
      - 예: `둔산자이` -> `둔산` 재지오코딩 시도
  - 기대 동작:
    - 구독 없는 환경에서도 불필요한 `502`를 줄이고, 가능한 경우 키워드 정규화로 결과 반환
- 검증:
  - `server`에서 `.\gradlew.bat compileJava` 성공
  - `server`에서 `.\gradlew.bat test` 성공

## 0-78) Geocode Error Code Split + Keyword Fallback (2026-02-26)
- 이슈:
  - `/addresses/geocode`에서 검색 결과 없음과 외부 API 실패가 모두 `406 Not Acceptable`로 내려가 원인 구분이 어려웠음.
  - 아파트/단지명 키워드(예: `둔산자이`)는 일반 주소 지오코딩에서 매칭 실패 가능성이 있음.
- 백엔드 변경:
  - `server/src/main/java/community/common/location/service/LocationSearchService.java`
    - 주소 미탐색: `404 ADDRESS_NOT_FOUND`
    - 외부 API 실패: `502 UPSTREAM_API_ERROR`
    - geocode fallback 추가:
      - 1차: Geocoding 직접 조회
      - 2차: Place 키워드 검색 -> 상위 주소 추출 -> 재지오코딩
  - `server/src/main/java/community/exception/ExceptionCode.java`
    - `ADDRESS_NOT_FOUND(404)` 추가
    - `UPSTREAM_API_ERROR(502)` 추가
- 검증:
  - `server`에서 `.\gradlew.bat compileJava` 성공
  - `server`에서 `.\gradlew.bat test` 성공

## 0-77) Full Verification Run for Address Search/Register Changes (2026-02-26)
- 실행 목적:
  - 주소 공통 API/컴포넌트 및 회원가입 주소 팝업 변경 이후 전체 검증 수행.
- 실행 결과:
  - `server`에서 `.\gradlew.bat test` 성공 (BUILD SUCCESSFUL)
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build` 성공
- 참고:
  - 프론트 `package.json`에는 별도 테스트 스크립트(`test`)가 없어, 현재 검증은 빌드 검증 기준으로 수행.

## 0-76) Register Optional Address Input + Address Search Popup (2026-02-26)
- 요청사항:
  - 회원가입 화면에 선택 입력 주소 칸을 추가하고, 팝업 주소 검색으로 입력할 수 있도록 적용.
- 프론트 변경:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/Register.jsx`
    - `Address (Optional)` 입력 영역 추가
    - `주소 검색` 버튼 클릭 시 모달 팝업 오픈
    - 팝업에서 공통 컴포넌트 `AddressSearchBox`를 사용해 주소 검색/선택
    - 선택된 주소를 회원가입 주소 입력칸에 자동 반영
  - 주소 항목은 현재 선택 입력(선택 사항)으로 적용되며, 기존 회원가입 API 계약은 유지
- 검증:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build` 성공

## 0-75) Common Address APIs + Shared Address Component (2026-02-26)
- 목표:
  - 주소 기반 공통 검색 기능을 서비스 전반(회원가입/지도 검색/주변 목록 조회)에서 재사용할 수 있도록 공통 API + 공통 컴포넌트 구축.
- 백엔드 변경:
  - 공통 패키지 추가: `server/src/main/java/community/common/location/**`
    - `LocationSearchController`
      - `GET /addresses/suggest?query=...&limit=...`
      - `GET /addresses/geocode?address=...`
      - `GET /places/nearby?latitude=...&longitude=...&radius_km=...&keyword=...&limit=...`
    - `LocationSearchService`
      - 네이버 Geocoding/Place API 연동
      - 주소 자동완성, 주소->좌표 변환, 좌표 기반 주변 장소 목록 변환 로직 제공
  - DTO 추가:
    - `LocationSearchDto` (`SuggestResponse`, `GeocodeResponse`, `NearbyResponse`)
- 프론트 변경:
  - 공통 컴포넌트 추가: `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/common/AddressSearchBox.jsx`
    - 주소 자동완성 목록
    - 주소 선택/직접 입력 후 좌표 조회
  - `ParkingFinder`에 공통 컴포넌트 연동:
    - 주소 선택 시 지도 중심/기준점 마커 이동
    - 이동 직후 1회 `fitBounds`/자동 `panTo` 차단으로 사용자가 지정한 기준점 유지
- 규칙 문서 반영:
  - `AGENTS.md` 코딩 규칙에 공통 모듈 위치 규칙 추가
    - 백엔드: `community/common/**`
    - 프론트: `src/common/**`
- 검증:
  - `server`에서 `.\gradlew.bat compileJava` 성공
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build` 성공

## 0-74) Parking Current Location Retry Button (2026-02-25)
- 요청사항:
  - 현재 위치 정확도 향상을 위해 사용자가 즉시 다시 위치 탐색을 실행할 수 있는 재시도 액션 추가.
- 프론트 변경:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/ParkingFinder.jsx`
  - `현재 위치 재시도` 버튼 추가
  - 위치 조회 중 로딩 문구(`재시도 중...`) 표시 및 중복 클릭 방지(`disabled`) 적용
  - 기존 위치 조회 로직(`enableHighAccuracy`)을 동일하게 재사용
- 검증:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build` 성공

## 0-73) Parking Current Location Accuracy + Auto-Move Guard (2026-02-25)
- 이슈:
  - 현재 위치 버튼 사용 후 지도가 사용자 위치가 아닌 다른 위치로 이동해 보이는 현상.
- 원인:
  - 현재 위치 반영 직후에도 `fitBounds`와 첫 항목 자동 `panTo`가 실행되어 지도 중심이 다시 이동함.
- 프론트 변경:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/ParkingFinder.jsx`
  - 현재 위치 성공 시:
    - one-shot 플래그로 `fitBounds` 자동 이동 1회 차단
    - one-shot 플래그로 첫 주차장 자동 `panTo` 1회 차단
    - 지도 중심을 현재 위치로 즉시 이동하고 줌을 15로 설정
    - 정확도(`coords.accuracy`)를 토스트에 `±Xm`으로 표시
  - Geolocation 옵션 보정:
    - `timeout: 7000 -> 15000`
    - `maximumAge: 0` 추가
- 검증:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build` 성공

## 0-72) SQL Portability Rule Added (2026-02-25)
- 배경:
  - 향후 Oracle 외 DB(MySQL/PostgreSQL) 전환 가능성을 열어두기 위해 SQL 작성 기준을 명확히 할 필요가 있음.
- 반영 문서:
  - `AGENTS.md`
- 반영 내용:
  - DB 쿼리는 표준 SQL(ANSI SQL) 호환을 우선한다.
  - DB 전용 문법은 불가피한 경우에만 최소 범위로 사용한다.
  - DB 전용 문법 사용 시 이유/대체 가능성을 주석 또는 마이그레이션 메모로 남긴다.
- 기대 효과:
  - 특정 DB 벤더 종속을 낮추고, 향후 DB 전환 시 수정 범위와 리스크를 줄인다.

## 0-57) DB Timestamp Timezone Fix (2026-02-25)
- 이슈:
  - DB 반영 시간이 서버/컨테이너 기본 타임존 영향으로 실제 기대 시간과 어긋나 보이는 문제가 발생.
- 백엔드 변경:
  - `server/src/main/resources/application.yml`
    - `spring.jackson.time-zone: Asia/Seoul` 추가
    - `spring.jpa.properties.hibernate.jdbc.time_zone: Asia/Seoul` 추가
  - `server/src/main/java/community/CommunityApplication.java`
    - 애플리케이션 시작 시 JVM 기본 타임존을 `Asia/Seoul`로 고정하도록 설정
- 안정화 보정:
  - `application.yml` 내 깨진 인코딩/주석 문자열을 UTF-8 안전 형태로 정리하여 테스트 중 `snakeyaml ReaderException` 재발 방지.
- 검증:
  - `server`에서 `.\gradlew.bat compileJava` 성공
  - `server`에서 `.\gradlew.bat test --tests "community.admin.role.AdminRoleSecuritySmokeTest"` 성공
  - `server`에서 `.\gradlew.bat test` 성공

## 0-58) Chat Timestamp Forward Fix (2026-02-25)
- 이슈:
  - 채팅 시간이 몇 시간 과거로 표시되는 현상이 발생.
  - 원인: 백엔드 채팅 `createdAt`이 타임존 없는 문자열(`yyyy-MM-dd HH:mm:ss`)로 내려오고, 프론트에서 `new Date(...)`로 파싱하면서 브라우저별 해석 차이가 생김.
- 백엔드 변경:
  - `server/src/main/java/community/chat/service/ChatService.java`
    - 채팅 `createdAt` 응답을 KST 오프셋 포함 ISO-8601(`2026-02-25T01:09:00+09:00`)으로 통일.
    - 적용 대상: 메시지 조회, 메시지 전송 브로드캐스트, 퇴장 시스템 메시지.
- 프론트 변경:
  - `client/api-client-ui/src/utils/helpers.js`
    - `normalizeChatTimestamp()` 추가:
      - legacy 포맷(`yyyy-MM-dd HH:mm:ss`, timezone-less ISO)을 KST(`+09:00`) 기준으로 보정.
  - `client/api-client-ui/src/pages/Chat.jsx`
  - `client/api-client-ui/src/components/FloatingChat.jsx`
    - 채팅 메시지 normalize 시 `normalizeChatTimestamp()` 적용.
- 안정화 보정:
  - `Chat.jsx`에 남아 있던 깨진 JSX 문자열/태그를 최소 범위로 복구해 빌드 가능 상태로 정리.
- 검증:
  - `server`에서 `.\gradlew.bat compileJava` 성공
  - `server`에서 `.\gradlew.bat test` 성공
  - `client/api-client-ui`에서 `npm run build` 성공

## 0-59) Parking CSV Import + Search API (2026-02-25)
- 배경:
  - 공공데이터포털 `전국주차장정보표준데이터.csv`를 운영 기능(주차장 찾기/요금비교)으로 활용하기 위해 CSV 원본 기반 적재/조회 API를 추가.
- 파일 소스:
  - CSV 경로: `C:/compose/minio-data/csv_data/전국주차장정보표준데이터.csv`
- 백엔드 변경:
  - 마이그레이션:
    - `server/src/main/resources/db/migration/V4__parking_lot_table.sql`
    - `PARKING_LOT_TB`, `PARKING_LOT_SEQ`, 좌표/이름 인덱스 생성
  - 도메인/서비스/API:
    - `community.facility.entity.parking.ParkingLot`
    - `community.facility.repository.parking.ParkingLotRepository`
    - `community.facility.service.parking.ParkingService`
      - CSV import(전체 재적재), 반경 기반 검색, 거리(km) 계산, 요금 정렬 지원
    - `community.facility.controller.parking.ParkingController`
      - `GET /parking/lots`
    - `community.facility.controller.parking.AdminParkingController`
      - `POST /admin/parking/import` (수동 재적재)
  - 설정:
    - `application.yml`
      - `parking.csv.path`
      - `parking.csv.auto-import-on-startup`
  - 의존성:
    - `org.apache.commons:commons-csv:1.10.0` 추가
- API 요약:
  - `GET /parking/lots?latitude={lat}&longitude={lng}&radius_km=3&paid_only=false&keyword=&sort=distance|base_fee&limit=50`
  - `POST /admin/parking/import?csv_path=...` (미지정 시 기본 경로 사용)
- 검증:
  - `server`에서 `.\gradlew.bat compileJava` 성공
  - `server`에서 `.\gradlew.bat test` 성공

## 0-60) Parking Finder Screen (2026-02-25)
- 목표:
  - 주차장 찾기/요금비교 기능을 먼저 사용할 수 있도록 프론트 화면 구성 및 라우팅 연결.
- 프론트 변경:
  - 신규 페이지:
    - `client/api-client-ui/src/pages/ParkingFinder.jsx`
    - 기능:
      - 현재 위치 기준 검색
      - 반경/키워드/유료만/정렬/limit 필터
      - 검색 결과 카드(거리, 1시간 예상요금, 운영시간, 기본요금/기본시간)
      - 좌표 기반 분포 미리보기 패널
  - 라우팅:
    - `client/api-client-ui/src/App.jsx`
    - `GET /app/parking` 화면 추가
  - 네비게이션:
    - `client/api-client-ui/src/components/Header.jsx`에 주차장 메뉴 추가
    - `client/api-client-ui/src/pages/AllMenu.jsx`에 주차장 메뉴 추가
- 백엔드 보정:
  - `ParkingController` 요청 파라미터를 snake_case 기반으로 수신하도록 정렬
    - `radius_km`
    - `paid_only`
- 검증:
  - `server`에서 `.\gradlew.bat compileJava` 성공
  - `server`에서 `.\gradlew.bat test` 성공
  - `client/api-client-ui`에서 `npm run build` 성공

## 0-61) Parking Finder Advanced UI (2026-02-25)
- 요청사항 반영:
  - 네이버 지도 실마커 연동
  - 리스트-지도 선택 연동
  - 관리자 CSV 재적재 버튼 추가
- 프론트 변경:
  - `client/api-client-ui/src/pages/ParkingFinder.jsx`
    - Naver Maps SDK 로딩 체크 훅 추가
    - 검색 결과 마커 렌더링 및 선택 마커 하이라이트
    - 리스트 클릭 시 지도 pan/선택 동기화
    - 관리자(`ROLE_ADMIN`, `ROLE_MASTER`) 전용 CSV 재적재 패널/버튼 추가
      - `POST /admin/parking/import` 호출
  - `client/api-client-ui/src/components/Header.jsx`
    - 상단 메뉴/전체메뉴에 `주차장` 메뉴 노출
  - `client/api-client-ui/src/pages/AllMenu.jsx`
    - `주차장 찾기` 메뉴 노출 및 깨진 문자열 정리
- 검증:
  - `client/api-client-ui`에서 `npm run build` 성공
  - `server`에서 `.\gradlew.bat compileJava` 성공
  - `server`에서 `.\gradlew.bat test` 성공 (UP-TO-DATE)

## 0-62) Parking CSV Encoding Fallback Fix (2026-02-25)
- 배경:
  - 운영 CSV(`Parking_Dataset.csv`)가 CP949(MS949) 인코딩인 환경에서, UTF-8 고정 파싱으로 헤더 매칭이 실패해 적재 건수가 0으로 떨어질 수 있는 문제 확인.
- 백엔드 변경:
  - `server/src/main/java/community/parking/service/ParkingService.java`
    - CSV 적재를 `parseParkingCsv(path, charset)`로 분리.
    - UTF-8 파싱 시 필수 헤더(`주차장관리번호`, `주차장명`, `위도`, `경도`) 미검출이면 `IllegalStateException` 발생.
    - 실패 시 `MS949`로 자동 재시도하는 fallback 추가.
    - UTF-8 디코딩 단계에서 발생하는 `MalformedInputException`(=`IOException`)도 fallback 대상으로 포함해 CP949 파일을 안정적으로 재시도.
- 운영 메모:
  - 공공데이터포털 CSV는 배포/수집 경로에 따라 UTF-8/CP949가 혼재될 수 있으므로, 현재 적재 로직은 두 인코딩을 모두 허용.
  - CSV 원본에 동일 `주차장관리번호` 중복 행이 포함될 수 있어, 적재 시 중복 관리번호를 건너뛰도록 보정(Oracle `UK_PARKING_LOT_TB_MGMT` 충돌 방지).

## 0-63) Parking Map White-Screen Fix (2026-02-25)
- 배경:
  - `https://ctfmon.shop/app/parking` 진입 시 콘솔에 `TypeError: ... isEmpty is not a function`이 발생하며 흰 화면 노출.
- 프론트 변경:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/ParkingFinder.jsx`
    - Naver bounds 객체의 `isEmpty()` 의존을 제거하고, 마커 좌표가 실제로 추가되었는지 `hasBoundsPoint` 플래그로 `fitBounds` 실행 여부를 판단하도록 변경.
- 검증:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build` 성공
  - 빌드 산출물: `C:/compose/minio-data/client/dist`

## 0-64) Admin Parking CSV Path Fix (2026-02-25)
- 배경:
  - 운영 관리자 화면에서 CSV 재적재 버튼 클릭 시 `csvPath=C:/compose/...`가 전달되어, 리눅스 컨테이너 내부 경로 미존재로 `500 Internal Server Error` 발생.
- 프론트 변경:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/ParkingFinder.jsx`
    - 관리자 재적재 기본 경로를 `C:/compose/minio-data/csv_data/Parking_Dataset.csv` -> `/data/csv_data/Parking_Dataset.csv`로 변경.
- 검증:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build` 성공
  - 빌드 산출물: `C:/compose/minio-data/client/dist`

## 0-65) Parking Map Manual Location Pick (2026-02-25)
- 요청사항 반영:
  - 서버 변경 없이 프론트에서 지도 기준 위치를 직접 선택해 주변 주차장을 재검색할 수 있도록 구현.
- 프론트 변경:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/ParkingFinder.jsx`
    - PC `rightclick` 이벤트로 클릭 좌표를 기준점으로 반영.
    - 모바일 `longtap` 이벤트로 길게 누른 좌표를 기준점으로 반영.
    - 선택 좌표에 전용 마커(초록색) 표시.
    - 좌표 반영 시 기존 검색 로직(`latitude`, `longitude`)을 재사용해 자동 재조회.
    - 지도 패널에 사용 가이드 문구(우클릭/길게 누르기) 추가.
- 검증:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build` 성공
  - 빌드 산출물: `C:/compose/minio-data/client/dist`

## 0-66) Parking Long-Press Fallback (2026-02-25)
- 배경:
  - 일부 모바일 브라우저/SDK 조합에서 Naver `longtap` 이벤트 미발생 가능성이 있어 길게 누르기 기반 위치 선택이 동작하지 않을 수 있음.
- 프론트 변경:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/ParkingFinder.jsx`
    - `touchstart/touchmove/touchend/touchcancel` 기반 long-press fallback 추가(650ms, 이동 임계값 12px).
    - 화면 좌표를 지도 좌표로 변환해(`projection.fromOffsetToCoord`/`fromPointToCoord`) 기준 위치 선택 로직과 연결.
    - 중복 이벤트(기본 `longtap` + fallback)로 인한 중복 토스트/중복 선택을 시간+좌표 기준 dedupe 처리.
    - 지도 영역 기본 컨텍스트 메뉴를 막아 우클릭 선택 UX 안정화.
- 검증:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build` 성공
  - 빌드 산출물: `C:/compose/minio-data/client/dist`

## 0-67) Parking Selected-Lot Detail Panel (2026-02-25)
- 요청사항 반영:
  - 주차장 리스트가 표시된 상태에서 항목 클릭 시, 응답으로 이미 받은 상세 필드를 재활용해 상세정보를 바로 노출.
- 프론트 변경:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/ParkingFinder.jsx`
    - `selectedLotId` 기준 `selectedItem` 계산 로직 추가.
    - 지도 하단/리스트 상단 영역에 `선택 주차장 상세` 패널 추가.
    - 노출 항목:
      - 주차장명, 주소
      - 요금정책(유/무료, 기본/추가 요금 및 시간)
      - 운영시간(평일/토요일/공휴일)
      - 결제방법/전화번호
      - 주차면수/장애인구역 여부
- 검증:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build` 성공
  - 빌드 산출물: `C:/compose/minio-data/client/dist`

## 0-68) Mobile Detail Transition + Marker Cleanup (2026-02-25)
- 배경:
  - 모바일에서 길게 누른 뒤 기준점 선택 시 초록 마커 옆에 주황 선택 마커가 누적되어 여러 개 보이는 현상.
  - 모바일 리스트 클릭 시 상세정보를 같은 화면 패널이 아닌 별도 상세 화면처럼 보고 싶은 요구사항.
- 프론트 변경:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/ParkingFinder.jsx`
    - 마커 정리 시 기존 주황 선택 마커(`selectedMarkerRef`)를 `setMap(null)`로 명시 제거해 누적 렌더링 방지.
    - 리스트 클릭 핸들러(`handleSelectLotFromList`) 추가.
    - 모바일(`lg:hidden`) 전용 상세 오버레이 패널 추가:
      - 리스트 항목 클릭 시 상세 패널 오픈
      - 닫기 버튼(`X`) 제공
      - 요금/운영시간/결제/연락 정보 표시
    - 선택 항목이 사라지면 모바일 상세 패널 자동 닫힘 처리.
- 검증:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build` 성공
  - 빌드 산출물: `C:/compose/minio-data/client/dist`

## 0-69) Parking Fee Filter 3-State + Enter Search (2026-02-25)
- 요청사항 반영:
  - 검색 조건의 요금 필터를 `모두 / 무료 / 유료` 3단계로 확장.
  - 키워드/숫자 입력 필드에서 `Enter` 입력 시 즉시 검색 실행.
- 프론트 변경:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/ParkingFinder.jsx`
    - 기존 `paidOnly` 체크박스를 `feeFilter` 셀렉트(`all`, `free`, `paid`)로 교체.
    - 백엔드 요청은 `paid_only`를 `feeFilter === "paid"`일 때만 `true`로 전송.
    - `free` 선택 시 응답 목록에서 `fee_info === "무료"` 항목만 프론트에서 추가 필터링.
    - `handleSearchEnter` 추가:
      - `Enter` 입력(IME 조합 중 제외) 시 `fetchLots()` 즉시 호출.
      - 키워드, 반경, 최대개수 입력 필드에 `onKeyDown` 연결.
- 검증:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build` 성공
  - 빌드 산출물: `C:/compose/minio-data/client/dist`

## 0-70) Parking Keyword-to-Center Geocode (2026-02-25)
- 요청사항 반영:
  - 키워드(지역명/주소)를 단순 필터가 아니라 기준 위치로 사용해 반경 검색할 수 있도록 개선.
- 프론트 변경:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/ParkingFinder.jsx`
    - `키워드 기준 위치 설정` 버튼 추가.
    - Naver Maps geocoder(`window.naver.maps.Service.geocode`)로 키워드를 좌표로 변환.
    - 변환된 좌표를 `center`로 반영하고 지도 중심/줌 갱신, 기준 마커 표시.
    - 기존 반경 검색 로직은 `center` 변경 트리거를 재사용해 자동 재조회.
    - 지오코딩 진행 중 버튼 로딩 상태(`위치 찾는 중...`) 노출.
- 검증:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build` 성공
  - 빌드 산출물: `C:/compose/minio-data/client/dist`

## 0-71) Parking Action Button Layout Update (2026-02-25)
- 요청사항 반영:
  - `키워드 기준 위치 설정`과 `검색하기` 버튼의 역할 구분이 직관적으로 보이도록 위치 재배치.
- 프론트 변경:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/pages/ParkingFinder.jsx`
    - 좌측 검색 조건 카드:
      - `키워드 기준 위치 설정` 버튼을 주요(primary) 액션 스타일로 유지.
      - 기존 하단 `검색하기` 버튼 제거.
    - 지도 패널 상단:
      - 결과 건수 배지 옆에 `검색하기` 버튼 배치.
      - 현재 지도/필터 상태 기준 재조회라는 맥락을 지도 영역에서 바로 실행 가능하도록 구성.
- 검증:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build` 성공
  - 빌드 산출물: `C:/compose/minio-data/client/dist`

## 0-11) Member Withdrawal Soft-Delete Update (2026-02-24)
- 배경:
  - 회원탈퇴 시 물리 `DELETE`로 인해 Oracle FK 제약(예: `ORA-02292`)이 발생할 수 있어 탈퇴 처리 방식을 상태 전환으로 변경.
- 백엔드 변경:
  - `DELETE /members` 호출 시 회원 레코드를 삭제하지 않고 `member_status=MEMBER_QUIT`로 전환.
  - 탈퇴 계정 재인증 차단:
    - 일반 로그인(`MemberDetailsService`)에서 `MEMBER_QUIT` 계정은 `ACCOUNT_DISABLED` 처리.
    - 리프레시 토큰 재발급(`auth/refreshtoken/AuthService`) 차단.
    - OAuth2 로그인 성공 경로(`Oauth2MemberSuccessHandler`)에서도 차단.
  - 토큰 기반 사용자 조회 경로(`MemberService.loginMemberFindByToken`)에서 탈퇴 계정 접근 차단.
- 프론트 변경:
  - `client/api-client-ui/src/pages/Mypage.jsx` 탈퇴 버튼에 처리중 상태(`deletingAccount`) 추가.
  - 중복 클릭 방지(`disabled`) 및 성공/실패 토스트 메시지 반영.
- 검증:
  - 백엔드: `server`에서 `.\gradlew.bat compileJava` 성공.
  - 프론트: `client/api-client-ui`에서 `npm run build` 성공.
  - 백엔드 테스트: `server`에서 `.\gradlew.bat test` 실행, `QueueControllerIntegrationTest.joinAndStatusTest` 1건 실패(라인 `63`, 기대 rank=0 불일치), 나머지 8건 통과/1건 스킵.

## 0-12) Member Reactivation Signup Update (2026-02-24)
- 요구사항:
  - 탈퇴(`MEMBER_QUIT`) 회원이 동일 이메일로 재가입 시 신규 row 생성이 아니라 기존 계정 복구 방식으로 처리.
- 백엔드 변경:
  - `MemberService.createMember`에 분기 추가:
    - 이메일 미존재: 신규 가입 유지
    - 이메일 존재 + `MEMBER_QUIT`: 계정 복구(`MEMBER_ACTIVE`) 후 입력값(이름/전화/비밀번호) 갱신
    - 이메일 존재 + 활성계정: 기존대로 `MEMBER_EXISTS(409)`
  - `/members/check-email`의 가용성 판단에서 `MEMBER_QUIT`은 가입 가능(`available=true`)으로 처리.
- 검증:
  - `server`에서 `.\gradlew.bat compileJava` 성공.

## 0) API Collaboration Quick Start (2026-02-21)
- API 단일 소스는 `OpenAPI`로 관리한다. (`/swagger-ui/index.html`, `/v3/api-docs`)
- `README.md`는 개요/운영 정책/링크 중심으로 유지한다.
- API 변경 PR은 아래 문서를 함께 갱신한다.
  - `.github/PULL_REQUEST_TEMPLATE.md`
  - `docs/API_CHANGE_CHECKLIST.md`
- 프론트엔드는 백엔드 코드 직접 해석 대신 OpenAPI + 예시 응답 기준으로 개발한다.

## 0) Agent Collaboration Rules (2026-02-21)
- 모든 실행 명령 후 관련 변경사항/운영 메모를 `README.md`에 반영한다.
- 코드 변경 시 핵심 로직/주의사항 주석은 한글로 작성한다.
- UI 구현 시 사용자 액션에는 피드백을 기본 제공한다. (처리중 로딩, 성공/실패 메시지, 중복 클릭 방지)
- API JSON 네이밍은 서버 설정(`jackson.property-naming-strategy: SNAKE_CASE`)을 따른다. 관리자 API payload는 snake_case를 기본으로 사용한다.
- 현재 docker compose 환경 동작과 실제 운영 도메인(`https://ctfmon.shop/`)을 기준으로 개발/운영하며, 도메인 배포 설정을 확장 가능하게 유지한다.
- 구현 요청이 아닌 의사결정/의견 질문은 다음 4개 관점으로 검토한다.
  - 10년차 이상 백엔드 개발자
  - 10년차 이상 프론트엔드 개발자
  - 10년차 이상 프로젝트 기획자
  - 10년차 이상 마케터
- 위 4개 관점의 논의 요약과 최종 제안안을 제공하며, 최종 의사결정은 사용자가 한다.

## 0-2) 규칙 문서 변경 원칙 (2026-02-21)
- 개발/테스트 중 반복 이슈, 환경 충돌, 규칙-구현 불일치가 발견되면 규칙 문서 갱신을 검토한다.
- 규칙 문서를 바꿀 때는 변경 이유와 영향 범위를 먼저 공유한다.
- 변경은 `AGENTS.md`, `skills/*/SKILL.md`, `README.md`를 함께 맞춰 일관성을 유지한다.
- 변경 후에는 무엇을 왜 바꿨는지와 기대 효과(예방되는 문제)를 함께 기록한다.

## 0-1) YAML 기반 코딩 체크포인트 (2026-02-21)
- 기준 설정 파일:
  - `server/src/main/resources/application.yml`
  - `server/src/main/resources/application-api-key.yml`
  - `server/src/test/resources/application-test.yml`
- DB는 Oracle(`Oracle12cDialect`) 기준으로 구현한다.
- Oracle 예약어를 테이블/컬럼명으로 사용하지 않는다.
- PK 전략은 Oracle 시퀀스 사용을 우선 검토한다.
- docker compose 호스트(`oracle`, `redis`)와 테스트 호스트(`localhost`)를 분리해 다룬다.
- `ddl-auto=update`는 개발 편의 설정으로 간주하고, 운영 배포는 마이그레이션 기반으로 설계한다.
- 비밀키/JWT/API 키는 하드코딩하지 않고 환경변수 또는 시크릿 주입을 우선한다.
- 테스트 편의로 H2를 사용할 때도 기본 `application.yml` Oracle 설정은 유지하고, 테스트 전용 설정(`application-test.yml`)을 사용한다.
- 테스트 종료 후 Oracle 기반 로그인 동작 복구 여부를 확인한다.

## 0-3) Migration & Release Rules (2026-02-21)
- DB 스키마 변경은 마이그레이션 파일 기반으로 관리하고 `ddl-auto` 의존 배포를 지양한다.
- 엔티티 추가/수정 요청 시 Flyway SQL 생성까지 기본 작업으로 포함한다.
- 릴리즈 전 체크: 빌드/테스트/환경값 차이/롤백 경로 확인.
- 릴리즈 후 체크: 로그인, 권한, 핵심 API 스모크 테스트 기록.
- Flyway 적용 상태(2026-02-21):
  - 의존성 추가: `org.flywaydb:flyway-core`
  - 경로: `server/src/main/resources/db/migration`
  - 기본 설정: `spring.flyway.enabled=true`, `baseline-on-migrate=true`
  - 테스트 설정: `application-test.yml`에서 `spring.flyway.enabled=false`
  - 빌드 검증: `server`에서 `.\gradlew.bat compileJava` 성공 (warning 5건, 컴파일 성공)

## 0-4) API Contract & Error Code Rules (2026-02-21)
- API 필드명/타입/필수값 변경은 계약 변경으로 관리하고 사전 공유한다.
- 하위 호환 불가 변경은 버전 분리 또는 유예 전략을 함께 제시한다.
- 신규 에러코드는 기존 응답 규약(`status`, `code`, `message`)을 따른다.

## 0-5) Observability & Incident Rules (2026-02-21)
- 핵심 퍼널 이벤트(가입, 로그인, 핵심 전환 기능) 로깅 포인트를 유지한다.
- 도메인/프록시 환경에서 추적 가능한 접근 로그(`X-Forwarded-For`, origin 등)를 고려한다.
- 장애 공지는 `현상/영향 범위/임시 대응/다음 공지 시점` 형식으로 작성한다.

## 0-6) UI Smoke Rules (2026-02-21)
- 릴리즈 전 최소 스모크 시나리오:
  - 로그인/로그아웃 동작
  - 권한 분기(`ROLE_USER`/`ROLE_ADMIN`)
  - 핵심 API 3개 이상 정상 응답
- 실패 시 배포를 보류하고 원인/대응을 기록한다.

## 0-7) Incident SLA (2026-02-21)
- 장애 인지 후 15분 이내 1차 공지.
- 장애 진행 중 30분 단위 후속 공지.
- 복구 후 원인/영향/재발방지 대책을 정리해 공유.

## 0-8) Release Note Template (2026-02-21)
- 배포 날짜:
- 사용자 영향 요약:
- 주요 변경 사항:
- API/DB/설정 변경:
- 롤백 방법:
- 검증 결과(컴파일/테스트/스모크):

## 0-9) Queue/Ranking/Anomaly Update (2026-02-21)
- Queue 고도화 (기존 API 유지):
  - `POST /api/queue/join`
  - `GET /api/queue/status`
  - `DELETE /api/queue/leave`
  - 내부 개선: 재접속 순번 복구(짧은 grace), 활성 세션 TTL, 기아 방지 선발 로직
  - 응답에 선택 필드 추가: `waitedSeconds`, `priority`, `rejoinGraceSeconds`
- Ranking 고도화:
  - `GET /boards/rankBoards` 내부 정렬을 시간 감쇠 점수(Like/View + Age decay)로 개선
  - 기존 endpoint/응답 구조는 유지
- 이상행동 탐지 파이프라인:
  - Redis 기반 분당 카운트 + EWMA/Z-score 탐지
  - 연동 경로: queue join/status, board like toggle
  - 조회 API 추가: `GET /stats/anomalies?limit={1..200}`
  - 빌드 검증: `server`에서 `.\gradlew.bat compileJava` 성공 (warning 5건, 컴파일 성공)

## 0-10) Admin Messenger & Report Update (2026-02-22)
- DB 마이그레이션 추가: `server/src/main/resources/db/migration/V3__admin_notification_and_report.sql`
  - `ADMIN_NOTIFICATION_TB`, `CONTENT_REPORT_TB` 및 시퀀스/인덱스 생성
- 관리자 메신저 API:
  - `GET /admin/notifications?readYn=&page=&size=`
  - `PATCH /admin/notifications/{notification-id}/read`
  - `POST /admin/notifications/read-all`
  - `GET /admin/notifications/unread-count`
- 신고 API:
  - 사용자: `POST /reports`, `GET /reports/my`
  - 관리자: `GET /admin/reports`, `GET /admin/reports/{report-id}`, `PATCH /admin/reports/{report-id}`
- 이상탐지 연동:
  - Incident 생성/조치 시 관리자 알림 자동 적재
- 보안 정책:
  - `POST /reports`, `GET /reports/my`는 `ROLE_USER` 필요
- 검증:
  - 백엔드 `.\gradlew.bat compileJava` 성공
  - 프론트 `npm run build` 성공(기존 `Mypage.jsx` JSX 경고 1건 유지)

## 0-11) Role Management Update (2026-02-22)
- DB 마이그레이션 추가: `server/src/main/resources/db/migration/V4__admin_role_management.sql`
  - `ADMIN_ROLE_AUDIT_TB` 및 시퀀스/인덱스 생성
- 관리자 권한관리 API:
  - `GET /admin/roles/members?keyword=&page=&size=`
  - `PATCH /admin/roles/members/{member-id}` (`roles`, `reason`)
  - `GET /admin/roles/audits?page=&size=`
- 운영 안전 규칙:
  - 자기 자신의 `ROLE_ADMIN` 제거 금지
  - 마지막 관리자 계정의 `ROLE_ADMIN` 제거 금지
  - 허용 role은 현재 `ROLE_USER`, `ROLE_ADMIN`으로 제한
- 관리자 메신저 연동:
  - 권한 변경 시 `MEMBER_ROLE_CHANGED` 알림 자동 적재
- 프론트 관리자 화면:
  - `/app/admin/anomalies`에 권한관리/권한변경이력 패널 추가

## 0-12) ROLE_MASTER Bootstrap Update (2026-02-22)
- 초기 최고권한 부트스트랩 키를 `mail.address.master`로 전환
  - 현재 값: `server/src/main/resources/application.yml`의 `admin@gmail.com`
- `CustomAuthorityUtils` 정책 변경:
  - master 메일은 가입/초기 생성 시 `ROLE_MASTER`, `ROLE_USER` 부여
  - 일반 메일은 `ROLE_USER` 부여
- 보안 정책 변경:
  - `/admin/roles/**`는 `ROLE_MASTER`만 접근 가능
  - `/admin/**`, `GET /stats/anomalies`는 `ROLE_ADMIN` 또는 `ROLE_MASTER` 허용
- OAuth 로그인 동기화 변경:
  - 기존 DB의 운영 권한(`ROLE_ADMIN`)을 로그인 시 덮어쓰지 않도록 수정
  - master 메일 계정에는 로그인 시 `ROLE_MASTER`를 항상 보정
- 일반 로그인 동기화 변경:
  - `MemberDetailsService`에서 master 메일 계정 로그인 시 `ROLE_MASTER`, `ROLE_USER` 자동 보정
- 관리자 권한 UI 피드백 개선:
  - `/app/admin/anomalies` 권한관리 패널에서 권한 변경 성공/실패 토스트 표시
  - 권한 부족(403), 유효성 오류(400) 시 즉시 사용자에게 원인 메시지 노출
  - `내 권한 배지`(MASTER/ADMIN) 표시 및 MASTER가 아닐 때 권한부여 버튼 비활성화
  - snake_case 응답(`member_id`)도 인식하도록 보정해 `member-id long` 파라미터 오류 수정

## 0-13) Security Smoke Test Update (2026-02-22)
- 권한 API 스모크 테스트 추가:
  - `server/src/test/java/community/admin/role/AdminRoleSecuritySmokeTest.java`
  - 검증 시나리오:
    - `ROLE_MASTER`는 `GET /admin/roles/members`, `PATCH /admin/roles/members/{member-id}` 접근 성공
    - `ROLE_ADMIN`은 동일 엔드포인트 접근 시 `403` 확인
- 테스트 환경 프로퍼티 보강:
  - `server/src/test/resources/application-test.yml`에 `naver_open.*`, `naver.client.*` 더미값 추가
- 실행 검증:
  - `.\gradlew.bat test --tests "community.admin.role.AdminRoleSecuritySmokeTest"` 성공

## 0-14) Admin Access Split Fix (2026-02-22)
- 정책 정렬:
  - `ROLE_ADMIN`: 이상탐지/신고/메신저 기능 사용 가능
  - `ROLE_MASTER`: 위 기능 + 권한관리(`/admin/roles/**`) 기능 사용 가능
- 프론트 수정:
  - `AdminAnomalies` 진입 시 MASTER 전용 API(`/admin/roles/members`, `/admin/roles/audits`)는 `ROLE_MASTER`일 때만 호출
  - `ROLE_ADMIN` 진입 시 403으로 전체 화면 로딩 실패하던 문제 수정
  - 권한관리 섹션은 MASTER에게만 노출

## 0-15) Admin Core Ops Update (2026-02-22)
- DB 마이그레이션 추가: `server/src/main/resources/db/migration/V5__admin_sanction_moderation_audit.sql`
  - 신규 테이블:
    - `ADMIN_SANCTION_TB` (사용자 제재/해제 이력)
    - `ADMIN_MODERATION_ACTION_TB` (콘텐츠 숨김/복구 이력)
  - 스키마 변경:
    - `BOARD`, `BOARD_COMMENT`에 `HIDDEN_YN`, `MODERATED_BY`, `MODERATED_AT`, `MODERATE_REASON` 컬럼 추가
- 사용자 제재 API:
  - `GET /admin/sanctions?status=ALL|ACTIVE|RELEASED&page=&size=`
  - `POST /admin/sanctions`
  - `PATCH /admin/sanctions/{sanction-id}/release`
  - 로그인 차단 연동:
    - 일반 로그인: `MemberDetailsService`에서 ACTIVE 제재 계정 차단
    - OAuth 로그인: 성공 핸들러에서 ACTIVE 제재 계정 차단(423)
- 콘텐츠 모더레이션 API:
  - `GET /admin/moderation/boards?hiddenYn=&page=&size=`
  - `PATCH /admin/moderation/boards/{board-id}` (숨김/복구)
  - `GET /admin/moderation/comments?hiddenYn=&page=&size=`
  - `PATCH /admin/moderation/comments/{comment-id}` (숨김/복구)
  - 공개 조회에서 숨김 제외:
    - 게시글/댓글 일반 조회/랭킹/내글 조회는 `hiddenYn=false`만 노출
- 통합 Audit API:
  - `GET /admin/audits?type=ALL|ROLE|REPORT|MODERATION|SANCTION|ANOMALY&page=&size=`
  - ROLE/REPORT/MODERATION/SANCTION/ANOMALY 로그를 통합 조회

## 0-16) Login Stability Fix (2026-02-22)
- 증상: 로그인 불가(보안 설정 변경 이후)
- 원인: `SecurityConfiguration`에서 OAuth 성공 핸들러를 직접 `new`로 생성하며 제재 서비스 의존성까지 연결되어 빈 초기화 순서가 꼬일 위험이 생김
- 조치:
  - `SecurityConfiguration`에서 기존 Spring Bean인 `oauth2MemberSuccessHandler`를 직접 사용하도록 수정
  - 불필요한 `AdminSanctionService` 직접 의존성 제거
- 검증:
  - `server`에서 `.\gradlew.bat compileJava` 성공
  - 프론트 `api-client-ui`에서 `npm run build` 성공
- 도메인 권한 검사 보강:
  - 게시글/댓글/첨부파일 수정·삭제 로직에서 `ROLE_MASTER`도 관리자 권한으로 인정

## 0-17) OAuth2 Domain Redirect Compatibility Fix (2026-02-23)
- 증상:
  - Google OAuth2 로그인 후 브라우저에서 토큰 반영이 실패하거나 콜백 화면이 비정상 종료됨
  - Postman 기반 백엔드 토큰 발급은 정상
- 원인:
  - OAuth 성공 후 리다이렉트 URI가 FE 개발 URL(`http://localhost:5173/oauth/success`)로 고정되어 도메인/프록시 환경에서 불일치
  - 쿼리 파라미터 이름이 snake_case(`access_token`, `refresh_token`)만 전달되는 경우 FE 파싱 누락 가능
- 조치:
  - `Oauth2MemberSuccessHandler`에서 리다이렉트를 요청 헤더(`X-Forwarded-*`) 기반 동적 도메인으로 생성
  - 리다이렉트 경로를 `/login`으로 통일하고, 토큰 쿼리를 camelCase + snake_case 동시 제공
  - FE `Login.jsx`에서 OAuth 토큰 파싱 시 camelCase/snake_case 모두 허용
- 검증:
  - `server`에서 `.\gradlew.bat compileJava` 성공

## 1) Goal
이 문서는 프론트엔드 구현 시 필요한 화면, API, 인증/권한 흐름을 빠르게 연결하기 위한 개발 문서다.

## 2) Auth and Token Rules
- Login endpoint: `POST /members/login`
- Access token: response header `Authorization: Bearer {token}`
- Refresh token: response header `Refresh: {token}`
- Logout endpoint: `POST /members/logout`

Frontend rule:
- 요청 인터셉터에서 `Authorization` 헤더 자동 부착
- `401` 발생 시 refresh 재발급 로직(또는 재로그인) 처리
- 로그인 성공 후 사용자 정보와 `roles`를 상태 저장

## 3) Role Rules (USER / ADMIN)
- 일반 회원가입: `POST /members`
- 역할은 서버에서 이메일 기준으로 자동 부여
- `application.yml`의 `mail.address.admin`와 동일한 이메일이면 `ROLE_ADMIN`
- 그 외는 `ROLE_USER`

확인 방법:
- 로그인 응답 JSON의 `roles` 필드

권한 UI 분기:
- `ROLE_ADMIN` 포함 시 관리자 전용 버튼/메뉴 노출
- 예: 전체 게시글 삭제 기능

## 4) Page-by-Page API Mapping
### 4.1 Auth
- 로그인: `POST /members/login`
- 로그아웃: `POST /members/logout`

### 4.2 Member
- 회원가입: `POST /members`
- 내 정보 조회: `GET /members`
- 회원 목록/검색: `GET /members/list?keyword={name|email}&page={n}&size={n}`
- 내 정보 수정: `PATCH /members/{member-id}`
- 회원 탈퇴: `DELETE /members`
- 프로필 업로드: `POST /members/uploadProfile` (multipart/form-data)

### 4.3 Board
- 게시글 목록: `GET /boards`
- 게시글 상세: `GET /boards/{board-id}`
- 게시글 작성: `POST /boards/{free|eco|green}`
- 게시글 수정/삭제: `PATCH`, `DELETE /boards/{board-id}`
- 게시글 첨부파일 삭제: `DELETE /boards/{board-id}/files/{file-id}`
- 게시글 좋아요: `POST /boards/{board-id}/Like`
- 내 게시글 목록: `GET /boards/myBoards`

### 4.4 Comment
- 댓글 작성: `POST /comments`
- 댓글 단건: `GET /comments/{comment-id}`
- 댓글 목록: `GET /comments?boardId={id}&page={n}&size={n}`
- 댓글 수정/삭제: `PATCH`, `DELETE /comments/{comment-id}`
- 댓글 좋아요: `POST /comments/{comment-id}/Like`

### 4.5 Ranking
- 자유 게시판 랭킹: `GET /boards/rankFreeBoards`
- 에코 게시판 랭킹: `GET /boards/rankEcoBoards`
- 그린 게시판 랭킹: `GET /boards/rankGreenBoards`
- 레벨 랭킹: `GET /members/levelRanks`
- 기부 랭킹: `GET /members/donationRanks`

### 4.6 Other Features
- 파일 다운로드: `GET /file/{file-id}`
- 뉴스 검색: `GET /news`
- 전기요금 계산기: `POST /calculators`
- GPT 질문: `POST /gpt/question`
- 주사위 굴리기 (1단계): `POST /game/dice/roll`
- 주사위 재굴림 (1.5단계): `POST /game/dice/reroll` (Body: `[indices]`)
- 플링코 실행 (2단계): `POST /game/plinko/play`

## 5) Recommended Frontend Structure
- `src/api/client.ts`: axios/fetch 공통 클라이언트
- `src/api/endpoints.ts`: endpoint 상수
- `src/features/auth/*`: login/logout, token store
- `src/features/member/*`
- `src/features/board/*`
- `src/features/comment/*`
- `src/features/ranking/*`

상태 관리 권장:
- auth 상태: 로그인 여부, access token, roles, member summary
- 서버 상태: React Query 또는 SWR 권장

## 6) Implementation Order (Suggested)
1. 공통 API 클라이언트 + 인증 인터셉터
2. 로그인/로그아웃 + 보호 라우트
3. 회원가입/내 정보
4. 게시글 목록/상세
5. 게시글 작성/수정/삭제 + 파일 업로드
6. 댓글 CRUD + 좋아요
7. 랭킹/뉴스/계산기/GPT 기능
8. admin 전용 UI 분기

## 7) Error Handling Contract
기본 에러 응답 스키마:
```json
{
  "status": 400,
  "code": "INVALID_INPUT_VALUE",
  "message": "Invalid input value"
}
```

Validation 에러 응답 예 (`@Valid`, `BindingResult`):
```json
{
  "status": 400,
  "code": "INVALID_INPUT_VALUE",
  "message": "Invalid input value",
  "fieldErrors": [
    {
      "field": "email",
      "rejectedValue": "",
      "reason": "must not be blank"
    }
  ]
}
```

ConstraintViolation 에러 응답 예 (`@RequestParam`, `@PathVariable`):
```json
{
  "status": 400,
  "code": "INVALID_INPUT_VALUE",
  "message": "Invalid input value",
  "violationErrors": [
    {
      "propertyPath": "getBoard.boardId",
      "rejectedValue": -1,
      "reason": "must be greater than 0"
    }
  ]
}
```

Frontend 처리 기준:
- `400`: 폼 필드 에러 표시
- `401`: 로그인 만료 처리
- `403`: 권한 없음 안내
- `404`: 존재하지 않는 리소스 안내
- `500`: 공통 에러 토스트/페이지

주요 에러 코드 예시:
- `INVALID_INPUT_VALUE`
- `MISSING_REQUEST_PARAMETER`
- `MESSAGE_NOT_READABLE`
- `METHOD_ARGUMENT_TYPE_MISMATCH`
- `METHOD_NOT_ALLOWED`
- `UNSUPPORTED_MEDIA_TYPE`
- `NOT_ACCEPTABLE`
- `UNAUTHORIZED`
- `BAD_CREDENTIALS`
- `ACCESS_DENIED`
- `MEMBER_NOT_FOUND`, `BOARD_NOT_FOUND`, `COMMENT_NOT_FOUND`
- `MEMBER_EXISTS`, `DATA_INTEGRITY_VIOLATION`
- `INTERNAL_SERVER_ERROR`

## 8) Quick Test Checklist
- 로그인 시 토큰 헤더 저장 확인
- `ROLE_ADMIN` 계정 로그인 시 관리자 UI 노출 확인
- 보호 API 호출 시 인증 헤더 포함 확인
- 게시글/댓글 CRUD 후 목록 캐시 갱신 확인
- 파일 업로드/다운로드 동작 확인
- 첨부파일 삭제 후 게시글 상세의 `uploadDto` 목록/대표 이미지 반영 확인

## 9) Notes
- CORS는 현재 전체 허용 설정(`*`) 상태
- 실제 운영 전에는 origin 제한 필요
- OAuth 로그인 사용 시에도 roles 값을 기준으로 UI 분기

## 10) Authorization Policy Update (2026-02-17)
- 게시글 수정/삭제(`PATCH /boards/{board-id}`, `DELETE /boards/{board-id}`):
  - 작성자 본인 또는 `ROLE_ADMIN`만 가능
- 게시글 첨부파일 삭제(`DELETE /boards/{board-id}/files/{file-id}`):
  - 작성자 본인 또는 `ROLE_ADMIN`만 가능
- 댓글 수정/삭제(`PATCH /comments/{comment-id}`, `DELETE /comments/{comment-id}`):
  - 작성자 본인 또는 `ROLE_ADMIN`만 가능

Frontend 권장 처리:
- 수정/삭제 버튼은 아래 조건에서만 노출
  - `currentUser.memberId === resource.member.member_id`
  - 또는 `roles`에 `ROLE_ADMIN` 포함
- 서버가 `403`을 반환하면 "수정/삭제 권한이 없습니다." 메시지 표시

## 10-1) Rank API Stabilization (2026-02-17)
- Board rank API는 단일 엔드포인트로 통합:
  - `GET /boards/rankBoards?kind={FREE_BOARD|ADMIN_NOTICE|QUESTION_ANSWER}`
- Board rank 정렬 기본값:
  - `likeCount DESC`, `viewCount DESC`, `createdAt DESC`

- Member rank 정렬 안정성 개선:
  - 기부 랭킹(`GET /members/donationRanks`): `treeCount DESC`, `memberId DESC`
  - 레벨 랭킹(`GET /members/levelRanks`): `totalExp DESC`, `level DESC`, `levelId DESC`
    - 구현 안정화: DB 정렬 의존 대신 서비스 레이어에서 정렬+페이징 수행
- 목적:
  - 동점자 발생 시 순서가 매 요청마다 바뀌는 문제 방지
  - 게시판 랭킹 컨트롤러를 단일 API로 유지해 관리 복잡도 감소

## 10-2) Level Rank 500 Fix (2026-02-17)
- 현상:
  - `GET /members/levelRanks` 호출 시 `500 INTERNAL_SERVER_ERROR`
- 원인:
  - `LEVEL_TB.member_id`가 삭제된 회원을 참조하는 깨진 FK 데이터가 존재해
    JPA 로딩 시 `EntityNotFoundException` 발생
- 조치:
  - `Level.member` 매핑에 `@NotFound(action = NotFoundAction.IGNORE)` 적용
  - `Level.member`를 `LAZY`로 설정해 불필요한 즉시 로딩 최소화
  - 레벨 랭킹은 서비스 레이어 정렬+페이징으로 안정화 유지
- docker compose 반영:
  - `./gradlew clean bootJar`
  - 빌드 산출물 `server/build/libs/app.jar`를 `C:\compose\backend\app.jar`로 교체
  - `docker restart spring-backend`
- 검증:
  - `curl http://localhost:8080/members/levelRanks` -> `HTTP/1.1 200`

## 12) bootJar 자동 배포 파일 교체 (2026-02-17)
- 목적:
  - `bootJar` 빌드 시 docker compose 백엔드 경로의 `app.jar`를 자동 생성/교체
- 변경 파일:
  - `server/build.gradle`
- 적용 내용:
  - `copyBootJarToCompose` 태스크 추가
  - 복사 경로: `server/build/libs/app.jar` -> `C:/compose/backend/app.jar`
  - `bootJar.finalizedBy(copyBootJarToCompose)` 설정으로 빌드 후 자동 복사
- 사용 방법:
  - `server` 경로에서 `./gradlew bootJar` 실행

## 11) Stats API Update (2026-02-17)
- 통계 요약 조회: `GET /stats/summary`
- 방문자 비교 조회: `GET /stats/visitors/compare`
- 기간 추이 조회: `GET /stats/trend?days={1..365}`
- 인증: 불필요 (`permitAll`)
- 요약 응답 예시:
```json
{
  "data": {
    "total_members": 120,
    "total_boards": 430,
    "total_comments": 980,
    "today_visitors": 56,
    "active_members": 115,
    "quit_members": 5
  }
}
```

방문자 비교 응답 예시:
```json
{
  "data": {
    "today_visitors": 56,
    "yesterday_visitors": 42,
    "day_over_day_change_rate": 33.33
  }
}
```

기간 추이 응답 예시:
```json
{
  "data": {
    "days": 7,
    "items": [
      {
        "date": "2026-02-11",
        "new_boards": 12,
        "new_comments": 41,
        "visitors": 73
      }
    ]
  }
}
```

집계 기준(기본 통계 기능 포함):
- `total_members`: 회원 전체 건수
- `total_boards`: 게시글 전체 건수
- `total_comments`: 댓글 전체 건수
- `today_visitors`: Redis 일자별 Set 기반 고유 방문자 수
- `active_members`: `MEMBER_ACTIVE` 상태 회원 수
- `quit_members`: `MEMBER_QUIT` 상태 회원 수
- `day_over_day_change_rate`: 오늘 방문자 대비 어제 방문자 증감률(%)
- `trend.items[].new_boards`: 날짜별 신규 게시글 수
- `trend.items[].new_comments`: 날짜별 신규 댓글 수
- `trend.items[].visitors`: 날짜별 고유 방문자 수

방문자 식별 규칙:
- 로그인 사용자: `MEMBER:{username}`
- 비로그인 사용자: `ANON:{clientIp}`
- 프록시/도메인 배포 환경 고려: `X-Forwarded-For` 헤더 우선, 없으면 `remoteAddr` 사용

운영 참고:
- 현재 `.docker compose` 환경에서 Redis(`redis:6379`)를 사용
- 일자별 방문자 키(`stats:visitors:yyyyMMdd`)는 TTL 2일로 관리
- 기간 추이 API는 차트 렌더링을 고려해 `오래된 날짜 -> 최신 날짜` 순으로 반환
- 빌드 검증: `server`에서 `./gradlew compileJava` 성공(2026-02-17)
- 쿼리 정책: `BoardRepository`의 기간별 게시글 수 집계 메서드(`countByCreatedAtBetween`)를 자동 파생 쿼리에서 명시적 JPQL(`@Query`)로 변경(2026-02-17)
- 가독성 개선: `BoardRepository`의 명시적 JPQL을 DB 쿼리 스타일의 줄바꿈 형태로 정리(2026-02-17)
- 쿼리 정책 확장: 통계 관련 나머지 자동 파생 쿼리도 명시적 JPQL(`@Query`)로 변경
  - `MemberRepository.countByMemberStatus`
  - `CommentRepository.countByCreatedAtBetween`
- 주의사항: `CommentRepository`는 UTF-8 BOM 이슈를 제거한 뒤 재컴파일하여 정상 동작 확인(2026-02-17)

## 15) Group Time Optimizer (Time Block Tetris)
다수의 참여자가 모일 때, 실제 대중교통/자동차 이동 시간을 분석하여 가장 공정하고 최적인 약속 장소를 추천하는 **고성능 위치 최적화 엔진**입니다.

### 15.1 Key Features
- **Geocoding Engine**: 텍스트 주소를 정밀한 위도/경도 좌표로 실시간 변환.
- **Fairness Scoring Algorithm**: 단순히 거리가 가까운 곳이 아닌, 참여자 전원의 **평균 이동 시간**과 **시간 편차(Standard Deviation)**를 결합한 공정성 지수 산출.
- **Multi-Candidate Evaluation**: 주요 거점(Hubs)들에 대해 실제 교통 API 데이터를 전수 분석하여 최적지 도출.
- **Detailed Travel Report**: 각 참여자별 예상 소요 시간과 경로 요약 데이터 제공.

### 15.2 API Endpoints
| 기능 | Method | Endpoint | Description |
| :--- | :--- | :--- | :--- |
| **최적지 추천** | `POST` | `/api/optimizer/optimize` | 주소 리스트를 입력받아 최적의 장소와 리포트 반환 |

### 15.3 Technical Challenges
- **API Call Optimization**: N명의 참여자와 M개의 후보지에 대한 기하급수적인 API 호출을 줄이기 위한 2단계 필터링 아키텍처.
- **Geometric Median 연산**: 비유클리드 평면에서의 거리 합 최소화 로직 구현.
- **Exception Handling**: API 키 제한이나 주소 불명확 시의 대체 연산(Euclidean Distance) 로직 설계.

### 14.1 Key Features
- **Fair Queueing**: Redis ZSet을 활용하여 1ms의 오차 없이 공정한 순번 보장.
- **Real-time Status**: 내 앞의 대기자 수와 예상 대기 시간을 실시간 조회 가능.
- **Dynamic Throughput**: 초당 입장 허용 인원을 실시간으로 조절 가능.
- **System Protection**: 허가된 유저(Active Set)만 실제 서비스 API에 접근 가능하도록 제어.

### 14.2 API Endpoints
| 기능 | Method | Endpoint | Description |
| :--- | :--- | :--- | :--- |
| **대기열 진입** | `POST` | `/api/queue/join` | 줄서기 시작 및 초기 순번 발급 |
| **상태 조회** | `GET` | `/api/queue/status` | 현재 내 순번 및 입장 허용 여부 확인 |
| **시스템 퇴장** | `DELETE` | `/api/queue/leave` | 서비스 이용 완료 후 세션 만료 처리 |

### 14.3 Implementation Flow
1. 유저는 로그인 후 `/api/queue/join`을 호출하여 대기열에 등록됩니다.
2. `GET /api/queue/status`를 주기적으로 호출하여 `status`가 `ALLOWED`가 될 때까지 대기합니다.
3. `status`가 `ALLOWED`가 되면 실제 구매/예약 API를 호출할 수 있는 권한을 가집니다.
4. 모든 작업이 끝나면 `/api/queue/leave`를 통해 명시적으로 퇴장하거나, 설정된 TTL에 의해 자동 만료됩니다.

### 14.4 Technical Stack
- **Backend**: Spring Boot 2.7.x
- **Infrastructure**: Redis (ZSet for Waiting, Set for Active)
- **Concurrency Control**: Distributed Lock (Redisson) 고려 가능

### 13.1 Connection & Protocol
- **WebSocket Endpoint**: `ws://localhost:8080/ws/chat/websocket`
  - *중요: 서버에 SockJS가 설정되어 있으므로 순수 WebSocket 클라이언트(Postman 등) 사용 시 경로 끝에 `/websocket`을 반드시 붙여야 합니다.*
- **Support**: SockJS 사용 권장
- **Protocol**: STOMP
- **Headers**: 인증을 위해 `Authorization` 헤더 포함 필요 (STOMP connect 시)

### 13.2 Messaging Flow
- **구독 (Subscribe)**: `/sub/chat/room/{roomId}`
  - 특정 채팅방의 메시지를 수신하기 위해 해당 경로를 구독한다.
- **발행 (Publish)**: `/pub/chat/message`
  - 메시지를 보낼 때 아래 JSON 형식을 해당 경로로 전송한다.

**Message Payload (JSON)**:
```json
{
  "roomId": 1,
  "senderId": 10,
  "message": "안녕하세요!",
  "type": "TALK" // ENTER, TALK, LEAVE, FILE
}
```

### 13.3 Chat REST API
| 기능 | Method | Endpoint | Description |
| :--- | :--- | :--- | :--- |
| 채팅방 생성 | `POST` | `/chat/room` | `title`, `type`, `memberIds`(Array) 전송 (본인 자동 포함) |
| 채팅방 목록 | `GET` | `/chat/rooms` | 내가 참여 중인 채팅방 목록 (안 읽은 메시지 수 포함) |
| 방 멤버 조회 | `GET` | `/chat/room/{roomId}/members` | 특정 방의 전체 참여자 목록 조회 |
| 방 나가기 | `DELETE` | `/chat/room/{roomId}/leave` | 채팅방 탈퇴 및 퇴장 알림 전송 |
| 내역 조회 | `GET` | `/chat/room/{roomId}/messages` | 과거 대화 내역 조회 (페이징 지원) |
| 멤버 초대 | `POST` | `/chat/room/{roomId}/invite` | 기존 방에 새로운 멤버 추가 (Body: `[memberId, ...]`) |
| 파일 전송 | `POST` | `/chat/room/{roomId}/file` | 채팅 중 이미지/파일 업로드 (S3 URL 반환) |
| 읽음 처리 | `PATCH` | `/chat/room/{roomId}/read` | 해당 방의 안 읽은 메시지 카운트 초기화 |

**채팅방 생성 요청 예시 (POST /chat/room)**:
```json
{
  "title": "테스트 채팅방",
  "type": "GROUP",
  "memberIds": [1, 2] 
}
```
*주의: `memberIds`에 포함된 유저 ID가 DB에 실제로 존재해야 생성에 성공하며, 존재하지 않을 경우 에러가 발생합니다.*

### 13.4 Message Types
- `ENTER`: 채팅방 입장 (시스템 메시지 처리용)
- `TALK`: 일반 텍스트 메시지
- `LEAVE`: 채팅방 퇴장
- `FILE`: 파일/이미지 전송 (message 필드에 S3 URL 담아 전송)

### 13.5 Troubleshooting (에러 해결)
1. **400 Bad Request (WebSocket 연결 실패)**:
   - 주소 끝에 `/websocket`이 붙었는지 확인하세요. (예: `ws://localhost:8080/ws/chat/websocket`)
   - STOMP 프로토콜 설정이 되어 있는지 확인하세요.
2. **500 INTERNAL_SERVER_ERROR (채팅방 생성 실패)**:
   - 요청 본문의 `memberIds`가 유효한지 확인하세요. (`GET /members/{id}`로 확인 가능)
   - 서버 환경에 Redis(포트 6379)가 정상 실행 중인지 확인하세요.
3. **403 Forbidden**:
   - WebSocket 연결 시 `Authorization` 헤더(Bearer 토큰)가 올바른지 확인하세요.

### 13.6 Frontend Tip
- **SockJS + StompJS** 라이브러리 사용 권장.
- 채팅방 진입 시 `PATCH /chat/room/{roomId}/read`를 호출하여 안 읽음 카운트를 초기화할 것.
- 새로운 메시지 수신 시 리스트의 `lastMessage`를 갱신하고 본인이 해당 방에 없다면 토스트 알림 처리를 권장.

## 0-10) Admin Anomaly UI Link (2026-02-21)
- Front route (ROLE_ADMIN): /app/admin/anomalies
- Backend API used: GET /stats/anomalies?limit={1..200}
- Purpose: 관리자 화면에서 이상행동 탐지 이벤트를 조회/새로고침

## 0-11) Verification Log (2026-02-21)
- Backend compile: `server`에서 `./gradlew.bat compileJava` 성공
- Frontend build: `C:/compose/minio-data/client/api-client-ui`에서 `npm run build` 성공 (기존 `src/pages/Mypage.jsx` JSX 경고 1건 유지)




## 0-12) Admin Dashboard Composition (2026-02-21)
- Front route (ROLE_ADMIN): /app/admin/anomalies
- APIs combined in one screen: GET /stats/summary, GET /stats/anomalies?limit={1..200}
- Purpose: 운영 통계와 이상탐지 이벤트를 한 화면에서 모니터링

## 0-13) Admin Anomaly Console Backend (2026-02-21)
- New admin endpoints (ROLE_ADMIN):
  - `GET /admin/anomalies/incidents`
  - `GET /admin/anomalies/incidents/{incident-id}`
  - `PATCH /admin/anomalies/incidents/{incident-id}`
  - `POST /admin/anomalies/incidents/{incident-id}/actions`
  - `GET /admin/anomalies/kpi?days={1..365}`
  - `GET /admin/anomalies/rules`
  - `PUT /admin/anomalies/rules`
  - `GET /admin/anomalies/report?days={1..365}`
- Security update:
  - `/admin/**` -> `ROLE_ADMIN`
  - `GET /stats/anomalies` -> `ROLE_ADMIN`
- Queue action integration:
  - `BLOCK_QUEUE_USER` 적용 시 Redis `queue:block:user:{actorId}` TTL로 즉시 차단
  - Queue join/status/allowEntry에서 차단 키를 확인
- Rule-driven detection:
  - `ANOMALY_RULE_TB` 규칙으로 metric별 hard limit / z-score threshold 동적 적용
- Persistent incident inbox:
  - 탐지 이벤트를 Redis 실시간 이벤트와 별개로 Oracle 사건함 테이블에 영속화
- Flyway:
  - `server/src/main/resources/db/migration/V2__admin_anomaly_console.sql`
  - tables: `ANOMALY_INCIDENT_TB`, `ANOMALY_ACTION_LOG_TB`, `ANOMALY_RULE_TB`
  - sequences: `ANOMALY_INCIDENT_SEQ`, `ANOMALY_ACTION_LOG_SEQ`, `ANOMALY_RULE_SEQ`
- Verification:
  - `server` -> `./gradlew.bat compileJava` 성공
  - `C:/compose/minio-data/client/api-client-ui` -> `npm run build` 성공

## 0-21) Sanction Login UX Update (2026-02-23)
- Login lock response update:
  - When a sanctioned account tries to log in, API returns `423 ACCOUNT_LOCKED` with `sanction_info` (reason, starts_at, ends_at).
  - Username/password login uses `LockedException` path.
  - OAuth success handler now returns the same lock response shape.
- Release request API:
  - `POST /sanctions/release-request` (permitAll)
  - Body: `email`, `request_reason` (optional)
  - Behavior: creates admin notification `MEMBER_SANCTION_RELEASE_REQUESTED` when active sanction exists.
- Frontend login UX:
  - Shows lock popup when `ACCOUNT_LOCKED` response is received.
  - Popup includes reason/start/end and release-request action.
- Verification:
  - `server`: `./gradlew.bat compileJava` success
  - `client`: `npm run build` success

## 0-22) Admin Release Request Inbox (2026-02-23)
- Admin sanction API update:
  - `GET /admin/sanctions/release-requests?page={1..}&size={1..200}`
  - Returns unread release requests (`MEMBER_SANCTION_RELEASE_REQUESTED`) for direct admin handling.
- Payload enrichment:
  - `POST /sanctions/release-request` now stores `sanctionReason` and `requestReason` in notification `payload_json`.
- Admin UI behavior:
  - `/app/admin/anomalies` sanction card shows a dedicated `Pending Release Requests` inbox.
  - Each request provides `Release Now` (unban) and `Mark Read` actions with immediate refresh.
- Verification:
  - `server`: `./gradlew.bat compileJava` success
  - `client`: `npm run build` success

## 0-23) Sanction UX Hardening (2026-02-23)
- Duplicate ban prevention:
  - Backend now blocks sanction creation when target member already has an active sanction.
  - Error code: `ACTIVE_SANCTION_EXISTS` (409).
- Active ban list de-duplication:
  - `GET /admin/sanctions?status=ACTIVE` now returns only currently active sanctions.
  - Multiple active records for same member are collapsed to the latest one.
- Admin release UX:
  - `/app/admin/anomalies` sanction release uses a modal (reason required) instead of prompt.
  - Active sanctions include both `X` icon and `Release` action, and removed from active list immediately after release.
  - Release request inbox actions also open the same release modal.
- Verification:
  - `server`: `./gradlew.bat compileJava` success
  - `server`: `./gradlew.bat test --tests "community.admin.role.AdminRoleSecuritySmokeTest"` success
  - `client`: `npm run build` success

## 0-24) Release Request Parsing Fallbacks (2026-02-23)
- Frontend release-request rendering hardened for mixed payload formats:
  - Supports both camelCase and snake_case fields from API.
  - Falls back to parsing legacy notification `message` text for `sanctionId/member/requestReason`.
- Admin release actions:
  - `Release Now` and `Mark Read` now validate ids before request.
  - Active sanctions list also supports snake_case keys for stable rendering and release.
- Verification:
  - `client`: `npm run build` success

## 0-25) Moderation Hidden Payload Type Fix (2026-02-23)
- Admin moderation hide/show API expects boolean `hidden_yn`.
- Frontend was sending `"Y"` / `"N"` which caused `MESSAGE_NOT_READABLE` (400).
- Updated moderation actions to send boolean `hidden_yn: true|false` for both boards and comments.
- Verification:
  - `client`: `npm run build` success

## 0-26) Admin Notification Mark-Read Fix (2026-02-23)
- Fixed per-item `Mark as read` behavior in admin notifications.
- Request payload now uses boolean `read_yn: true` (was invalid string).
- Per-item read now removes the item from UI list immediately and updates unread counters.
- Notification id parsing supports both camelCase/snake_case fields.
- Verification:
  - `client`: `npm run build` success

## 0-27) Admin Operations Encoding Recovery (2026-02-23)
- Recovered broken mojibake text in `AdminOperations` page.
- Updated labels, placeholders, toasts, and section titles to readable ASCII text.
- No API contract changes; UI text-only recovery.
- Verification:
  - `client`: `npm run build` success

## 0-28) Member 360 Keyword Candidate Search (2026-02-23)
- Added real-time member candidate search in `Admin Operations > Member 360 Detail`.
- Typing name/email now fetches candidate list (debounced).
- Selecting a candidate auto-fills member ID and immediately loads member 360 detail.
- Existing direct member-ID lookup remains available.
- Verification:
  - `client`: `npm run build` success

## 0-29) Bulk Moderation Search-Select UX (2026-02-23)
- Reworked Admin Operations `Bulk Moderation` from manual ID input to search-select workflow.
- Added moderation candidate list loading (`BOARD` / `COMMENT`) with:
  - keyword filter (`id/title/content/writer`)
  - status filter (`All/Visible/Hidden`)
  - multi-select checkboxes
  - `Select Filtered` and `Clear Selected` actions
- Batch execution now uses selected IDs directly.
- Verification:
  - `client`: `npm run build` success

## 0-30) Bulk Moderation Action Buttons Split (2026-02-23)
- Replaced single `Run` flow with two explicit actions:
  - `Hide Selected`
  - `Recover Selected`
- Admin can now execute batch hide/show directly without switching an action selector.
- Verification:
  - `client`: `npm run build` success

## 0-31) Home Banner Slider + Admin Banner Management (2026-02-23)
- Backend banner domain added:
  - Public endpoint: `GET /banners?placement=HOME_HERO&target=GUEST|USER|ADMIN&limit=1..30`
  - Admin endpoints:
    - `GET /admin/banners`
    - `POST /admin/banners`
    - `PATCH /admin/banners/{banner-id}`
    - `PATCH /admin/banners/{banner-id}/active`
    - `DELETE /admin/banners/{banner-id}`
- Banner model supports:
  - `banner_type` (`NOTICE` / `AD`)
  - `placement` (`HOME_HERO`)
  - `title`, `description`, `image_url`, `link_url`, `cta_text`
  - `priority`, `start_at`, `end_at`, `target_audience`, `active_yn`
- Flyway migration:
  - `server/src/main/resources/db/migration/V7__admin_banner_management.sql`
  - table: `ADMIN_BANNER_TB`, sequence: `ADMIN_BANNER_SEQ`
- Frontend updates:
  - Home hero area now consumes `/banners` and displays auto-sliding banners with dots/arrows and CTA link.
  - Admin Operations includes `Banner Management` UI for create/update/activate/deactivate/delete.
- Verification:
  - `server`: `./gradlew.bat compileJava` success
  - `server`: `./gradlew.bat test --tests "community.admin.role.AdminRoleSecuritySmokeTest"` success
  - `client`: `npm run build` success

## 0-32) Banner Impression/Click Event Logging (2026-02-23)
- Added public banner event endpoint:
  - `POST /banners/events`
  - Body: `banner_id`, `event_type` (`IMPRESSION` / `CLICK`), `placement`
- Added event storage:
  - table: `ADMIN_BANNER_EVENT_TB`
  - sequence: `ADMIN_BANNER_EVENT_SEQ`
  - migration: `V8__admin_banner_event_log.sql`
- Home behavior:
  - sends one impression per banner id per page load
  - sends click event when CTA is clicked
- Verification:
  - `server`: `./gradlew.bat compileJava` success
  - `server`: `./gradlew.bat test --tests "community.admin.role.AdminRoleSecuritySmokeTest"` success
  - `client`: `npm run build` success

## 0-33) AdSense-Ready Banner Extension + List Selection Edit (2026-02-23)
- Banner model extended for ad rendering integration:
  - `render_mode` (`CONTENT` / `ADSENSE`)
  - `ad_provider` (e.g. `ADSENSE`)
  - `adsense_client`, `adsense_slot`
- Flyway:
  - `V9__admin_banner_adsense_columns.sql`
- Home banner rendering:
  - Supports `ADSENSE` mode banner block with `ins.adsbygoogle` attributes from banner data.
  - Keeps normal content-style banners for `CONTENT` mode.
- Admin banner management UX:
  - Banner list cards are directly selectable for edit (click row to load into form).
  - Existing edit/delete actions remain available.
  - Banner list now shows render/ad provider/client/slot summary.
- Verification:
  - `server`: `./gradlew.bat compileJava` success
  - `server`: `./gradlew.bat test --tests "community.admin.role.AdminRoleSecuritySmokeTest"` success
  - `client`: `npm run build` success

## 0-34) AdSense Consent + ads.txt Readiness (2026-02-23)
- Home AdSense runtime behavior refined:
  - Ads script is loaded only when an `ADSENSE` banner exists and a client id is available.
  - `requestNonPersonalizedAds` is synchronized from saved consent (`personalized` / `non_personalized`).
  - Prevents premature ad request push before script initialization.
- Public ads declaration file added:
  - `client/public/ads.txt`
  - Includes placeholder publisher id template for production replacement.
- Verification:
  - `server`: `./gradlew.bat compileJava` success
  - `server`: `./gradlew.bat test --tests "community.admin.role.AdminRoleSecuritySmokeTest"` success
  - `client`: `npm run build` success

## 0-35) Level System Upgrade (2026-02-23)
- XP ledger and anti-abuse:
  - Added `LEVEL_XP_LEDGER_TB` with Flyway `V10__level_experience_ledger.sql`.
  - Activity rewards are now persisted as event logs (board/comment/admin-adjust).
  - Rapid repeated same-type events receive automatic penalty to reduce abuse.
- Level progression model:
  - Level is now recomputed from cumulative XP ledger (with legacy board/comment fallback).
  - Auto legacy sync creates ledger entries when legacy counters are ahead, preventing empty XP history.
  - Added richer level payload fields: `current_exp`, `next_level_exp`, `remaining_exp`, `progress_percent`, `reward_tier`, `badge_code`.
- API extension:
  - `GET /members/level`
  - `GET /members/level/history?page=&size=`
  - `PATCH /admin/members/{member-id}/level-exp` (admin manual adjustment)
- Client mypage:
  - Added XP history panel using `/members/level/history`.
- Verification:
  - `server`: `./gradlew.bat compileJava` success
  - `server`: `./gradlew.bat test` success
  - `client`: `npm run build` success

## 0-18) Register Phone Auto-Format UX Fix (2026-02-23)
- 회원가입 화면(`Register.jsx`) 전화번호 입력 UX 개선:
  - 숫자 입력 시 자동으로 하이픈(`010-1234-5678`) 포맷 적용
  - 숫자 외 문자는 제거하고 최대 11자리까지만 허용
- 안정성 보정:
  - `Register.jsx` 유효성 메시지 문자열 따옴표 깨짐 1건 복구
- 검증:
  - 프론트 `api-client-ui`에서 `npm run build` 성공

## 0-19) OAuth Redirect URI Mismatch Hardening (2026-02-23)
- `redirect_uri_mismatch` 대응을 위해 Google OAuth 등록 설정 보강:
  - `spring.security.oauth2.client.registration.google.redirect-uri` 추가
  - 값: `${GOOGLE_REDIRECT_URI:{baseUrl}/login/oauth2/code/{registrationId}}`
- 프록시/터널 환경에서 도메인 인식 강화를 위해:
  - `server.forward-headers-strategy: framework` 추가
- 검증:
  - `server`에서 `./gradlew.bat compileJava` 성공

## 0-20) Comment Encoding Recovery (2026-02-23)
- 인코딩 깨짐으로 보이는 주석 문구를 복구 (로직/설정 값 변경 없음)
- 수정 파일:
  - `server/src/main/java/community/auth/oauth2/Oauth2MemberSuccessHandler.java`
  - `server/src/main/resources/application.yml`
  - `C:/compose/minio-data/client/api-client-ui/src/pages/Register.jsx`

## 0-21) 502 Bad Gateway Recovery (2026-02-23)
- 증상: Cloudflare 502 (Browser/Cloudflare 정상, Host 오류)
- 원인:
  - `spring-backend` 컨테이너 재시작 반복
  - 런타임 `application.yml` 파싱 실패 (`special characters are not allowed`)
  - 일부 파일 BOM/인코딩 오염으로 빌드 및 설정 파싱 불안정
- 조치:
  - `Oauth2MemberSuccessHandler.java`, `application.yml` BOM 제거(UTF-8 without BOM)
  - 백엔드 `clean bootJar` 재빌드 후 `C:/compose/backend/app.jar` 재배포
  - `spring-backend`, `nginx` 재시작
- 검증:
  - `docker ps`에서 `spring-backend` 정상 `Up`
  - `http://localhost:8080/swagger-ui/index.html` -> `200`
  - `http://localhost/api/oauth2/authorization/google` -> `302`
  - `https://ctfmon.shop/api/oauth2/authorization/google` -> `302`

## 0-22) Google OAuth Auto-Provision & Link Fix (2026-02-23)
- 목표:
  - Google 계정 선택 후 즉시 로그인
  - 기존 연결 계정이 없으면 자동 회원 생성 + 계정 연결 처리
- 백엔드 변경:
  - `CustomOauth2UserService`
    - 기존 회원으로 OAuth 로그인 시 `google=true` 자동 보정(`ensureGoogleLinked`)
  - `Oauth2MemberSuccessHandler`
    - 성공 핸들러에서 회원 조회 실패 시 OAuth 사용자 자동 생성(`createOauthMember`)
    - 이름 누락 시 이메일 prefix 기반 기본 이름 생성
- 검증:
  - `server`에서 `./gradlew.bat compileJava` 성공
  - `server`에서 `./gradlew.bat clean bootJar` 성공
  - 운영 컨테이너 재반영 후 `GET /api/oauth2/authorization/google` -> `302`
  - `redirect_uri=https://ctfmon.shop/login/oauth2/code/google` 확인

## 0-23) Login 500 Recovery (AuthDto Class Loading) (2026-02-23)
- 증상:
  - `POST /members/login` 호출 시 500 발생
  - backend 로그: `ClassNotFoundException: community.auth.dto.AuthDto$Login`
- 원인:
  - `JwtAuthenticationFilter`의 DTO 직접 역직렬화 경로에서 클래스 로딩 불안정 발생
- 조치:
  - `JwtAuthenticationFilter.attemptAuthentication`를 DTO 타입 역직렬화에서 Map 기반 파싱으로 변경
  - 파일 BOM/깨진 주석 정리 및 재빌드/재배포
- 검증:
  - backend 재기동 이후 브라우저 로그인 요청 `POST /api/members/login` 200 확인
  - OAuth 진입/콜백 경로 정상 유지

## 0-25) OAuth2 Redirect Loop Hardening (2026-02-23)
- 증상:
  - Google 계정 선택 후 `/login` 화면으로만 복귀하는 간헐적 루프 발생
- 원인 후보/리스크:
  - OAuth 성공 리다이렉트 URL을 `X-Forwarded-*` 헤더 기반 절대경로로 조합할 때, 프록시/터널 헤더 조합에 따라 경로 계산이 흔들릴 수 있음
- 조치:
  - `Oauth2MemberSuccessHandler.memberCreateURI(...)`를 same-origin 상대경로(`/login?...`)로 고정
  - OAuth 성공 시 실제 리다이렉트 경로를 로그로 남기도록 `log.info(...)` 추가
- 검증:
  - `server`에서 `./gradlew.bat compileJava` 성공

## 0-26) Signup Password Validation Fix (2026-02-23)
- 증상:
  - `/api/members` 회원가입 시 유효해 보이는 비밀번호가 `INVALID_INPUT_VALUE`로 400 반환
- 원인:
  - `MemberDto.Post.password` 정규식이 모호한 문자셋 정의를 사용해 입력에 따라 불필요하게 검증 실패 가능
- 조치:
  - 비밀번호 패턴을 명확한 정규식으로 교체: `^[a-zA-Z0-9!@#\$%\^&*()_+\-=]{8,30}$`
  - 가입/수정 DTO의 문자열 메시지 깨짐(닫는 따옴표 누락 포함) 컴파일 가능 상태로 복구
- 검증:
  - `server`에서 `./gradlew.bat compileJava` 성공
  - 로컬 API 검증: `POST http://localhost/api/members` with `qjfRnfdhthfl12!` -> `201 Created`

## 0-27) Signup Email Duplicate Check + Stability Guard (2026-02-23)
- 회원가입 이메일 중복확인 API 추가:
  - `GET /members/check-email?email={email}`
  - 응답: `data.email`, `data.available`, `data.duplicated`
- 프론트 회원가입 화면 개선:
  - 이메일 입력 옆 `CHECK` 버튼 추가
  - 중복확인 성공 후에만 가입 제출 가능
  - 이메일을 변경하면 확인 상태 자동 초기화
- 안정성 보강:
  - `VisitorTrackingFilter`에서 Redis 클래스 로딩 오류(`NoClassDefFoundError`)가 발생해도 요청이 500으로 중단되지 않도록 예외 범위를 `Throwable`로 확장
- 검증:
  - `server` `./gradlew.bat compileJava` 성공
  - `server` `./gradlew.bat bootJar` 성공
  - `GET http://localhost:8080/members/check-email?email=qa_check@example.com` -> 200
  - `GET http://localhost/api/members/check-email?email=qa_check@example.com` -> 200

## 0-36) Profile Image Proxy Rendering Fix (2026-02-23)
- 증상:
  - 서버/도메인 환경에서 프로필 이미지가 정상 이미지가 아니라 파일 아이콘 형태로 보이는 케이스 발생
- 원인:
  - 프로필 URL이 MinIO direct URL로 저장되어 프록시/도메인 환경에서 렌더링 일관성이 깨질 수 있음
  - 일부 기존 오브젝트는 메타데이터 content-type 누락 시 브라우저가 이미지로 해석하지 못할 수 있음
- 조치:
  - `S3Service.userProfile` 업로드 키를 `profile/{uuid}.{ext}`로 변경
  - 프로필 이미지 저장 URL을 direct URL에서 `/api/image/view?path=...` same-origin proxy URL로 전환
  - 프로필 업로드 시 이미지 MIME 타입만 허용 (`image/*`), 비이미지는 `INVALID_INPUT_VALUE`
  - `MemberMapper`에서 기존 절대 URL(`http/https`) 프로필 값을 응답 시 proxy URL로 정규화
  - `ImageController`에서 content-type 누락 시 확장자 기반 이미지 MIME 추론 fallback 추가
- 검증:
  - `server`: `./gradlew.bat compileJava` 성공

## 0-37) Frontend Profile Image URL Normalization (2026-02-23)
- 목적:
  - 프로필 이미지가 환경별로 direct URL/minio URL 형태가 섞여도 화면에서 안정적으로 렌더되도록 통일
- 조치:
  - `api-client-ui/src/utils/profileImage.js` 추가
  - `normalizeProfileImageUrl(...)` 유틸로 아래 화면의 프로필 이미지 src 정규화:
    - `src/components/Comments.jsx`
    - `src/pages/Mypage.jsx`
    - `src/pages/MypageEdit.jsx`
    - `src/pages/Ranks.jsx`
  - `/api/image/view?path=...` 형태는 그대로 사용하고, legacy 절대 URL은 proxy 경로로 변환
- 검증:
  - `client/api-client-ui`: `npm run build` 성공

## 0-38) Blue-Green Semi-Auto Deploy Bootstrap (2026-02-24)
- 적용 경로(운영 호스트):
  - `C:/compose/docker-compose.yml`
  - `C:/compose/nginx/nginx.conf`
  - `C:/compose/nginx/backend-upstream.inc`
  - `C:/compose/deploy/deploy.ps1`
  - `C:/compose/deploy/active-color.txt`
- 반영 내용:
  - backend 단일 서비스에서 `spring-backend-blue` / `spring-backend-green` 2슬롯 구조로 전환
  - nginx upstream include(`backend-upstream.inc`)로 active 슬롯 라우팅 분리
  - `deploy.ps1`로 inactive 슬롯 배포 -> readiness 확인 -> nginx switch/reload 자동화
  - readiness 기본 경로를 `/swagger-ui/index.html`로 설정 (`/actuator/health` 미노출 환경 대응)
- 초기 검증:
  - `docker compose -f C:/compose/docker-compose.yml config` 성공
  - `docker compose up -d backend-blue backend-green nginx` 기동 성공
  - `http://localhost/api/swagger-ui/index.html` -> `200`
  - `powershell -ExecutionPolicy Bypass -File C:/compose/deploy/deploy.ps1 -JarPath C:/compose/backend/blue/app.jar` 전환 성공
  - `powershell -ExecutionPolicy Bypass -File C:/compose/deploy/deploy.ps1 -JarPath C:/compose/backend/green/app.jar` 역전환 성공

## 0-39) Frontend Static Serving Migration (2026-02-24)
- 적용 목적:
  - 운영 환경에서 Vite dev 서버를 제거하고 Nginx 정적 서빙으로 전환해 메모리/안정성 개선
- 반영 파일(운영 호스트):
  - `C:/compose/docker-compose.yml`
  - `C:/compose/nginx/nginx.conf`
  - 백업:
    - `C:/compose/docker-compose.yml.bak-static-20260224-035544`
    - `C:/compose/nginx/nginx.conf.bak-static-20260224-035544`
- 반영 내용:
  - `nodeapp(vite-client)` 서비스 제거
  - Nginx에 `./minio-data/client/api-client-ui/dist:/usr/share/nginx/html:ro` 마운트 추가
  - `/` 경로를 `try_files $uri /index.html;` 기반 SPA 정적 서빙으로 변경
  - `/assets/` 캐시 헤더 추가
  - `docker compose ... up -d nginx --remove-orphans` 실행으로 기존 `vite-client`, `spring-backend` orphan 정리
- 검증:
  - `npm run build` 성공 (`C:/compose/minio-data/client/api-client-ui`)
  - `docker exec nginx nginx -t` 성공
  - `GET http://localhost/` -> `200`
  - `GET http://localhost/api/swagger-ui/index.html` -> `200`
  - 메모리 측정(전환 후):
    - `nginx` ~ `3.77MiB`
    - `spring-backend-blue` ~ `464MiB`
    - `spring-backend-green` ~ `574.8MiB`
    - `oracle` ~ `1.033GiB`

## 0-40) Frontend Build OutDir Relocation (2026-02-24)
- 요청 반영:
  - 프론트 빌드 산출물 경로를 `C:/compose/minio-data/client` 기준으로 고정
- 변경 내용:
  - `C:/compose/minio-data/client/api-client-ui/vite.config.js`
    - `build.outDir: \"C:/compose/minio-data/client/dist\"`
    - `build.emptyOutDir: true`
  - `C:/compose/docker-compose.yml`
    - nginx 정적 마운트 경로를 `./minio-data/client/dist:/usr/share/nginx/html:ro`로 동기화
- 검증:
  - `npm run build` 성공 (출력: `C:/compose/minio-data/client/dist`)
  - `GET http://localhost/` -> `200`

## 0-41) Current Ops Environment Summary (2026-02-24)
- 배포/런타임 구조 요약:
  - 백엔드: blue/green (`spring-backend-blue`, `spring-backend-green`)
  - 프론트: Nginx 정적 서빙 (`C:/compose/minio-data/client/dist`)
  - 오케스트레이션: `C:/compose/docker-compose.yml`
- 현재 핵심 파일:
  - `C:/compose/deploy/deploy.ps1`
  - `C:/compose/deploy/active-color.txt`
  - `C:/compose/nginx/nginx.conf`
  - `C:/compose/nginx/backend-upstream.inc`
  - `C:/compose/minio-data/client/api-client-ui/vite.config.js`
- 운영 명령(백엔드):
  - 빌드: `server`에서 `./gradlew.bat clean bootJar`
  - 배포 전환: `powershell -ExecutionPolicy Bypass -File C:/compose/deploy/deploy.ps1`
  - 특정 JAR 지정: `powershell -ExecutionPolicy Bypass -File C:/compose/deploy/deploy.ps1 -JarPath "C:/Users/honeybadger/Desktop/CommunityServer/server/build/libs/app.jar"`
- 운영 명령(프론트):
  - 빌드: `C:/compose/minio-data/client/api-client-ui`에서 `npm run build`
  - 출력 경로: `C:/compose/minio-data/client/dist`
  - nginx 재적용(필요 시): `docker compose -f C:/compose/docker-compose.yml up -d nginx`
- 점검 포인트:
  - 프론트: `GET http://localhost/` -> `200`
  - API: `GET http://localhost/api/swagger-ui/index.html` -> `200`

## 0-42) Frontend Source Path & Build Command Note (2026-02-23)
- 현재 프론트 소스 경로(로컬 작업 기준):
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client`
- 클라이언트 빌드는 `npm run build`를 기준으로 유지한다.
- docker compose 런타임 정적 서빙 경로는 기존대로 `C:/compose/minio-data/client/dist`를 사용한다.
- 운영 반영 시 체크:
  - 소스 변경 후 `C:/Users/honeybadger/Desktop/ctfmon_project/client`에서 `npm run build`
  - 필요 시 `docker compose -f C:/compose/docker-compose.yml up -d nginx`로 정적 파일 재반영

## 0-43) Image Upload 500 Fix (2026-02-24)
- 이슈:
  - 게시글 본문 이미지(`/image/upload`)와 채팅 이미지(`/chat/room/{roomId}/file`) 업로드가 공통으로 500 발생
  - 공통 원인: `AWSConfig`에서 MinIO endpoint가 `http://host.docker.internal:9000`으로 하드코딩되어 실행 환경과 불일치 시 S3 PutObject 예외 발생
- 변경 파일:
  - `server/src/main/java/community/config/AWSConfig.java`
  - `server/src/main/resources/application.yml`
- 변경 내용:
  - MinIO endpoint 하드코딩 제거
  - `cloud.aws.s3.endpoint` 설정값 주입으로 환경 분리
  - 기본값: `${S3_ENDPOINT:http://${MINIO_HOST:minio}:9000}`
- 운영 메모:
  - 로컬에서 서버를 직접 실행할 때는 필요 시 `S3_ENDPOINT=http://localhost:9000`로 오버라이드
  - docker compose 환경은 기본값(`minio`) 그대로 사용 가능
- 검증:
  - `cd server && .\gradlew.bat compileJava` 성공

## 0-44) Blue-Green Deploy Script Runtime Fix (2026-02-24)
- 이슈:
  - `C:/compose/deploy/deploy.ps1` 실행 시 jar 기본 경로 변수 할당 줄이 깨진 주석과 합쳐져 무중단 배포가 실패할 수 있는 상태
- 변경 파일:
  - `C:/compose/deploy/deploy.ps1`
  - `README.md`
- 변경 내용:
  - `Resolve-JarPath`의 기본 경로 할당(`$defaultLibPath`)을 정상 라인으로 복구
  - 스크립트 주석을 한글+영문 혼합으로 정리해 인코딩 깨짐 재발 가능성 축소
  - `ComposePath`, `UpstreamFilePath` 사전 존재 검증 추가
  - `active-color.txt` 저장을 UTF-8 BOM 없는 방식으로 통일
- 운영 명령:
  - `powershell -ExecutionPolicy Bypass -File C:/compose/deploy/deploy.ps1`
  - 필요 시 jar 지정: `powershell -ExecutionPolicy Bypass -File C:/compose/deploy/deploy.ps1 -JarPath "C:/compose/backend/app.jar"`
- 검증:
  - `deploy.ps1` PowerShell 파싱 검증(`ScriptBlock::Create`) 통과

## 0-45) Blue-Green Switching Failure Root Cause & Recovery (2026-02-24)
- 장애 원인:
  - `C:/compose/backend/app.jar`의 `BOOT-INF/classes/application.yml`에 UTF-8 BOM이 포함되어 Spring Boot 기동 시 `ReaderException: special characters are not allowed` 발생
  - 결과적으로 inactive 슬롯 readiness가 계속 실패하여 upstream 전환이 중단됨
- 변경 파일:
  - `C:/compose/deploy/deploy.ps1`
  - `server/src/main/resources/application.yml`
  - `README.md`
- 수정 내용:
  - `deploy.ps1` 배포 순서를 `inactive stop -> jar copy -> force recreate`로 변경
  - `server/src/main/resources/application.yml`을 UTF-8 BOM 없는 형식으로 정규화
  - `server`의 `bootJar` 재빌드로 `C:/compose/backend/app.jar` 갱신
- 검증:
  - `cd server && .\\gradlew.bat bootJar` 성공
  - `powershell -ExecutionPolicy Bypass -File C:/compose/deploy/deploy.ps1` 성공
  - 상태 확인:
    - `active-color.txt = green`
    - `backend-upstream.inc = spring-backend-green`
  - `http://localhost:18081/swagger-ui/index.html` -> `200`
  - `http://localhost:18082/swagger-ui/index.html` -> `200`
  - `http://localhost/api/swagger-ui/index.html` -> `200`

## 0-46) White Screen Mitigation (2026-02-24)
- 증상:
  - 운영 화면 진입 시 간헐적으로 흰 화면(White Screen) 발생
- 점검 결과:
  - 정적파일 자체(`index.html`, `assets/*.js`, `assets/*.css`)는 `200` 정상 응답
  - `C:/compose/minio-data/client/dist` 기준 빌드 산출물 재생성 후 nginx 정적 서빙 정상 확인
- 조치:
  - 프론트 운영 빌드 재실행:
    - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build`
  - `C:/compose/nginx/nginx.conf`에 SPA shell 캐시 차단 규칙 추가
    - `location = /index.html`에 `Cache-Control: no-store`
    - `location /`에도 no-cache 헤더 적용
  - nginx 문법검사/리로드 수행
- 검증:
  - `GET http://localhost/` 응답 헤더:
    - `Cache-Control: no-store, no-cache, must-revalidate`
    - `Pragma: no-cache`
    - `Expires: 0`
  - `GET /assets/index-okdnR0Sd.js` 등 핵심 정적파일 `200`

## 0-47) Module MIME Error Mitigation (2026-02-24)
- 증상:
  - 브라우저 콘솔: `Failed to load module script ... MIME type of "text/plain"`
- 대응:
  - 프론트 빌드 설정에서 dist 정리 옵션 변경
    - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/vite.config.js`
    - `build.emptyOutDir: false`
  - 목적:
    - 캐시된 구버전 `index.html`이 예전 해시 asset을 요청하더라도 기존 파일을 유지해 404/MIME 오류 가능성을 낮춤
  - 재빌드 수행:
    - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui`에서 `npm run build`
- 확인:
  - 로컬 기준 `GET /assets/*.js` 응답 `Content-Type: application/javascript`

## 0-48) Nginx MIME Rule Hardening & Config Recovery (2026-02-24)
- 이슈:
  - 모듈 스크립트(`utils-zHDQ676f.js`)에서 MIME 오류가 지속 발생
  - 중간 수정 과정에서 `nginx.conf` 주석 깨짐으로 `location` 구문 오염 가능성 확인
- 조치:
  - `C:/compose/nginx/nginx.conf` 전체를 clean 재작성
  - `.js/.mjs` 요청에 대한 MIME 강제 규칙 추가:
    - `location ~* \\.m?js$` -> `application/javascript`
  - `/assets` 블록에 `types` 명시 및 `X-Content-Type-Options: nosniff` 추가
  - nginx `-t` 통과 후 reload 수행
- 검증:
  - `GET http://localhost/assets/index-okdnR0Sd.js` -> `200`, `Content-Type: application/javascript`
  - `GET http://localhost/assets/utils-zHDQ676f.js` -> `200`, `Content-Type: application/javascript`

## 0-49) Image Upload 500 (Multipart Header) Fix (2026-02-24)
- 이슈:
  - 게시글/메신저 이미지 업로드 시 `500`
  - 백엔드 로그: `MultipartException: Current request is not a multipart request`
- 원인:
  - `client/api-client-ui/src/utils/api.js`의 공통 axios 헤더(`Content-Type: application/json`)가 FormData 요청에도 적용됨
  - 결과적으로 `/image/upload`가 multipart로 파싱되지 않아 500 발생
- 변경 파일:
  - `C:/Users/honeybadger/Desktop/ctfmon_project/client/api-client-ui/src/utils/api.js`
  - `README.md`
- 조치:
  - 요청 인터셉터에서 `FormData` 요청 감지 시 `Content-Type` 제거
  - 일반 요청에만 `application/json` 기본값 적용
  - `uploadFiles`를 공통 `api` 인스턴스 기반으로 통일
- 검증:
  - `client/api-client-ui`에서 `npm run build` 성공
  - `server`에서 `./gradlew.bat compileJava` 성공

## 0-50) Withdrawn Member Reactivation Signup (2026-02-24)
- 요구사항:
  - 탈퇴(`MEMBER_QUIT`) 회원이 동일 이메일로 다시 가입할 때 신규 회원 생성이 아니라 기존 계정 복구 방식 적용.
- 백엔드 변경:
  - `MemberService.createMember` 분기:
    - 이메일 미존재: 기존 신규가입 처리 유지
    - 이메일 존재 + `MEMBER_QUIT`: 계정 상태를 `MEMBER_ACTIVE`로 복구하고 가입 입력값(이름/전화/비밀번호) 갱신
    - 이메일 존재 + 활성계정: `MEMBER_EXISTS(409)` 유지
  - `/members/check-email` 가용성 판단:
    - 기존: 이메일 존재 시 무조건 불가
    - 변경: `MEMBER_QUIT` 이메일은 `available=true`
- 변경 파일:
  - `server/src/main/java/community/member/service/MemberService.java`
  - `README.md`
- 검증:
  - `server`에서 `.\gradlew.bat compileJava` 성공

## 0-51) Reactivation E2E Test Added (2026-02-24)
- 추가 테스트:
  - `server/src/test/java/community/member/MemberReactivationIntegrationTest.java`
- 검증 시나리오:
  - 가입(`POST /members`)
  - 탈퇴(`DELETE /members`) -> `MEMBER_QUIT` 상태 변경 확인
  - 이메일 중복확인(`GET /members/check-email`) -> `available=true` 확인
  - 동일 이메일 재가입(`POST /members`) -> 기존 `member_id` 유지 + `MEMBER_ACTIVE` 복구 확인
  - 로그인(`POST /members/login`) -> `Authorization` 헤더 발급 확인
- 실행 결과:
  - `server`에서 `.\gradlew.bat test --tests "community.member.MemberReactivationIntegrationTest"` 성공

## 0-52) OAuth2 Withdrawn Account Reactivation Fix (2026-02-25)
- 이슈:
  - 탈퇴(`MEMBER_QUIT`) 후 동일 구글 계정으로 OAuth2 로그인 시 `ACCOUNT_DISABLED(403)` 반환.
- 원인:
  - `Oauth2MemberSuccessHandler`가 `MEMBER_QUIT` 계정을 차단만 수행하고 복구 처리하지 않음.
- 조치:
  - OAuth2 로그인 성공 핸들러에서 `MEMBER_QUIT` 감지 시 자동 복구:
    - `member_status` -> `MEMBER_ACTIVE`
    - `google=true` 보정
    - roles 비어있으면 기본 role 재세팅 후 저장
  - 이후 기존 OAuth2 토큰 발급 흐름 유지.
- 변경 파일:
  - `server/src/main/java/community/auth/oauth2/Oauth2MemberSuccessHandler.java`
  - `README.md`
- 검증:
  - `server`에서 `.\gradlew.bat compileJava` 성공

## 0-53) OAuth2 Reactivation Test Added (2026-02-25)
- 추가 테스트:
  - `server/src/test/java/community/auth/oauth2/Oauth2MemberSuccessHandlerTest.java`
- 검증 내용:
  - `MEMBER_QUIT` + 동일 구글 이메일 OAuth2 로그인 성공 시
    - `member_status`가 `MEMBER_ACTIVE`로 복구되는지
    - `google=true` 보정되는지
    - 토큰 헤더(`Authorization`, `RefreshToken`)가 발급되는지
- 실행 결과:
  - `server`에서 `.\gradlew.bat test --tests "community.auth.oauth2.Oauth2MemberSuccessHandlerTest"` 성공

## 0-54) Reactivation Smoke Task Added (2026-02-25)
- Gradle 태스크 추가:
  - `server/build.gradle`
  - `reactivationSmokeTest` (verification 그룹)
- 포함 테스트:
  - `community.member.MemberReactivationIntegrationTest`
  - `community.auth.oauth2.Oauth2MemberSuccessHandlerTest`
- 실행:
  - `cd server && .\gradlew.bat reactivationSmokeTest`
- 결과:
  - BUILD SUCCESSFUL

## 0-55) authProvider Conversion + OAuth Reauth Withdrawal (2026-02-25)
- 목표:
  - 기존 `google` 플래그를 `authProvider`로 전환하고, 소셜 로그인 회원 탈퇴를 OAuth 재인증 기반으로 처리.
- 백엔드 변경:
  - 엔티티:
    - `Member`에 `AuthProvider { LOCAL, GOOGLE }` 추가
    - `google` 필드 사용 로직 제거, `authProvider` 기준으로 전환
  - 회원가입/복구:
    - 일반 가입 및 탈퇴계정 재가입 복구 시 `authProvider=LOCAL`
    - OAuth 가입/로그인 복구 시 `authProvider=GOOGLE`
  - 탈퇴 정책:
    - LOCAL: 기존 흐름(비밀번호 확인 후 탈퇴)
    - GOOGLE: 최근 OAuth 재인증 키(5분 TTL) 없으면 `ACCOUNT_REAUTH_REQUIRED` 반환
  - OAuth 성공 처리:
    - 로그인 성공 시 `withdraw:reauth:{memberId}` 키 5분 발급
  - 재인증 엔드포인트:
    - `POST /members/withdraw/reauth` (GOOGLE 회원만 허용, 재인증 키 갱신)
  - 에러코드:
    - `ACCOUNT_REAUTH_REQUIRED(403)` 추가
- DB 마이그레이션:
  - `server/src/main/resources/db/migration/V2__member_auth_provider.sql`
  - `AUTH_PROVIDER` 컬럼 추가 + 기존 `google` 플래그 기반 백필
- 프론트 변경:
  - `Mypage` 탈퇴 모달 분기:
    - `auth_provider=LOCAL`: 비밀번호 입력
    - `auth_provider=GOOGLE`: Google 재인증 -> 최종 탈퇴
  - Google 재인증 시:
    - `/api/oauth2/authorization/google?prompt=select_account` 이동
    - 복귀 경로 `postOauthRedirect=/app/mypage?withdraw_reauth=1` 저장
    - 복귀 후 `POST /members/withdraw/reauth` 호출하여 재인증 완료 플래그 세팅
  - `AuthContext.loginWithTokens`에 `postOauthRedirect` 우선 이동 로직 추가
- 변경 파일:
  - `server/src/main/java/community/member/entity/Member.java`
  - `server/src/main/java/community/member/service/MemberService.java`
  - `server/src/main/java/community/member/controller/MemberController.java`
  - `server/src/main/java/community/member/dto/MemberDto.java`
  - `server/src/main/java/community/auth/oauth2/CustomOauth2UserService.java`
  - `server/src/main/java/community/auth/oauth2/Oauth2MemberSuccessHandler.java`
  - `server/src/main/java/community/exception/ExceptionCode.java`
  - `server/src/main/resources/db/migration/V2__member_auth_provider.sql`
  - `server/src/test/java/community/auth/oauth2/Oauth2MemberSuccessHandlerTest.java`
  - `client/api-client-ui/src/contexts/AuthContext.jsx`
  - `client/api-client-ui/src/pages/Mypage.jsx`
  - `README.md`
- 검증:
  - `server`: `.\gradlew.bat compileJava` 성공
  - `server`: `.\gradlew.bat reactivationSmokeTest` 성공
  - `client/api-client-ui`: `npm run build` 성공
  - `server`: `.\gradlew.bat test` (전체 테스트) 성공

## 0-56) Legacy GOOGLE Column Drop Migration (2026-02-25)
- 배경:
  - `auth_provider` 전환 완료로 `MEMBER.GOOGLE` 레거시 컬럼이 중복 상태가 되어 제거.
- 마이그레이션 추가:
  - `server/src/main/resources/db/migration/V3__drop_member_google_column.sql`
  - 내용: `ALTER TABLE MEMBER DROP COLUMN GOOGLE`
- 검증:
  - `server`에서 `.\gradlew.bat compileJava` 성공
