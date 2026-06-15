-- name: InsertDismissEvent :one
-- 멱등(PRD E4): 같은 발령 회차에 dismiss가 이미 있으면 아무것도 하지 않는다(0 rows 반환).
-- 부분 UNIQUE 인덱스 uq_alarm_event_dismiss(WHERE kind='dismiss')를 충돌 대상으로 추론한다.
INSERT INTO alarm_event (alarm_id, user_id, fired_at, kind, by_device_id)
VALUES ($1, $2, $3, 'dismiss', $4)
ON CONFLICT (alarm_id, fired_at) WHERE kind = 'dismiss'
DO NOTHING
RETURNING *;

-- name: InsertSnoozeEvent :one
-- snooze는 회차당 여러 번 가능하므로 멱등 제약 없이 삽입한다.
INSERT INTO alarm_event (alarm_id, user_id, fired_at, kind, by_device_id, snooze_until)
VALUES ($1, $2, $3, 'snooze', $4, $5)
RETURNING *;

-- name: GetDismissEvent :one
-- 회차 해제 상태 조회(F5.3 복귀 동기화 폴백).
SELECT * FROM alarm_event
WHERE alarm_id = $1 AND fired_at = $2 AND kind = 'dismiss';

-- name: ListEventsSince :many
-- 오프라인 복귀 동기화(F5.3): since 이후 발생한 해제/스누즈 이벤트 재전송.
SELECT * FROM alarm_event
WHERE user_id = $1 AND created_at > $2
ORDER BY created_at;

-- name: UpsertRuntimeState :exec
-- 기기별 런타임 상태(ringing/snoozed/dismissed/missed) 갱신.
INSERT INTO alarm_runtime_state (alarm_id, device_id, fired_at, status, snooze_count)
VALUES ($1, $2, $3, $4, $5)
ON CONFLICT (alarm_id, device_id, fired_at)
DO UPDATE SET status = EXCLUDED.status, snooze_count = EXCLUDED.snooze_count, updated_at = now();
