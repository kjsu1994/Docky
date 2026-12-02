# Docky

Docky 서비스(`https://docky.co.kr`)의 백엔드(Spring Boot), 프론트엔드(React + Vite), 배포 설정을 하나로 관리하는 모노레포입니다.

> 기존 `CommunityServer`(`honeyBadger`)와 `client` 저장소의 전체 커밋 히스토리를 `git subtree`로 보존해 통합했습니다.

---

## Repository Structure

```text
Docky/
├── server/                     # Spring Boot 2.7 (Java 17 / Gradle) 백엔드 API & STOMP 실시간 서버
│   ├── src/
│   ├── gradle/
│   ├── build.gradle
│   ├── Dockerfile.runtime
│   └── README.md               # 백엔드 상세 문서
├── client/                     # React 19 + Vite 7 + Tailwind CSS 3.4 프론트엔드 SPA
│   ├── src/
│   ├── public/
│   ├── scripts/                # 정적 스모크 테스트 스크립트
│   ├── package.json
│   └── README.md               # 프론트엔드 상세 문서
├── deploy/                     # Kubernetes(Kustomize) 배포 레퍼런스 및 운영 가이드
│   ├── k8s/kustomization.yml
│   └── README.md
├── .github/
│   ├── PULL_REQUEST_TEMPLATE.md
│   └── workflows/
│       ├── ci-backend.yml      # server/** 변경 시 자동 컴파일 및 단위 테스트
│       └── ci-frontend.yml     # client/** 변경 시 자동 빌드 및 스모크 검증
├── .env.example                # 환경변수 템플릿 (실제 시크릿 커밋 금지)
└── README.md
```

---

## Tech Stack

- **Backend (`server/`)**: Java 17 (sourceCompatibility 11), Spring Boot 2.7.9, Spring Security + JWT/OAuth2, Spring Data JPA + QueryDSL + Flyway, Oracle DB, Redis, MinIO(S3), WebSocket/STOMP, Ollama AI (`ornith:9b-q4_K_M` / `ornith-1.5:9b`)
- **Frontend (`client/`)**: React 19, Vite 7, Tailwind CSS 3.4, React Router 7, Motion / GSAP / PixiJS, STOMP.js
- **Infrastructure (`deploy/`)**: Kubernetes (`namespace: docky`), Nginx, Cloudflare Tunnel (`cloudflared`), Host GPU Ollama (`http://host.docker.internal:11434`)

---

## Quick Start

### 1. Backend (`server/`)

```bash
cd server

# 컴파일 확인
./gradlew compileJava compileTestJava

# 핵심 단위 테스트
./gradlew test --tests "community.game.tabletop.service.*" --tests "community.ai.service.*" --tests "community.config.SecuritySecretsValidatorTest"

# 운영 JAR 패키징
./gradlew bootJar
```

> Windows PowerShell에서는 `./gradlew` 대신 `.\gradlew.bat`을 사용합니다.

### 2. Frontend (`client/`)

```bash
cd client

# 의존성 설치
npm ci

# 로컬 개발 서버 (Vite)
npm run dev

# 프로덕션 번들 빌드
npm run build

# 정적 스모크 테스트 (서버/브라우저 없이 실행 가능)
npm run smoke:text-quality && npm run smoke:theme-background && npm run smoke:game-motion && npm run smoke:navigation-routes
```

---

## CI / Path-Filtered Workflows

모노레포로 통합되어 있지만 **경로 필터(`paths:`)**를 통해 변경된 영역만 독립 검증합니다.

- `server/**` 변경 → `.github/workflows/ci-backend.yml` (JDK 17, Gradle 컴파일 및 단위 테스트)
- `client/**` 변경 → `.github/workflows/ci-frontend.yml` (Node 22, `npm ci`, `npm run build`, 스모크 검증)

---

## Documentation

- 백엔드 상세 가이드: [server/README.md](./server/README.md)
- 프론트엔드 상세 가이드: [client/README.md](./client/README.md)
- 배포 및 Kubernetes 운영 가이드: [deploy/README.md](./deploy/README.md)
