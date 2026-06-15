-- name: CreateAlarm :one
INSERT INTO alarms (
  user_id, time_of_day, repeat_days, label, enabled,
  missions, location, sound, max_duration_min, snooze
) VALUES (
  $1, $2, $3, $4, $5, $6, $7, $8, $9, $10
)
RETURNING *;

-- name: GetAlarm :one
SELECT * FROM alarms
WHERE id = $1 AND user_id = $2 AND deleted_at IS NULL;

-- name: ListAlarms :many
SELECT * FROM alarms
WHERE user_id = $1 AND deleted_at IS NULL
ORDER BY created_at;

-- name: ListAlarmsSince :many
-- 델타 동기화: since 이후 변경(soft delete 포함). 삭제도 전파해 클라가 제거하게 한다.
SELECT * FROM alarms
WHERE user_id = $1 AND updated_at > $2
ORDER BY updated_at;

-- name: UpdateAlarmLWW :one
-- Last-Write-Wins(PRD F2.4): 클라의 expected_updated_at이 서버 값 이상일 때만 적용한다.
-- 새 updated_at은 서버 시계로 갱신(clock skew 방지). 조건 불만족/미존재 시 0 rows.
UPDATE alarms SET
  time_of_day = sqlc.arg('time_of_day'),
  repeat_days = sqlc.arg('repeat_days'),
  label = sqlc.arg('label'),
  enabled = sqlc.arg('enabled'),
  missions = sqlc.arg('missions'),
  location = sqlc.arg('location'),
  sound = sqlc.arg('sound'),
  max_duration_min = sqlc.arg('max_duration_min'),
  snooze = sqlc.arg('snooze'),
  updated_at = now()
WHERE id = sqlc.arg('id')
  AND user_id = sqlc.arg('user_id')
  AND deleted_at IS NULL
  AND updated_at <= sqlc.arg('expected_updated_at')
RETURNING *;

-- name: SoftDeleteAlarm :one
UPDATE alarms SET deleted_at = now(), updated_at = now()
WHERE id = $1 AND user_id = $2 AND deleted_at IS NULL
RETURNING *;
