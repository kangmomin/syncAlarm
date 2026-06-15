package service

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"log/slog"
	"time"

	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgtype"
	"github.com/jackc/pgx/v5/pgxpool"

	"syncalarm/internal/db"
	"syncalarm/internal/db/sqlc"
	"syncalarm/internal/push"
	"syncalarm/internal/ws"
)

// EventService는 해제/스누즈 이벤트를 멱등 기록하고 같은 계정의 다른 기기로 fan-out한다.
// WebSocket 메시지 핸들러이자 REST 백업(dismiss/state)의 유스케이스이다.
type EventService struct {
	q    *sqlc.Queries
	hub  *ws.Hub
	push push.Sender
}

func NewEventService(pool *pgxpool.Pool, hub *ws.Hub, sender push.Sender) *EventService {
	return &EventService{q: sqlc.New(pool), hub: hub, push: sender}
}

// --- WebSocket MessageHandler ---

func (s *EventService) Handle(ctx context.Context, userID, deviceID string, env ws.Envelope) []ws.Envelope {
	switch env.Type {
	case "dismiss":
		var p struct {
			AlarmID string `json:"alarmId"`
			FiredAt string `json:"firedAt"`
		}
		if err := json.Unmarshal(env.Payload, &p); err != nil {
			return []ws.Envelope{errEnv("bad dismiss payload")}
		}
		if err := s.Dismiss(ctx, userID, deviceID, p.AlarmID, p.FiredAt); err != nil {
			return []ws.Envelope{errEnv(userMessage(err))}
		}
		return nil
	case "snooze":
		var p struct {
			AlarmID     string `json:"alarmId"`
			FiredAt     string `json:"firedAt"`
			SnoozeUntil string `json:"snoozeUntil"`
			SnoozeCount int32  `json:"snoozeCount"`
		}
		if err := json.Unmarshal(env.Payload, &p); err != nil {
			return []ws.Envelope{errEnv("bad snooze payload")}
		}
		if err := s.Snooze(ctx, userID, deviceID, p.AlarmID, p.FiredAt, p.SnoozeUntil, p.SnoozeCount); err != nil {
			return []ws.Envelope{errEnv(userMessage(err))}
		}
		return nil
	case "state":
		return s.handleState(ctx, userID, deviceID, env.Payload)
	case "resync":
		return s.handleResync(ctx, userID, env.Payload)
	case "ping":
		return []ws.Envelope{{Type: "pong"}}
	default:
		return []ws.Envelope{errEnv("unknown message type: " + env.Type)}
	}
}

// Dismiss는 해제를 멱등 기록하고 다른 기기로 fan-out한다(REST/WS 공용).
// NOTE: firedAt은 양 기기가 공유하는 "발령 회차 식별자"여야 한다(클라이언트 계약).
// 기기별 로컬 시계의 실제 발령 순간이 아니라 결정론적 occurrence 키(예: 스케줄된 발령 시각)를
// 보내야 clock skew(E12) 상황에서도 같은 회차로 매칭된다.
func (s *EventService) Dismiss(ctx context.Context, userID, deviceID, alarmIDStr, firedAtStr string) error {
	uid, did, aid, fa, err := s.parseEventKeys(userID, deviceID, alarmIDStr, firedAtStr)
	if err != nil {
		return err
	}
	if err := s.assertAlarmOwned(ctx, aid, uid); err != nil {
		return err
	}

	_, err = s.q.InsertDismissEvent(ctx, sqlc.InsertDismissEventParams{
		AlarmID: aid, UserID: uid, FiredAt: fa, ByDeviceID: did,
	})
	already := errors.Is(err, pgx.ErrNoRows) // 부분 UNIQUE 충돌 = 이미 해제됨(멱등)
	if err != nil && !already {
		return fmt.Errorf("insert dismiss: %w", err)
	}

	if rerr := s.q.UpsertRuntimeState(ctx, sqlc.UpsertRuntimeStateParams{
		AlarmID: aid, DeviceID: did, FiredAt: fa, Status: "dismissed", SnoozeCount: 0,
	}); rerr != nil {
		slog.Warn("upsert runtime state (dismiss)", "err", rerr)
	}

	// 최초 해제만 전파한다(중복 해제는 fan-out하지 않음).
	if !already {
		norm := tsRFC(fa) // 정규화된 firedAt으로 전파(live/resync 표현 일치)
		if s.hub != nil {
			s.hub.Broadcast(userID, deviceID, dismissEnv(alarmIDStr, norm, deviceID))
		}
		// 푸시는 best-effort 폴백 — 요청/연결 컨텍스트를 막지 않게 분리 실행한다.
		go s.notifyOfflineAndroid(context.WithoutCancel(ctx), userID, deviceID, alarmIDStr, norm)
	}
	return nil
}

