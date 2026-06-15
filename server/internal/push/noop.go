package push

import (
	"context"
	"log/slog"
)

// NoopSender는 FCM 자격 증명이 없을 때 사용하는 스텁이다(로그만 남김).
type NoopSender struct{}

func (NoopSender) SendDismiss(_ context.Context, fcmToken, alarmID, firedAt string) error {
	slog.Info("would send FCM dismiss (noop)",
		"token", tokenPrefix(fcmToken), "alarm", alarmID, "firedAt", firedAt)
	return nil
}

func tokenPrefix(t string) string {
	if len(t) > 12 {
		return t[:12] + "..."
	}
	return t
}
