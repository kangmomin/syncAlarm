package service

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"time"

	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgtype"
	"github.com/jackc/pgx/v5/pgxpool"

	"syncalarm/internal/db"
	"syncalarm/internal/db/sqlc"
	"syncalarm/internal/ws"
)

type AlarmService struct {
	q   *sqlc.Queries
	hub *ws.Hub // nil이면 동기화 브로드캐스트 비활성
}

func NewAlarmService(pool *pgxpool.Pool, hub *ws.Hub) *AlarmService {
	return &AlarmService{q: sqlc.New(pool), hub: hub}
}

// AlarmInput은 알람 생성/수정 입력이다. JSONB 필드는 서버가 해석하지 않고
// 동기화 페이로드로만 저장한다(미션 종류 진화에 유연).
type AlarmInput struct {
	TimeOfDay      string
	RepeatDays     []int16
	Label          string
	Enabled        bool
	Missions       json.RawMessage
	Location       json.RawMessage
	Sound          json.RawMessage
	Snooze         json.RawMessage
	MaxDurationMin int32
}

func (in *AlarmInput) normalize() error {
	if !validTimeOfDay(in.TimeOfDay) {
		return fmt.Errorf("%w: timeOfDay must be HH:MM", ErrInvalidInput)
	}
	if in.RepeatDays == nil {
		in.RepeatDays = []int16{}
	}
	for _, d := range in.RepeatDays {
		if d < 0 || d > 6 {
			return fmt.Errorf("%w: repeatDays must be 0..6", ErrInvalidInput)
		}
	}
	if len(in.Missions) == 0 {
		in.Missions = json.RawMessage("[]")
	}
	if len(in.Sound) == 0 {
		in.Sound = json.RawMessage("{}")
	}
	if len(in.Snooze) == 0 {
		in.Snooze = json.RawMessage(`{"enabled":false,"intervalMin":5,"maxCount":3}`)
	}
	if in.MaxDurationMin <= 0 {
		in.MaxDurationMin = 15
	}
	for _, raw := range []json.RawMessage{in.Missions, in.Sound, in.Snooze} {
		if !json.Valid(raw) {
			return fmt.Errorf("%w: invalid json in alarm payload", ErrInvalidInput)
		}
	}
	if len(in.Location) > 0 && !json.Valid(in.Location) {
		return fmt.Errorf("%w: invalid location json", ErrInvalidInput)
	}
	return nil
}

func validTimeOfDay(s string) bool {
	_, err := time.Parse("15:04", s)
	return err == nil
}

func locationBytes(r json.RawMessage) []byte {
	if len(r) == 0 {
		return nil // location은 nullable
	}
	return r
}

func (s *AlarmService) Create(ctx context.Context, userID, deviceID string, in AlarmInput) (sqlc.Alarm, error) {
	uid, err := db.ParseUUID(userID)
	if err != nil {
		return sqlc.Alarm{}, fmt.Errorf("%w: bad user id", ErrInvalidInput)
	}
	if err := in.normalize(); err != nil {
		return sqlc.Alarm{}, err
	}
	a, err := s.q.CreateAlarm(ctx, sqlc.CreateAlarmParams{
		UserID:         uid,
		TimeOfDay:      in.TimeOfDay,
		RepeatDays:     in.RepeatDays,
		Label:          in.Label,
		Enabled:        in.Enabled,
		Missions:       in.Missions,
		Location:       locationBytes(in.Location),
		Sound:          in.Sound,
		MaxDurationMin: in.MaxDurationMin,
		Snooze:         in.Snooze,
	})
	if err != nil {
		return sqlc.Alarm{}, fmt.Errorf("create alarm: %w", err)
	}
	s.broadcast(userID, deviceID, a)
	return a, nil
}

func (s *AlarmService) Get(ctx context.Context, userID, alarmID string) (sqlc.Alarm, error) {
	uid, err := db.ParseUUID(userID)
	if err != nil {
		return sqlc.Alarm{}, ErrNotFound
	}
	aid, err := db.ParseUUID(alarmID)
	if err != nil {
		return sqlc.Alarm{}, ErrNotFound
	}
	a, err := s.q.GetAlarm(ctx, sqlc.GetAlarmParams{ID: aid, UserID: uid})
	if errors.Is(err, pgx.ErrNoRows) {
		return sqlc.Alarm{}, ErrNotFound
	}
	if err != nil {
		return sqlc.Alarm{}, fmt.Errorf("get alarm: %w", err)
	}
	return a, nil
}

func (s *AlarmService) List(ctx context.Context, userID string) ([]sqlc.Alarm, error) {
	uid, err := db.ParseUUID(userID)
	if err != nil {
		return nil, fmt.Errorf("%w: bad user id", ErrInvalidInput)
	}
	alarms, err := s.q.ListAlarms(ctx, uid)
	if err != nil {
		return nil, fmt.Errorf("list alarms: %w", err)
	}
	return alarms, nil
}