// Snooze는 스누즈를 기록하고 다른 기기로 fan-out한다(스누즈는 회차당 여러 번 가능).
func (s *EventService) Snooze(ctx context.Context, userID, deviceID, alarmIDStr, firedAtStr, snoozeUntilStr string, snoozeCount int32) error {
	uid, did, aid, fa, err := s.parseEventKeys(userID, deviceID, alarmIDStr, firedAtStr)
	if err != nil {
		return err
	}
	if err := s.assertAlarmOwned(ctx, aid, uid); err != nil {
		return err
	}

	var su pgtype.Timestamptz
	if snoozeUntilStr != "" {
		t, perr := time.Parse(time.RFC3339, snoozeUntilStr)
		if perr != nil {
			return fmt.Errorf("%w: snoozeUntil must be RFC3339", ErrInvalidInput)
		}
		su = pgtype.Timestamptz{Time: t, Valid: true}
	}

	if _, err := s.q.InsertSnoozeEvent(ctx, sqlc.InsertSnoozeEventParams{
		AlarmID: aid, UserID: uid, FiredAt: fa, ByDeviceID: did, SnoozeUntil: su,
	}); err != nil {
		return fmt.Errorf("insert snooze: %w", err)
	}

	if rerr := s.q.UpsertRuntimeState(ctx, sqlc.UpsertRuntimeStateParams{
		AlarmID: aid, DeviceID: did, FiredAt: fa, Status: "snoozed", SnoozeCount: snoozeCount,
	}); rerr != nil {
		slog.Warn("upsert runtime state (snooze)", "err", rerr)
	}

	if s.hub != nil {
		s.hub.Broadcast(userID, deviceID, snoozeEnv(alarmIDStr, tsRFC(fa), deviceID, tsRFC(su), snoozeCount))
	}
	return nil
}

// AlarmState는 회차 해제 상태다(REST GET /alarms/{id}/state, F5.3 폴백).
type AlarmState struct {
	AlarmID     string
	FiredAt     string
	Dismissed   bool
	DismissedAt string
}

func (s *EventService) DismissState(ctx context.Context, userID, alarmIDStr, firedAtStr string) (AlarmState, error) {
	uid, _, aid, fa, err := s.parseEventKeys(userID, "00000000-0000-0000-0000-000000000000", alarmIDStr, firedAtStr)
	if err != nil {
		return AlarmState{}, err
	}
	if err := s.assertAlarmOwned(ctx, aid, uid); err != nil {
		return AlarmState{}, err
	}
	st := AlarmState{AlarmID: alarmIDStr, FiredAt: firedAtStr}
	ev, err := s.q.GetDismissEvent(ctx, sqlc.GetDismissEventParams{AlarmID: aid, FiredAt: fa})
	if errors.Is(err, pgx.ErrNoRows) {
		return st, nil // 아직 해제 안 됨
	}
	if err != nil {
		return AlarmState{}, fmt.Errorf("get dismiss event: %w", err)
	}
	st.Dismissed = true
	st.DismissedAt = tsRFC(ev.CreatedAt)
	return st, nil
}

