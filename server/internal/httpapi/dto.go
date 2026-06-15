package httpapi

import (
	"time"

	"github.com/jackc/pgx/v5/pgtype"

	"syncalarm/internal/db"
	"syncalarm/internal/db/sqlc"
)

type deviceDTO struct {
	ID         string `json:"id"`
	Type       string `json:"type"`
	Name       string `json:"name"`
	Online     bool   `json:"online"`
	LastSeenAt string `json:"lastSeenAt"`
}

func deviceToDTO(d sqlc.Device) deviceDTO {
	return deviceDTO{
		ID:         db.UUIDString(d.ID),
		Type:       d.Type,
		Name:       d.Name,
		Online:     d.Online,
		LastSeenAt: tsString(d.LastSeenAt),
	}
}

// tsString은 pgtype.Timestamptz를 RFC3339(UTC) 문자열로 변환한다(빈 값이면 "").
func tsString(t pgtype.Timestamptz) string {
	if !t.Valid {
		return ""
	}
	return t.Time.UTC().Format(time.RFC3339)
}
