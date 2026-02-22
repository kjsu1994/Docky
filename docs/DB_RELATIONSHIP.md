# 📊 Community Server 데이터베이스 관계 정의서 (v1.0)

마지막 업데이트: 2026-02-23

---

## 1. 핵심 엔티티 관계도 (Summary)
- **MEMBER (회원)**: 시스템의 중심. `LEVEL`, `BOARD`, `COMMENT`, `SANCTION`, `REPORT`와 연결됨.
- **BOARD (게시글)**: 특정 `MEMBER`가 작성하며, 여러 `COMMENT`와 `FILE`을 가짐.
- **COMMENT (댓글)**: 특정 `BOARD`에 속하며, 특정 `MEMBER`가 작성함.
- **LEVEL (레벨)**: `MEMBER`와 1:1 관계로 경험치와 레벨 정보를 관리함.
- **SANCTION/REPORT/MODERATION (운영)**: 관리자가 `MEMBER`나 콘텐츠를 관리하기 위한 이력/신고 테이블.

---

## 2. 테이블별 상세 명세

### 👤 회원 및 권한 (Identity)

#### **MEMBER (회원 테이블)**
| 컬럼명 | 타입 | 제약조건 | 설명 |
| :--- | :--- | :--- | :--- |
| **MEMBER_ID** | NUMBER(19) | PK, IDENTITY | 회원 고유 식별자 |
| **EMAIL** | VARCHAR2(255) | UNIQUE, NOT NULL | 로그인 이메일 |
| **NAME** | VARCHAR2(255) | | 사용자 이름 |
| **PASSWORD** | VARCHAR2(255) | | 암호화된 비밀번호 |
| **MEMBER_STATUS** | VARCHAR2(20) | | 상태 (MEMBER_ACTIVE, MEMBER_QUIT) |
| **POINT** | NUMBER(10) | DEFAULT 0 | 보유 포인트 |
| **TREE_COUNT** | NUMBER(10) | DEFAULT 0 | 기부한 나무 수 |
| **CREATED_AT** | TIMESTAMP | NOT NULL | 가입 일시 (V6 추가) |
| **MODIFIED_AT** | TIMESTAMP | NOT NULL | 정보 수정 일시 (V6 추가) |

#### **MEMBER_ROLES (권한 테이블)**
| 컬럼명 | 타입 | 제약조건 | 설명 |
| :--- | :--- | :--- | :--- |
| **MEMBER_MEMBER_ID** | NUMBER(19) | FK (MEMBER) | 회원 식별자 |
| **ROLES** | VARCHAR2(255) | | 권한명 (ROLE_USER, ROLE_ADMIN, ROLE_MASTER) |

---

### 📝 콘텐츠 (Content)

#### **BOARD (게시글)**
| 컬럼명 | 타입 | 제약조건 | 설명 |
| :--- | :--- | :--- | :--- |
| **BOARD_ID** | NUMBER(19) | PK, IDENTITY | 게시글 식별자 |
| **MEMBER_ID** | NUMBER(19) | FK (MEMBER) | 작성자 식별자 |
| **TITLE** | VARCHAR2(100) | NOT NULL | 제목 |
| **CONTENTS** | CLOB | NOT NULL | 본문 내용 |
| **KIND_OF_BOARD** | VARCHAR2(20) | | 분류 (FREE_BOARD, ADMIN_NOTICE, Q&A) |
| **HIDDEN_YN** | NUMBER(1) | DEFAULT 0 | 숨김 여부 (1: 숨김) |
| **LIKE_COUNT** | NUMBER(10) | DEFAULT 0 | 좋아요 수 |
| **MODERATED_BY** | VARCHAR2(100) | | 처리한 관리자 이메일 |
| **MODERATED_AT** | TIMESTAMP | | 처리 일시 |
| **MODERATE_REASON** | VARCHAR2(500) | | 처리 사유 |

#### **BOARD_COMMENT (댓글)**
| 컬럼명 | 타입 | 제약조건 | 설명 |
| :--- | :--- | :--- | :--- |
| **COMMENT_ID** | NUMBER(19) | PK, IDENTITY | 댓글 식별자 |
| **BOARD_ID** | NUMBER(19) | FK (BOARD) | 소속 게시글 식별자 |
| **MEMBER_ID** | NUMBER(19) | FK (MEMBER) | 작성자 식별자 |
| **CONTENTS** | VARCHAR2(255) | NOT NULL | 댓글 내용 |
| **HIDDEN_YN** | NUMBER(1) | DEFAULT 0 | 숨김 여부 |
| **MODERATED_BY** | VARCHAR2(100) | | 처리한 관리자 이메일 |
| **MODERATED_AT** | TIMESTAMP | | 처리 일시 |
| **MODERATE_REASON** | VARCHAR2(500) | | 처리 사유 |

