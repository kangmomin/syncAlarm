-- name: UpsertUser :one
-- google_sub(안정 식별자)로 사용자를 식별한다. 재로그인 시 이메일만 갱신.
INSERT INTO users (google_sub, email)
VALUES ($1, $2)
ON CONFLICT (google_sub) DO UPDATE SET email = EXCLUDED.email
RETURNING *;

-- name: GetUserByID :one
SELECT * FROM users WHERE id = $1;