func (s *EventService) handleState(ctx context.Context, userID, deviceID string, raw json.RawMessage) []ws.Envelope {
	var p struct {
		AlarmID     string `json:"alarmId"`
		FiredAt     string `json:"firedAt"`
		Status      string `json:"status"`
		SnoozeCount int32  `json:"snoozeCount"`
	}
	if err := json.Unmarshal(raw, &p); err != nil {
		return []ws.Envelope{errEnv("bad state payload")}
	}
	switch p.Status {
	case "ringing", "snoozed", "dismissed", "missed":
	default:
		return []ws.Envelope{errEnv("bad status")}
	}
	uid, err := db.ParseUUID(userID)
	if err != nil {
		return []ws.Envelope{errEnv("bad user")}
	}
	did, err := db.ParseUUID(deviceID)
	if err != nil {
		return []ws.Envelope{errEnv("bad device")}
	}
	aid, err := db.ParseUUID(p.AlarmID)
	if err != nil {
		return []ws.Envelope{errEnv("bad alarmId")}
	}
	firedAt, err := time.Parse(time.RFC3339, p.FiredAt)
	if err != nil {
		return []ws.Envelope{errEnv("bad firedAt")}
	}
	// dismiss/snooze와 동일하게 알람 소유를 검증한다(타 사용자 알람에 상태 기록 차단, IDOR 방지).
	if err := s.assertAlarmOwned(ctx, aid, uid); err != nil {
		return []ws.Envelope{errEnv(userMessage(err))}
	}
	if err := s.q.UpsertRuntimeState(ctx, sqlc.UpsertRuntimeStateParams{
		AlarmID: aid, DeviceID: did, FiredAt: pgtype.Timestamptz{Time: firedAt, Valid: true},
		Status: p.Status, SnoozeCount: p.SnoozeCount,
	}); err != nil {
		slog.Warn("upsert runtime state (state)", "err", err)
	}
	return nil
}

func (s *EventService) handleResync(ctx context.Context, userID string, raw json.RawMessage) []ws.Envelope {
	var p struct {
		Since string `json:"since"`
	}
	_ = json.Unmarshal(raw, &p)
	// 빈/유실 cursor면 전체 이력 대신 최근 24시간으로 제한한다(과거 이벤트 폭주 방지).
	since := time.Now().Add(-24 * time.Hour)
	if p.Since != "" {
		if t, err := time.Parse(time.RFC3339, p.Since); err == nil {
			since = t
		}
	}
	uid, err := db.ParseUUID(userID)
	if err != nil {
		return []ws.Envelope{errEnv("bad user")}
	}
	events, err := s.q.ListEventsSince(ctx, sqlc.ListEventsSinceParams{
		UserID: uid, CreatedAt: pgtype.Timestamptz{Time: since, Valid: true},
	})
	if err != nil {
		slog.Error("resync list events", "err", err)
		return []ws.Envelope{errEnv("resync failed")}
	}
	out := make([]ws.Envelope, 0, len(events))
	for _, e := range events {
		out = append(out, eventToEnv(e))
	}
	return out
}

// notifyOfflineAndroid는 WS 미연결 android 기기에 FCM 푸시를 보낸다(발신 기기 제외).
// best-effort online DB 컬럼이 아니라 허브 실시간 멤버십을 진실로 사용한다(연결/해제 레이스 회피).
func (s *EventService) notifyOfflineAndroid(ctx context.Context, userID, exceptDeviceID, alarmID, firedAt string) {
	if s.push == nil {
		return
	}
	ctx, cancel := context.WithTimeout(ctx, 10*time.Second)
	defer cancel()
	uid, err := db.ParseUUID(userID)
	if err != nil {
		return
	}
	devices, err := s.q.ListDevicesByUser(ctx, uid)
	if err != nil {
		slog.Warn("notify: list devices", "err", err)
		return
	}
	for _, d := range devices {
		deviceID := db.UUIDString(d.ID)
		if d.Type != "android" || d.FcmToken == nil || *d.FcmToken == "" {
			continue
		}
		if deviceID == exceptDeviceID {
			continue
		}
		if s.hub != nil && s.hub.IsOnline(userID, deviceID) {
			continue // WS로 이미 받았음
		}
		if err := s.push.SendDismiss(ctx, *d.FcmToken, alarmID, firedAt); err != nil {
			slog.Warn("fcm send failed", "device", deviceID, "err", err)
		}
	}
}

