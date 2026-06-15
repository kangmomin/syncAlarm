package httpapi

import (
	"encoding/json"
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

type alarmDTO struct {
	ID             string          `json:"id"`
	TimeOfDay      string          `json:"timeOfDay"`
	RepeatDays     []int16         `json:"repeatDays"`
	Label          string          `json:"label"`
	Enabled        bool            `json:"enabled"`
	Missions       json.RawMessage `json:"missions"`
	Location       json.RawMessage `json:"location,omitempty"`
	Sound          json.RawMessage `json:"sound"`
	MaxDurationMin int32           `json:"maxDurationMin"`
	Snooze         json.RawMessage `json:"snooze"`
	UpdatedAt      string          `json:"updatedAt"`
	DeletedAt      string          `json:"deletedAt,omitempty"`
}

func alarmToDTO(a sqlc.Alarm) alarmDTO {
	d := alarmDTO{
		ID:             db.UUIDString(a.ID),
		TimeOfDay:      a.TimeOfDay,
		RepeatDays:     a.RepeatDays,
		Label:          a.Label,
		Enabled:        a.Enabled,
		Missions:       json.RawMessage(a.Missions),
		Sound:          json.RawMessage(a.Sound),
		MaxDurationMin: a.MaxDurationMin,
		Snooze:         json.RawMessage(a.Snooze),
		UpdatedAt:      tsString(a.UpdatedAt),
		DeletedAt:      tsString(a.DeletedAt),
	}
	if len(a.Location) > 0 {
		d.Location = json.RawMessage(a.Location)
	}
	if d.RepeatDays == nil {
		d.RepeatDays = []int16{}
	}
	return d
}

// tsString은 pgtype.Timestamptz를 RFC3339(UTC) 문자열로 변환한다(빈 값이면 "").
func tsString(t pgtype.Timestamptz) string {
	if !t.Valid {
		return ""
	}
	return t.Time.UTC().Format(time.RFC3339)
}
