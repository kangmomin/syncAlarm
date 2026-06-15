# SyncAlarm Server

SyncAlarm(크로스 디바이스 알람 앱)의 백엔드. **Go + PostgreSQL**, **Railway** 호스팅.

역할: 계정 인증(Google OAuth → 자체 JWT), 알람 설정 동기화, 해제/스누즈 **실시간 전파(WebSocket)**.
알람 발령은 각 클라이언트가 로컬에서 수행하므로(Local-first) 서버 부하는 가볍다. 전체 기획은 저장소 루트 `PRD.md` 참조.

## 요구 사항
- Go 1.26+
- PostgreSQL (로컬 또는 Railway) — 2단계부터 필요

## 로컬 실행

    cp .env.example .env      # 값 채우기
    go run ./cmd/server
    curl localhost:8080/healthz   # -> ok

## 환경변수

| 변수 | 설명 | 기본 |
|------|------|------|
| `ENV` | dev / prod | dev |
| `PORT` | 리슨 포트 (Railway 자동 주입, 수동 설정 금지) | 8080 |
| `LOG_LEVEL` | debug / info / warn / error | info |
| `DATABASE_URL` | Postgres 연결 (2단계~) | - |
| `JWT_SECRET` / `JWT_TTL_SEC` | JWT 서명 키 / 만료(초) (3단계~) | - |
| `GOOGLE_CLIENT_IDS` | 허용 OAuth client_id 목록(콤마) (3단계~) | - |
| `FCM_CREDENTIALS_JSON` | FCM 서비스 계정 (7단계, 없으면 noop) | - |

## 배포 (Railway)
- 모노레포이므로 Railway 서비스의 **Root Directory = `server/`** 로 지정
- Nixpacks 자동 빌드 (`railway.json`의 `buildCommand`)
- PostgreSQL 플러그인 추가 후 `DATABASE_URL` reference variable 연결
- `PORT`는 Railway가 자동 주입 (수동 설정 금지)

## 구조

    cmd/server/main.go     조립(config→DB→migrate→hub→router→graceful shutdown)
    internal/config        env 설정
    internal/db            pgxpool, goose 마이그레이션, sqlc 쿼리
    internal/auth          Google ID 토큰 검증, JWT, 인증 미들웨어
    internal/httpapi       라우터·핸들러·DTO
    internal/service       유스케이스(auth/device/alarm/event)
    internal/ws            WebSocket 허브(실시간 fan-out)
    internal/push          FCM 전송
    internal/domain        순수 도메인 타입
    migrations             SQL 마이그레이션(부팅 시 자동 적용)
