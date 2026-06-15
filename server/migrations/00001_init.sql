-- +goose Up
-- 계정·기기·알람 핵심 스키마. 미션/위치/스누즈/사운드는 JSONB로 불투명 저장한다
-- (서버는 동기화 페이로드로만 다루고 미션 내용을 해석하지 않음 → 미션 종류 진화에 유연).
CREATE EXTENSION IF NOT EXISTS pgcrypto;

CREATE TABLE users (
  id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  google_sub    TEXT NOT NULL UNIQUE,                 -- Google 안정 식별자(로그인 upsert 키)
  email         TEXT NOT NULL,
  auth_provider TEXT NOT NULL DEFAULT 'google',
  created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE devices (
  id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id      UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  type         TEXT NOT NULL CHECK (type IN ('android','windows')),
  name         TEXT NOT NULL DEFAULT '',
  fcm_token    TEXT,                                  -- android, 앱 종료 대비 푸시
  last_seen_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  online       BOOLEAN NOT NULL DEFAULT false,        -- WS 연결 시 true(best-effort)
  created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE (user_id, type)                              -- PRD F1.3: 모바일1+데스크톱1 DB 강제
);
CREATE INDEX idx_devices_user ON devices(user_id);

CREATE TABLE alarms (
  id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id          UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  time_of_day      TEXT NOT NULL,                     -- "HH:MM", 기기 로컬시간 기준(PRD E7)
  repeat_days      SMALLINT[] NOT NULL DEFAULT '{}',  -- 0=일 .. 6=토
  label            TEXT NOT NULL DEFAULT '',
  enabled          BOOLEAN NOT NULL DEFAULT true,
  missions         JSONB NOT NULL DEFAULT '[]',
  location         JSONB,                             -- {lat,lng,radiusM,enabled} | null (모바일)
  sound            JSONB NOT NULL DEFAULT '{}',       -- 메타만 동기화(출력은 로컬, PRD F2.5)
  max_duration_min INT NOT NULL DEFAULT 15,
  snooze           JSONB NOT NULL DEFAULT '{"enabled":false,"intervalMin":5,"maxCount":3}',
  updated_at       TIMESTAMPTZ NOT NULL DEFAULT now(),-- LWW 기준(PRD F2.4)
  deleted_at       TIMESTAMPTZ,                       -- soft delete(삭제도 전파)
  created_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_alarms_user_updated ON alarms(user_id, updated_at);

-- +goose Down
DROP TABLE IF EXISTS alarms;
DROP TABLE IF EXISTS devices;
DROP TABLE IF EXISTS users;
DROP EXTENSION IF EXISTS pgcrypto;
