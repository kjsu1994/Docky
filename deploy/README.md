# Docky Deployment Guide (Kubernetes)

운영 서비스(`https://docky.co.kr`)는 Kubernetes `docky` 네임스페이스에서 무중단 롤링 업데이트로 운영합니다.

> **보안 원칙**: 실제 운영 `Secret`, DB 비밀번호, API 키, 인증서, Cloudflare Tunnel 토큰은 절대 Git에 커밋하지 않습니다.

---

## Workload Overview (`namespace: docky`)

| Workload | 역할 | 비고 |
| --- | --- | --- |
| `backend` | Spring Boot API + STOMP 서버 | `ghcr.io/kjsu1994/docky-backend:<tag>` |
| `nginx` | 정적 SPA 서빙 + `/api`, `/ws` 리버스 프록시 | `ghcr.io/kjsu1994/docky-frontend-nginx:<tag>` |
| `oracle` | Oracle Database (PVC `oracle-data`) | 영속 볼륨 유지 |
| `redis` | 세션·실시간 팬아웃·캐시 (PVC `redis-data`) | 영속 볼륨 유지 |
| `minio` | 오브젝트 스토리지 (PVC `minio-data`) | 영속 볼륨 유지 |
| `cloudflared` | Cloudflare Tunnel 인그레스 | 외부 도메인 연결 |
| Host GPU Ollama | 로컬 LLM 추론 (`http://host.docker.internal:11434`) | `ornith:9b-q4_K_M`, `ornith-1.5:9b` |

---

## Rolling Deploy & Rollback

### 1. 백엔드 배포
```bash
# 1) JAR 빌드
cd server
./gradlew bootJar

# 2) 런타임 이미지 빌드 (태그 예시: YYYYMMDD-HHMMSS)
docker build -f Dockerfile.runtime -t ghcr.io/kjsu1994/docky-backend:<TAG> .

# 3) K8s 롤링 업데이트 및 헬스 확인
kubectl -n docky set image deployment/backend backend=ghcr.io/kjsu1994/docky-backend:<TAG>
kubectl -n docky rollout status deployment/backend --timeout=180s
```

### 2. 프론트엔드 배포
```bash
# 1) 정적 번들 빌드
cd client
npm ci
npm run build

# 2) Nginx 정적 이미지 빌드 및 롤링 업데이트
kubectl -n docky set image deployment/nginx nginx=ghcr.io/kjsu1994/docky-frontend-nginx:<TAG>
kubectl -n docky rollout status deployment/nginx --timeout=120s
```

### 3. 즉시 롤백
```bash
kubectl -n docky rollout undo deployment/backend
kubectl -n docky rollout undo deployment/nginx
```
