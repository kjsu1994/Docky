# 🌿 커뮤니티페이지 백엔드 API 명세서

> **Base URL** : `http://localhost:8080`  
> **인증 방식** : JWT Bearer Token  
> **응답 형식** : `application/json` (snake_case)  
> **파일 업로드** : `multipart/form-data`  
> **작성일** : 2026-02-17

---

## 📋 목차

1. [인증 (Auth)](#1-인증-auth)
2. [회원 (Members)](#2-회원-members)
3. [게시판 (Boards)](#3-게시판-boards)
4. [댓글 (Comments)](#4-댓글-comments)
5. [파일 (File)](#5-파일-file)
6. [랭킹 (Ranking)](#6-랭킹-ranking)
7. [뉴스 (News)](#7-뉴스-news)
8. [전기요금 계산기 (Calculator)](#8-전기요금-계산기-calculator)
9. [ChatGPT (GPT)](#9-chatgpt-gpt)
10. [공통 에러 코드](#10-공통-에러-코드)

---

## 공통 사항

### 인증 헤더
```
Authorization: Bearer {accessToken}
```

### 공통 응답 래퍼
단건 응답:
```json
{
  "data": { }
}
```
다건 응답 (페이지네이션):
```json
{
  "data": [ ],
  "pageInfo": {
    "page": 1,
    "size": 10,
    "totalElements": 50,
    "totalPages": 5
  }
}
```

---

## 1. 인증 (Auth)

### 1-1. 로그인

| 항목 | 내용 |
|------|------|
| Method | `POST` |
| URL | `/members/login` |
| 인증 | 불필요 |

**Request Body**
```json
{
  "email": "codestates1@gmail.com",
  "password": "abcd1234"
}
```

**Response**
- HTTP Status: `200 OK`
- 토큰은 **Response Header**로 전달됨

| 헤더 | 설명 |
|------|------|
| `Authorization` | `Bearer {accessToken}` |
| `Refresh` | `{refreshToken}` |

**Response Body**
```json
{
  "member_id": 1,
  "email": "codestates1@gmail.com",
  "name": "홍길동",
  "phone": "010-1234-5678",
  "point": "100",
  "tree_count": "5",
  "profile_url": "http://localhost:9000/upload-files/profile.jpg",
  "member_status": "활동중",
  "level_dto": {
    "user_name": "홍길동",
    "level": 3,
    "level_exp": 250,
    "total_exp": 750
  }
}
```

**에러 케이스**

| Status | 설명 |
|--------|------|
| `401` | 이메일 또는 비밀번호 불일치 |
| `403` | 정지된 계정 (BAN) |

---

### 1-2. 로그아웃

| 항목 | 내용 |
|------|------|
| Method | `POST` |
| URL | `/members/logout` |
| 인증 | 필요 |

**Response**
- HTTP Status: `200 OK`

---

## 2. 회원 (Members)

### 2-1. 회원가입

| 항목 | 내용 |
|------|------|
| Method | `POST` |
| URL | `/members` |
| 인증 | 불필요 |

**Request Body**
```json
{
  "email": "test@example.com",
  "password": "abcd1234",
  "name": "홍길동",
  "phone": "010-1234-5678"
}
```

| 필드 | 타입 | 필수 | 유효성 |
|------|------|------|--------|
| `email` | String | ✅ | 이메일 형식 |
| `password` | String | ✅ | 영문+숫자+특수문자, 8~12자 |
| `name` | String | ✅ | 공백 불가 |
| `phone` | String | ✅ | `010-XXXX-XXXX` 형식 |

**Response**
- HTTP Status: `201 Created`

```json
{
  "member_id": 3,
  "email": "test@example.com",
  "name": "홍길동",
  "phone": "010-1234-5678",
  "point": "0",
  "tree_count": "0",
  "profile_url": null,
  "member_status": "활동중",
  "level_dto": null
}
```

---

### 2-2. 내 정보 조회 (마이페이지)

| 항목 | 내용 |
|------|------|
| Method | `GET` |
| URL | `/members` |
| 인증 | 필요 |

**Response**
- HTTP Status: `200 OK`

```json
{
  "member_id": 1,
  "email": "codestates1@gmail.com",
  "name": "홍길동",
  "phone": "010-1234-5678",
  "point": "350",
  "tree_count": "12",
  "profile_url": "http://localhost:9000/upload-files/profile.jpg",
  "member_status": "활동중",
  "level_dto": {
    "user_name": "홍길동",
    "level": 5,
    "level_exp": 400,
    "total_exp": 2400
  }
}
```

---

### 2-3. 회원 정보 수정

| 항목 | 내용 |
|------|------|
| Method | `PATCH` |
| URL | `/members/{member-id}` |
| 인증 | 필요 (본인만) |

**Path Variable**

| 파라미터 | 타입 | 설명 |
|----------|------|------|
| `member-id` | Long | 회원 ID |

**Request Body**
```json
{
  "name": "김철수",
  "phone": "010-9999-8888",
  "password": "newpass1!"
}
```

**Response**
- HTTP Status: `200 OK`

```json
{
  "data": {
    "member_id": 1,
    "email": "codestates1@gmail.com",
    "name": "김철수",
    "phone": "010-9999-8888",
    "point": "350",
    "tree_count": "12",
    "profile_url": null,
    "member_status": "활동중",
    "level_dto": {
      "user_name": "김철수",
      "level": 5,
      "level_exp": 400,
      "total_exp": 2400
    }
  }
}
```

---

### 2-4. 회원 탈퇴

| 항목 | 내용 |
|------|------|
| Method | `DELETE` |
| URL | `/members` |
| 인증 | 필요 |

**Response**
- HTTP Status: `204 No Content`
- Body: `"회원탈퇴 완료."`

---

## 3. 게시판 (Boards)

### 게시판 종류 (kindOfBoard)

| 값 | 설명 |
|----|------|
| `FREE_BOARD` | 자유게시판 |
| `ECO_REVIEW` | 친환경 리뷰 |
| `GREEN_ACTIVE` | 녹색활동 |

### 검색 타입 (searchType)

| 값 | 설명 |
|----|------|
| `TITLE` | 제목 검색 |
| `CONTENTS` | 내용 검색 |
| `WRITER` | 작성자 검색 |

---

### 3-1. 게시글 목록 조회 (검색 포함)

| 항목 | 내용 |
|------|------|
| Method | `GET` |
| URL | `/boards` |
| 인증 | 필요 |

**Query Parameters**

| 파라미터 | 타입 | 필수 | 기본값 | 설명 |
|----------|------|------|--------|------|
| `kind` | String | ✅ | - | 게시판 종류 |
| `searchType` | String | ❌ | - | 검색 타입 |
| `searchValue` | String | ❌ | - | 검색어 |
| `page` | int | ❌ | 1 | 페이지 번호 |
| `size` | int | ❌ | 100 | 페이지 크기 |

**예시**
```
GET /boards?kind=FREE_BOARD&searchType=TITLE&searchValue=환경&page=1&size=10
```

**Response**
- HTTP Status: `200 OK`

```json
[
  {
    "board_id": 12,
    "title": "환경 보호 실천 방법",
    "contents": "오늘부터 텀블러를 사용하기 시작했습니다...",
    "board_creator": "홍길동",
    "creator_level": "3",
    "member": {
      "profile_url": "http://localhost:9000/upload-files/profile.jpg"
    },
    "like_count": 25,
    "view_count": 142,
    "delegate_image_path": "http://localhost:9000/upload-files/eco.jpg",
    "created_at": "2026-02-10T14:23:11",
    "modified_at": "2026-02-10T14:23:11"
  }
]
```

---

### 3-2. 게시글 상세 조회

| 항목 | 내용 |
|------|------|
| Method | `GET` |
| URL | `/boards/{board-id}` |
| 인증 | 불필요 |

**Path Variable**

| 파라미터 | 타입 | 설명 |
|----------|------|------|
| `board-id` | Long | 게시글 ID |

**Response**
- HTTP Status: `200 OK`
- 조회 시 `view_count` 자동 증가

```json
{
  "board_id": 12,
  "title": "환경 보호 실천 방법",
  "contents": "오늘부터 텀블러를 사용하기 시작했습니다...",
  "like_count": 25,
  "view_count": 143,
  "member": {
    "member_id": 1,
    "email": "codestates1@gmail.com",
    "name": "홍길동",
    "phone": "010-1234-5678",
    "point": "350",
    "tree_count": "12",
    "profile_url": "http://localhost:9000/upload-files/profile.jpg",
    "member_status": "활동중",
    "level_dto": null
  },
  "creator_level": 3,
  "upload_dto": [
    {
      "file_id": 5,
      "file_name": "eco_image.jpg",
      "image_path": "http://host.docker.internal:9000/upload-files/eco_image.jpg"
    }
  ],
  "created_at": "2026-02-10T14:23:11",
  "modified_at": "2026-02-10T14:23:11"
}
```

---

### 3-3. 게시글 작성

| 항목 | 내용 |
|------|------|
| Method | `POST` |
| URL | `/boards?kind={kindOfBoard}` |
| 인증 | 필요 |
| Content-Type | `multipart/form-data` |

**Query Parameter**

| 파라미터 | 타입 | 필수 | 설명 |
|----------|------|------|------|
| `kind` | String | ✅ | 게시판 종류 |

**Form Data**

| 필드 | 타입 | 필수 | 유효성 |
|------|------|------|--------|
| `title` | String | ✅ | 최대 100자 |
| `contents` | String | ✅ | 최대 5000자 |
| `files` | File[] | ❌ | 파일 최대 10MB, 다중 가능 |

**Postman 설정**
```
POST http://localhost:8080/boards?kind=FREE_BOARD
Content-Type: multipart/form-data

Body (form-data):
  title    : "환경 보호 실천 방법"
  contents : "오늘부터 텀블러를 사용하기 시작했습니다."
  files    : [파일 선택]
```

**Response**
- HTTP Status: `201 Created`

```json
{
  "data": {
    "board_id": 15,
    "title": "환경 보호 실천 방법",
    "contents": "오늘부터 텀블러를 사용하기 시작했습니다.",
    "like_count": 0,
    "view_count": 0,
    "delegate_image_path": "http://host.docker.internal:9000/upload-files/eco.jpg",
    "member": { "member_id": 1, "name": "홍길동", "..." : "..." },
    "upload_dto": [
      {
        "file_id": 8,
        "file_name": "eco.jpg",
        "image_path": "http://host.docker.internal:9000/upload-files/eco.jpg"
      }
    ],
    "created_at": "2026-02-17T10:00:00",
    "modified_at": "2026-02-17T10:00:00"
  }
}
```

---

### 3-4. 게시글 수정

| 항목 | 내용 |
|------|------|
| Method | `PATCH` |
| URL | `/boards/{board-id}?kind={kindOfBoard}` |
| 인증 | 필요 (본인만) |
| Content-Type | `multipart/form-data` |

**Form Data**

| 필드 | 타입 | 필수 |
|------|------|------|
| `title` | String | ✅ |
| `contents` | String | ✅ |
| `files` | File[] | ❌ |

**Response**
- HTTP Status: `200 OK`
- 응답 구조는 게시글 작성과 동일

---

### 3-5. 게시글 삭제

| 항목 | 내용 |
|------|------|
| Method | `DELETE` |
| URL | `/boards/{board-id}` |
| 인증 | 필요 (본인만) |

**Response**
- HTTP Status: `204 No Content`

---

### 3-6. 게시글 좋아요 (토글)

| 항목 | 내용 |
|------|------|
| Method | `POST` |
| URL | `/boards/{board-id}/Like` |
| 인증 | 필요 |

**Response**
- HTTP Status: `200 OK`

```json
{
  "data": {
    "board_id": 12,
    "title": "환경 보호 실천 방법",
    "like_count": 26,
    "view_count": 143
  }
}
```

---

### 3-7. 내가 작성한 게시글 목록

| 항목 | 내용 |
|------|------|
| Method | `GET` |
| URL | `/boards/myBoards` |
| 인증 | 필요 |

**Query Parameters**

| 파라미터 | 기본값 | 설명 |
|----------|--------|------|
| `page` | 1 | 페이지 번호 |
| `size` | 10 | 페이지 크기 |

**Response**
- HTTP Status: `200 OK`
- 응답 구조는 게시글 목록 조회와 동일

---

## 4. 댓글 (Comments)

### 4-1. 댓글 작성

| 항목 | 내용 |
|------|------|
| Method | `POST` |
| URL | `/comments` |
| 인증 | 필요 |

**Request Body**
```json
{
  "boardId": 12,
  "contents": "좋은 정보 감사합니다!"
}
```

**Response**
- HTTP Status: `201 Created`

```json
{
  "data": {
    "comment_id": 7,
    "contents": "좋은 정보 감사합니다!",
    "like_count": 0,
    "created_at": "2026-02-17T11:30:00",
    "modified_at": "2026-02-17T11:30:00",
    "member": {
      "member_id": 1,
      "email": "codestates1@gmail.com",
      "name": "홍길동",
      "phone": "010-1234-5678",
      "point": "350",
      "tree_count": "12",
      "profile_url": null,
      "member_status": "활동중",
      "level_dto": null
    },
    "creator_level": 3
  }
}
```

---

### 4-2. 댓글 단건 조회

| 항목 | 내용 |
|------|------|
| Method | `GET` |
| URL | `/comments/{comment-id}` |
| 인증 | 불필요 |

**Response**
- HTTP Status: `200 OK`
- 응답 구조는 댓글 작성과 동일

---

### 4-3. 게시글의 댓글 목록 조회

| 항목 | 내용 |
|------|------|
| Method | `GET` |
| URL | `/comments` |
| 인증 | 불필요 |

**Query Parameters**

| 파라미터 | 타입 | 필수 | 설명 |
|----------|------|------|------|
| `boardId` | Long | ✅ | 게시글 ID |
| `page` | int | ✅ | 페이지 번호 (1부터) |
| `size` | int | ✅ | 페이지 크기 |

**예시**
```
GET /comments?boardId=12&page=1&size=10
```

**Response**
- HTTP Status: `200 OK`

```json
{
  "data": [
    {
      "comment_id": 7,
      "contents": "좋은 정보 감사합니다!",
      "like_count": 3,
      "created_at": "2026-02-17T11:30:00",
      "modified_at": "2026-02-17T11:30:00",
      "member": {
        "member_id": 1,
        "name": "홍길동",
        "profile_url": null,
        "member_status": "활동중"
      },
      "creator_level": 3
    }
  ],
  "page_info": {
    "page": 1,
    "size": 10,
    "total_elements": 3,
    "total_pages": 1
  }
}
```

---

### 4-4. 댓글 수정

| 항목 | 내용 |
|------|------|
| Method | `PATCH` |
| URL | `/comments/{comment-id}` |
| 인증 | 필요 (본인만) |

**Request Body**
```json
{
  "contents": "수정된 댓글 내용입니다."
}
```

**Response**
- HTTP Status: `200 OK`
- 응답 구조는 댓글 작성과 동일

---

### 4-5. 댓글 삭제

| 항목 | 내용 |
|------|------|
| Method | `DELETE` |
| URL | `/comments/{comment-id}` |
| 인증 | 필요 (본인만) |

**Response**
- HTTP Status: `204 No Content`

---

### 4-6. 댓글 좋아요

| 항목 | 내용 |
|------|------|
| Method | `POST` |
| URL | `/comments/{comment-id}/Like` |
| 인증 | 필요 |

**Response**
- HTTP Status: `200 OK`

```json
{
  "data": {
    "comment_id": 7,
    "member_id": 1,
    "contents": "좋은 정보 감사합니다!",
    "like_count": 4,
    "created_at": "2026-02-17T11:30:00",
    "modified_at": "2026-02-17T11:30:00",
    "member": { "...": "..." }
  }
}
```

---

## 5. 파일 (File)

### 5-1. 파일 다운로드

> MinIO(Docker 내부)에 저장된 파일을 백엔드가 프록시하여 브라우저로 스트리밍합니다.  
> 파일 ID는 게시글 상세 조회의 `upload_dto[].file_id` 값을 사용합니다.

| 항목 | 내용 |
|------|------|
| Method | `GET` |
| URL | `/file/{file-id}` |
| 인증 | 불필요 (permitAll) |

**Path Variable**

| 파라미터 | 타입 | 설명 |
|----------|------|------|
| `file-id` | Long | 파일 ID |

**예시**
```
GET http://localhost:8080/file/5
```

**Response**
- HTTP Status: `200 OK`
- Content-Type: 파일 형식에 따라 자동 설정 (`image/jpeg`, `application/pdf` 등)
- Content-Disposition: `attachment; filename*=UTF-8''파일명.jpg`
- Body: **파일 바이너리 스트림**

> 💡 **Postman 팁**: `Send` 버튼 옆 ▼ 클릭 → `Send and Download` 선택 시 실제 파일 저장 가능

**에러 케이스**

| Status | 설명 |
|--------|------|
| `404` | 해당 file_id가 DB에 없는 경우 |
| `500` | MinIO에서 파일을 가져오지 못한 경우 |

---

## 6. 랭킹 (Ranking)

### 6-1. 자유게시판 랭킹 (좋아요 순 TOP 5)

| 항목 | 내용 |
|------|------|
| Method | `GET` |
| URL | `/boards/rankFreeBoards` |
| 인증 | 불필요 |

**Response**
- HTTP Status: `200 OK`

```json
[
  {
    "board_id": 3,
    "title": "친환경 실천 100일 챌린지 후기",
    "like_count": 87,
    "view_count": 1234
  },
  {
    "board_id": 7,
    "title": "제로웨이스트 생활 한 달 후기",
    "like_count": 65,
    "view_count": 890
  }
]
```

---

### 6-2. 친환경 리뷰 랭킹 (좋아요 순 TOP 5)

| 항목 | 내용 |
|------|------|
| Method | `GET` |
| URL | `/boards/rankEcoBoards` |
| 인증 | 불필요 |

**Response** : 자유게시판 랭킹과 동일한 구조

---

### 6-3. 녹색활동 랭킹 (좋아요 순 TOP 5)

| 항목 | 내용 |
|------|------|
| Method | `GET` |
| URL | `/boards/rankGreenBoards` |
| 인증 | 불필요 |

**Response** : 자유게시판 랭킹과 동일한 구조

---

### 6-4. 레벨 랭킹 (경험치 순 TOP 10)

| 항목 | 내용 |
|------|------|
| Method | `GET` |
| URL | `/members/levelRanks` |
| 인증 | 불필요 |

**Response**
- HTTP Status: `200 OK`

```json
[
  {
    "user_name": "홍길동",
    "level": 10,
    "level_exp": 500,
    "total_exp": 9500
  },
  {
    "user_name": "김철수",
    "level": 8,
    "level_exp": 200,
    "total_exp": 7200
  }
]
```

---

### 6-5. 기부 랭킹 (나무 기부 수 순 TOP 10)

| 항목 | 내용 |
|------|------|
| Method | `GET` |
| URL | `/members/donationRanks` |
| 인증 | 불필요 |

**Response**
- HTTP Status: `200 OK`

```json
[
  {
    "name": "홍길동",
    "tree_count": "42"
  },
  {
    "name": "김철수",
    "tree_count": "31"
  }
]
```

---

## 7. 뉴스 (News)

### 7-1. 뉴스 검색 (Naver API 연동)

| 항목 | 내용 |
|------|------|
| Method | `GET` |
| URL | `/news` |
| 인증 | 불필요 |

**Query Parameters**

| 파라미터 | 타입 | 필수 | 기본값 | 설명 |
|----------|------|------|--------|------|
| `query` | String | ❌ | `"환경"` | 검색어 |
| `start` | int | ❌ | `1` | 검색 시작 위치 |
| `display` | int | ❌ | `20` | 검색 결과 수 (최대 100) |
| `sort` | String | ❌ | `"sim"` | 정렬 (`sim`: 정확도순, `date`: 날짜순) |

**예시**
```
GET /news?query=탄소중립&sort=date&display=10
```

**Response**
- HTTP Status: `200 OK`

```json
{
  "total": 128450,
  "start": 1,
  "display": 10,
  "items": [
    {
      "title": "탄소중립 정책 강화 방안 발표",
      "originallink": "https://news.example.com/article/12345",
      "link": "https://n.news.naver.com/article/12345",
      "description": "정부가 2030년까지 탄소 배출량을 40% 감축하는 계획을 발표했다...",
      "pubDate": "Mon, 17 Feb 2026 09:00:00 +0900"
    }
  ]
}
```

---

## 8. 전기요금 계산기 (Calculator)

### 8-1. 전기요금 계산

| 항목 | 내용 |
|------|------|
| Method | `POST` |
| URL | `/calculators` |
| 인증 | 불필요 |

**Request Body**
```json
{
  "powerConsumption": "1000",
  "hour": "8"
}
```

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| `powerConsumption` | String | ✅ | 소비 전력 (W 단위, 숫자 문자열) |
| `hour` | String | ✅ | 하루 사용 시간 (시간 단위, 숫자 문자열) |

**계산 방식**
- 월간 총 사용량(kWh) = `(hour × powerConsumption × 30) × 0.001`
- 전기 요금 : 누진제 6단계 적용

| 구간 | 기본요금 | 단가 |
|------|----------|------|
| 0 ~ 100 kWh | 400원 | 59.1원/kWh |
| 101 ~ 200 kWh | 890원 | 122.6원/kWh |
| 201 ~ 300 kWh | 1,560원 | 183.0원/kWh |
| 301 ~ 400 kWh | 3,750원 | 273.2원/kWh |
| 401 ~ 500 kWh | 7,110원 | 406.7원/kWh |
| 500 kWh 초과 | 12,600원 | 690.8원/kWh |

**Response**
- HTTP Status: `200 OK`

```json
{
  "data": {
    "power_consumption": "1000",
    "hour": "8",
    "total_usage": 240,
    "electric_charges": 32240
  }
}
```

| 필드 | 설명 |
|------|------|
| `total_usage` | 월간 총 사용량 (kWh) |
| `electric_charges` | 예상 월 전기요금 (원) |

**계산 예시**  
1000W × 8h × 30일 × 0.001 = **240kWh**  
→ 기본요금 1,560원 + (100×59.1) + (100×122.6) + (40×183.0) = **약 32,240원**

---

## 9. ChatGPT (GPT)

### 9-1. ChatGPT 질문

| 항목 | 내용 |
|------|------|
| Method | `POST` |
| URL | `/gpt/question` |
| 인증 | 불필요 |

**Request Body**
```json
{
  "question": "탄소중립을 실천하는 방법을 5가지 알려줘"
}
```

**Response**
- HTTP Status: `200 OK`

```json
{
  "answer": "탄소중립 실천 방법 5가지:\n1. 대중교통 이용하기\n2. 텀블러와 장바구니 사용하기\n3. 에너지 절약 가전제품 사용하기\n4. 채식 위주 식단 구성하기\n5. 재활용 철저히 실천하기"
}
```

---

## 10. 공통 에러 코드

| HTTP Status | 설명 | 주요 발생 상황 |
|-------------|------|----------------|
| `400 Bad Request` | 잘못된 요청 | 유효성 검사 실패, 필수값 누락 |
| `401 Unauthorized` | 인증 실패 | 토큰 없음, 토큰 만료, 비밀번호 불일치 |
| `403 Forbidden` | 권한 없음 | 타인의 리소스 접근, 정지 계정 |
| `404 Not Found` | 리소스 없음 | 존재하지 않는 게시글/댓글/파일 ID |
| `500 Internal Server Error` | 서버 오류 | MinIO 연결 오류, DB 오류 등 |

**에러 응답 예시**
```json
{
  "status": 400,
  "message": "이메일은 공백이 아니여야 합니다.",
  "fieldErrors": [
    {
      "field": "email",
      "rejectedValue": "",
      "reason": "이메일 형식이 올바르지 않습니다."
    }
  ]
}
```

---

## 📌 부록 - Postman 빠른 설정 가이드

### 환경 변수 설정 (Postman Environment)

| 변수명 | 초기값 |
|--------|--------|
| `baseUrl` | `http://localhost:8080` |
| `accessToken` | (로그인 후 자동 저장) |

### 로그인 후 토큰 자동 저장 스크립트 (Tests 탭)

```javascript
// Postman Tests 탭에 붙여넣기
const authHeader = pm.response.headers.get("Authorization");
if (authHeader) {
    pm.environment.set("accessToken", authHeader.replace("Bearer ", ""));
}
```

### Authorization 헤더 자동 적용

Collection 설정 → Auth 탭 → **Bearer Token** → `{{accessToken}}`

---

*최종 수정: 2026-02-17*