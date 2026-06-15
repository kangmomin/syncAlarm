-- +goose Up
-- 기기별 런타임 상태 + 해제/스누즈 이벤트 로그. 이벤트는 멱등성과
-- 오프라인 복귀 동기화(PRD F5.3)의 진실 원천(메모리가 아닌 DB)이다.
CREATE TABLE alarm_runtime_state (
  alarm_id     UUID NOT NULL REFERENCES alarms(id) ON DELETE CASCADE,
  device_id    UUID NOT NULL REFERENCES devices(id) ON DELETE CASCADE,
  fired_at     TIMESTAMPTZ NOT NULL,                  -- 발령 회차 식별(클라이언트 생성)
  status       TEXT NOT NULL CHECK (status IN ('ringing','snoozed','dismissed','missed')),
  snooze_count INT NOT NULL DEFAULT 0,
  updated_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (alarm_id, device_id, fired_at)
);

CREATE TABLE alarm_event (
  id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  alarm_id     UUID NOT NULL REFERENCES alarms(id) ON DELETE CASCADE,
  user_id      UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  fired_at     TIMESTAMPTZ NOT NULL,                  -- 발령 회차
  kind         TEXT NOT NULL CHECK (kind IN ('dismiss','snooze')),
  by_device_id UUID REFERENCES devices(id) ON DELETE SET NULL,
  snooze_until TIMESTAMPTZ,                           -- kind=snooze일 때 다음 발령 시각
  created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
-- dismiss는 발령 회차당 1건만 허용한다(★멱등, PRD E4: 동시 해제 시 1건·fan-out 1회).
-- snooze는 같은 회차에 maxCount까지 반복되므로 UNIQUE를 걸지 않는다(snooze_until로 구분).
CREATE UNIQUE INDEX uq_alarm_event_dismiss ON alarm_event (alarm_id, fired_at) WHERE kind = 'dismiss';
CREATE INDEX idx_event_user_created ON alarm_event(user_id, created_at);

-- +goose Down
DROP TABLE IF EXISTS alarm_event;
DROP TABLE IF EXISTS alarm_runtime_state;
