-- name: UpsertDevice :one
-- 같은 (user, type) 기기는 갱신한다(재로그인/기기 교체). PRD F1.3의 모바일1+데스크톱1 모델.
INSERT INTO devices (user_id, type, name, fcm_token, online, last_seen_at)
VALUES ($1, $2, $3, $4, true, now())
ON CONFLICT (user_id, type) DO UPDATE
  SET name = EXCLUDED.name,
      fcm_token = COALESCE(EXCLUDED.fcm_token, devices.fcm_token),
      online = true,
      last_seen_at = now()
RETURNING *;

-- name: ListDevicesByUser :many
SELECT * FROM devices WHERE user_id = $1 ORDER BY created_at;

-- name: GetDevice :one
SELECT * FROM devices WHERE id = $1 AND user_id = $2;

-- name: UpdateDevice :one
UPDATE devices
SET name = COALESCE(sqlc.narg('name'), name),
    fcm_token = COALESCE(sqlc.narg('fcm_token'), fcm_token)
WHERE id = sqlc.arg('id') AND user_id = sqlc.arg('user_id')
RETURNING *;

-- name: DeleteDevice :exec
DELETE FROM devices WHERE id = $1 AND user_id = $2;

-- name: SetDeviceOnline :exec
UPDATE devices SET online = $2, last_seen_at = now() WHERE id = $1;