---

### 🎖️ 레벨 및 랭킹 (Stats)

#### **LEVEL_TB (레벨 정보)**
| 컬럼명 | 타입 | 제약조건 | 설명 |
| :--- | :--- | :--- | :--- |
| **LEVEL_ID** | NUMBER(19) | PK, IDENTITY | 레벨 식별자 |
| **MEMBER_ID** | NUMBER(19) | FK (MEMBER), 1:1 | 대상 회원 식별자 |
| **LEVEL_VALUE** | NUMBER(10) | DEFAULT 1 | 현재 레벨 |
| **TOTAL_EXP** | NUMBER(10) | DEFAULT 0 | 누적 경험치 총량 |
| **REQUIRED_EXP** | NUMBER(10) | DEFAULT 100 | 다음 레벨업 필요한 경험치 |
| **USER_NAME** | VARCHAR2(255) | | 회원 이름 (중복 관리) |

---

### 🛡️ 관리 및 운영 (Admin)

#### **CONTENT_REPORT_TB (신고)**
| 컬럼명 | 타입 | 제약조건 | 설명 |
| :--- | :--- | :--- | :--- |
| **REPORT_ID** | NUMBER(19) | PK, SEQ | 신고 식별자 |
| **REPORTER_MEMBER_ID**| NUMBER(19) | FK (MEMBER) | 신고자 식별자 |
| **TARGET_TYPE** | VARCHAR2(20) | | 대상 유형 (BOARD, COMMENT) |
| **TARGET_ID** | NUMBER(19) | | 대상 리소스 식별자 |
| **REPORT_STATUS** | VARCHAR2(30) | | 상태 (OPEN, IN_REVIEW, RESOLVED, REJECTED) |
| **ADMIN_NOTE** | CLOB | | 관리자 메모 |
| **HANDLED_BY** | VARCHAR2(100) | | 처리자 이메일 |
| **HANDLED_AT** | TIMESTAMP | | 처리 일시 |

#### **ADMIN_SANCTION_TB (제재)**
| 컬럼명 | 타입 | 제약조건 | 설명 |
| :--- | :--- | :--- | :--- |
| **SANCTION_ID** | NUMBER(19) | PK, SEQ | 제재 식별자 |
| **TARGET_MEMBER_ID** | NUMBER(19) | FK (MEMBER) | 제재 대상자 식별자 |
| **SANCTION_TYPE** | VARCHAR2(40) | | 유형 (ACCOUNT_SUSPEND 등) |
| **SANCTION_STATUS** | VARCHAR2(30) | | 상태 (ACTIVE, RELEASED) |
| **REASON** | VARCHAR2(500) | | 제재 사유 |
| **STARTS_AT** | TIMESTAMP | | 시작 일시 |
| **ENDS_AT** | TIMESTAMP | | 종료 일시 (NULL이면 영구) |
| **RELEASE_REASON** | VARCHAR2(500) | | 해제 사유 |
| **RELEASED_BY_EMAIL** | VARCHAR2(100) | | 해제 처리자 이메일 |

#### **ADMIN_MODERATION_ACTION_TB (모더레이션 로그)**
| 컬럼명 | 타입 | 제약조건 | 설명 |
| :--- | :--- | :--- | :--- |
| **MODERATION_ACTION_ID**| NUMBER(19) | PK, SEQ | 로그 식별자 |
| **TARGET_TYPE** | VARCHAR2(20) | | 대상 (BOARD, COMMENT) |
| **TARGET_ID** | NUMBER(19) | | 대상 식별자 |
| **ACTION_TYPE** | VARCHAR2(40) | | 액션 (HIDE, RECOVER) |
| **REASON** | VARCHAR2(500) | | 사유 |
| **ACTOR_MEMBER_ID** | NUMBER(19) | FK (MEMBER) | 수행 관리자 식별자 |
| **ACTOR_EMAIL** | VARCHAR2(100) | | 수행 관리자 이메일 |

---

## 3. 주요 관계 (Relationships)
1.  **Member - Level (1:1)**: 모든 회원은 가입 시 하나의 레벨 정보를 가집니다.
2.  **Member - Board (1:N)**: 한 회원은 여러 게시글을 작성할 수 있습니다.
3.  **Board - Comment (1:N)**: 한 게시글에는 여러 댓글이 달릴 수 있습니다.
4.  **Member - Sanction (1:N)**: 한 회원은 여러 번의 제재 이력을 가질 수 있습니다.
5.  **Member - Report (1:N)**: 한 회원은 여러 건의 신고를 접수(Reporter)하거나, 여러 번 신고(Target)당할 수 있습니다.
