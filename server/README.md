# SyncAlarm Server

SyncAlarm(크로스 디바이스 알람 앱)의 백엔드. **Go + PostgreSQL**, **Railway** 호스팅.

역할: 계정 인증(Google OAuth → 자체 JWT), 알람 설정 동기화, 해제/스누즈 **실시간 전파(WebSocket)**.
알람 발령은 각 클라이언트가 로컬에서 수행하므로(Local-first) 서버 부하는 가볍다. 전체 기획은 저장소 루트 `PRD.md` 참조.

## 요구 사항
- Go 1.26+
- PostgreSQL (로컬 또는 Railway)

## 로컬 실행

    cp .env.example .env      # 값 채우기 (최소 DATABASE_URL)
    go run ./cmd/server
    curl localhost:8080/healthz   # -> ok
    curl localhost:8080/readyz    # -> ready (DB 연결 시)

## 환경변수

| 변수 | 설명 | 기본 |
|------|------|------|
| `ENV` | dev / prod (`prod`면 강한 JWT_SECRET 강제) | dev |
| `PORT` | 리슨 포트 (Railway 자동 주입, 수동 설정 금지) | 8080 |
| `LOG_LEVEL` | debug / info / warn / error | info |
| `DATABASE_URL` | Postgres 연결 (부팅 시 goose 마이그레이션 자동 적용) | - |
| `JWT_SECRET` / `JWT_TTL_SEC` | JWT 서명 키(비-dev는 32바이트+ 필수) / 만료(초) | - / 3600 |
| `GOOGLE_CLIENT_IDS` | 허용 OAuth client_id 목록(콤마) | - |
| `FCM_CREDENTIALS_JSON` | FCM 서비스 계정 JSON (없으면 noop) | - |

## API (`/v1`, 보호 라우트는 `Authorization: Bearer <JWT>`)

| Method | Path | 설명 |
|--------|------|------|
| GET | `/healthz` `/readyz` | 프로세스 / DB 준비 |
| POST | `/v1/auth/google` | `{idToken, deviceType, deviceName, fcmToken?}` → JWT |
| GET·PATCH·DELETE | `/v1/devices[/{id}]` | 페어링 기기 목록·갱신·해제 (online은 라이브 WS 멤버십) |
| GET | `/v1/alarms[?since=RFC3339]` | 목록 / 델타(삭제 포함) |
| POST·GET·PUT·DELETE | `/v1/alarms[/{id}]` | CRUD (PUT은 LWW — `updatedAt` 필수, 충돌 시 409+서버본) |
| POST | `/v1/alarms/{id}/dismiss` | `{firedAt}` — WS 끊긴 기기용 해제 백업(멱등) |
| GET | `/v1/alarms/{id}/state?firedAt=` | 회차 해제 상태(F5.3 복귀 폴백) |
| GET | `/v1/ws` | WebSocket (헤더 또는 `?token=`) |

### WebSocket 메시지 (`{type, ts?, payload}`)
- 서버→클라: `hello{deviceId,serverTime}` · `alarm.updated{alarm}` · `dismiss{alarmId,firedAt,byDeviceId}` · `snooze{alarmId,firedAt,byDeviceId,snoozeUntil,snoozeCount}`
- 클라→서버: `dismiss` · `snooze` · `state{alarmId,firedAt,status,snoozeCount}` · `resync{since?}` · `ping`
- 클라이언트는 90초 idle 타임아웃을 피하기 위해 주기적으로 `ping`을 보내야 한다.

### firedAt 계약 (중요)
`firedAt`은 **양 기기가 공유하는 발령 회차 식별자**다. 기기별 로컬 시계의 실제 발령 순간이 아니라,
**결정론적 occurrence 키(예: 스케줄된 발령 시각)** 를 양 기기가 동일하게 생성해 보내야
clock skew(PRD E12) 상황에서도 같은 회차로 매칭되어 "한 기기 해제 → 양쪽 정지"(F5)와
멱등(E4)이 성립한다. 서버는 `firedAt`을 불투명 키로 다룬다.

## 배포 (Railway)
- 모노레포이므로 Railway 서비스의 **Root Directory = `server/`** 로 지정
- Nixpacks 자동 빌드 (`railway.json`), PostgreSQL 플러그인 + `DATABASE_URL` reference variable
- `PORT`는 Railway가 자동 주입

## 검증 (로컬, DATABASE_URL 설정 후)

    # 헬스
    curl -s localhost:8080/healthz        # ok
    curl -s localhost:8080/readyz         # ready

    # 인증 (Google ID 토큰 필요) → JWT
    TOKEN=$(curl -s -X POST localhost:8080/v1/auth/google \
      -H 'Content-Type: application/json' \
      -d '{"idToken":"<GOOGLE_ID_TOKEN>","deviceType":"android","deviceName":"S25"}' | jq -r .token)
    curl -s localhost:8080/v1/devices -H "Authorization: Bearer $TOKEN"

    # 알람
    curl -s -X POST localhost:8080/v1/alarms -H "Authorization: Bearer $TOKEN" \
      -H 'Content-Type: application/json' \
      -d '{"timeOfDay":"07:00","repeatDays":[1,2,3,4,5],"label":"기상","enabled":true,
           "missions":[{"type":"math","config":{"count":3,"difficulty":"normal"}}]}'

    # WebSocket fan-out (npm i -g wscat), 같은 계정의 두 기기 토큰으로:
    wscat -c "ws://localhost:8080/v1/ws" -H "Authorization: Bearer $TOKEN"
    # A에서 {"type":"dismiss","payload":{"alarmId":"<ID>","firedAt":"2026-06-15T07:00:00Z"}}
    #  → B는 수신, A는 미수신, 중복 dismiss는 멱등(재전파 없음)

## 구조

    cmd/server/main.go     조립(config→DB→migrate→hub→router→graceful shutdown)
    internal/config        env 설정·검증
    internal/db            pgxpool, goose 마이그레이션, sqlc 쿼리/생성물
    internal/auth          Google ID 토큰 검증, JWT
    internal/httpapi       라우터·핸들러·미들웨어·DTO
    internal/service       유스케이스(auth/device/alarm/event)
    internal/ws            WebSocket 허브(단일 owner 고루틴, fan-out)
    internal/push          FCM 전송(인터페이스 + noop/fcm)
    migrations             SQL 마이그레이션(부팅 시 자동 적용)