// --- 헬퍼 ---

func (s *EventService) parseEventKeys(userID, deviceID, alarmIDStr, firedAtStr string) (uid, did, aid pgtype.UUID, fa pgtype.Timestamptz, err error) {
	if uid, err = db.ParseUUID(userID); err != nil {
		return uid, did, aid, fa, fmt.Errorf("%w: bad user id", ErrInvalidInput)
	}
	if did, err = db.ParseUUID(deviceID); err != nil {
		return uid, did, aid, fa, fmt.Errorf("%w: bad device id", ErrInvalidInput)
	}
	if aid, err = db.ParseUUID(alarmIDStr); err != nil {
		return uid, did, aid, fa, fmt.Errorf("%w: bad alarmId", ErrInvalidInput)
	}
	firedAt, perr := time.Parse(time.RFC3339, firedAtStr)
	if perr != nil {
		return uid, did, aid, fa, fmt.Errorf("%w: firedAt must be RFC3339", ErrInvalidInput)
	}
	fa = pgtype.Timestamptz{Time: firedAt, Valid: true}
	return uid, did, aid, fa, nil
}

// assertAlarmOwned는 알람이 해당 사용자 소유인지 확인한다(타 사용자 알람 조작 차단).
func (s *EventService) assertAlarmOwned(ctx context.Context, aid, uid pgtype.UUID) error {
	if _, err := s.q.GetAlarm(ctx, sqlc.GetAlarmParams{ID: aid, UserID: uid}); err != nil {
		if errors.Is(err, pgx.ErrNoRows) {
			return ErrNotFound
		}
		return fmt.Errorf("assert alarm owned: %w", err)
	}
	return nil
}

// userMessage는 WS 클라이언트에 보낼 안전한 에러 메시지를 만든다.
func userMessage(err error) string {
	switch {
	case errors.Is(err, ErrNotFound):
		return "alarm not found"
	case errors.Is(err, ErrInvalidInput):
		return err.Error()
	default:
		slog.Error("event handling error", "err", err)
		return "internal error"
	}
}

func tsRFC(t pgtype.Timestamptz) string {
	if !t.Valid {
		return ""
	}
	// RFC3339Nano로 소수초를 보존한다(LWW/델타 동기화 round-trip 일관성, 절삭 시 spurious 409).
	return t.Time.UTC().Format(time.RFC3339Nano)
}

func errEnv(msg string) ws.Envelope {
	p, _ := json.Marshal(map[string]string{"error": msg})
	return ws.Envelope{Type: "error", Payload: p}
}

func dismissEnv(alarmID, firedAt, byDevice string) ws.Envelope {
	p, _ := json.Marshal(map[string]any{
		"alarmId": alarmID, "firedAt": firedAt, "byDeviceId": byDevice,
	})
	return ws.Envelope{Type: "dismiss", Payload: p}
}

func snoozeEnv(alarmID, firedAt, byDevice, snoozeUntil string, count int32) ws.Envelope {
	p, _ := json.Marshal(map[string]any{
		"alarmId": alarmID, "firedAt": firedAt, "byDeviceId": byDevice,
		"snoozeUntil": snoozeUntil, "snoozeCount": count,
	})
	return ws.Envelope{Type: "snooze", Payload: p}
}

func eventToEnv(e sqlc.AlarmEvent) ws.Envelope {
	m := map[string]any{
		"alarmId":    db.UUIDString(e.AlarmID),
		"firedAt":    tsRFC(e.FiredAt),
		"byDeviceId": db.UUIDString(e.ByDeviceID),
	}
	if e.Kind == "snooze" && e.SnoozeUntil.Valid {
		m["snoozeUntil"] = tsRFC(e.SnoozeUntil)
	}
	p, _ := json.Marshal(m)
	return ws.Envelope{Type: e.Kind, Payload: p}
}