// ListSince는 since 이후 변경분(soft delete 포함)을 반환한다(델타 동기화).
func (s *AlarmService) ListSince(ctx context.Context, userID string, since time.Time) ([]sqlc.Alarm, error) {
	uid, err := db.ParseUUID(userID)
	if err != nil {
		return nil, fmt.Errorf("%w: bad user id", ErrInvalidInput)
	}
	alarms, err := s.q.ListAlarmsSince(ctx, sqlc.ListAlarmsSinceParams{
		UserID:    uid,
		UpdatedAt: pgtype.Timestamptz{Time: since, Valid: true},
	})
	if err != nil {
		return nil, fmt.Errorf("list alarms since: %w", err)
	}
	return alarms, nil
}

// Update는 LWW(F2.4)를 적용한다. 충돌 시 서버 최신본과 ErrConflict를 함께 반환한다.
func (s *AlarmService) Update(ctx context.Context, userID, deviceID, alarmID string, in AlarmInput, expectedUpdatedAt time.Time) (sqlc.Alarm, error) {
	uid, err := db.ParseUUID(userID)
	if err != nil {
		return sqlc.Alarm{}, fmt.Errorf("%w: bad user id", ErrInvalidInput)
	}
	aid, err := db.ParseUUID(alarmID)
	if err != nil {
		return sqlc.Alarm{}, ErrNotFound
	}
	if err := in.normalize(); err != nil {
		return sqlc.Alarm{}, err
	}
	a, err := s.q.UpdateAlarmLWW(ctx, sqlc.UpdateAlarmLWWParams{
		TimeOfDay:         in.TimeOfDay,
		RepeatDays:        in.RepeatDays,
		Label:             in.Label,
		Enabled:           in.Enabled,
		Missions:          in.Missions,
		Location:          locationBytes(in.Location),
		Sound:             in.Sound,
		MaxDurationMin:    in.MaxDurationMin,
		Snooze:            in.Snooze,
		ID:                aid,
		UserID:            uid,
		ExpectedUpdatedAt: pgtype.Timestamptz{Time: expectedUpdatedAt, Valid: true},
	})
	if errors.Is(err, pgx.ErrNoRows) {
		// 0 rows = LWW 거부(오래된 쓰기) 또는 미존재. 구분하기 위해 현재 상태를 조회한다.
		current, gerr := s.q.GetAlarm(ctx, sqlc.GetAlarmParams{ID: aid, UserID: uid})
		if errors.Is(gerr, pgx.ErrNoRows) {
			return sqlc.Alarm{}, ErrNotFound
		}
		if gerr != nil {
			return sqlc.Alarm{}, fmt.Errorf("get alarm after conflict: %w", gerr)
		}
		return current, ErrConflict
	}
	if err != nil {
		return sqlc.Alarm{}, fmt.Errorf("update alarm: %w", err)
	}
	s.broadcast(userID, deviceID, a)
	return a, nil
}

func (s *AlarmService) Delete(ctx context.Context, userID, deviceID, alarmID string) error {
	uid, err := db.ParseUUID(userID)
	if err != nil {
		return fmt.Errorf("%w: bad user id", ErrInvalidInput)
	}
	aid, err := db.ParseUUID(alarmID)
	if err != nil {
		return ErrNotFound
	}
	a, err := s.q.SoftDeleteAlarm(ctx, sqlc.SoftDeleteAlarmParams{ID: aid, UserID: uid})
	if errors.Is(err, pgx.ErrNoRows) {
		return ErrNotFound
	}
	if err != nil {
		return fmt.Errorf("delete alarm: %w", err)
	}
	s.broadcast(userID, deviceID, a) // soft delete도 전파(deletedAt 포함)
	return nil
}

// broadcast는 알람 변경을 같은 계정의 다른 기기로 실시간 전파한다(F2 동기화).
func (s *AlarmService) broadcast(userID, exceptDevice string, a sqlc.Alarm) {
	if s.hub == nil {
		return
	}
	s.hub.Broadcast(userID, exceptDevice, alarmUpdatedEnv(a))
}

func alarmUpdatedEnv(a sqlc.Alarm) ws.Envelope {
	m := map[string]any{
		"id":             db.UUIDString(a.ID),
		"timeOfDay":      a.TimeOfDay,
		"repeatDays":     a.RepeatDays,
		"label":          a.Label,
		"enabled":        a.Enabled,
		"missions":       json.RawMessage(a.Missions),
		"sound":          json.RawMessage(a.Sound),
		"maxDurationMin": a.MaxDurationMin,
		"snooze":         json.RawMessage(a.Snooze),
		"updatedAt":      tsRFC(a.UpdatedAt),
	}
	if len(a.Location) > 0 {
		m["location"] = json.RawMessage(a.Location)
	}
	if a.DeletedAt.Valid {
		m["deletedAt"] = tsRFC(a.DeletedAt)
	}
	p, _ := json.Marshal(map[string]any{"alarm": m})
	return ws.Envelope{Type: "alarm.updated", Payload: p}
}
