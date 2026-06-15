package push

import (
	"context"
	"fmt"

	firebase "firebase.google.com/go/v4"
	"firebase.google.com/go/v4/messaging"
	"google.golang.org/api/option"
)

// FCMSender는 Firebase Admin SDK로 데이터 메시지를 전송한다.
type FCMSender struct {
	client *messaging.Client
}

func NewFCMSender(ctx context.Context, credentialsJSON string) (*FCMSender, error) {
	app, err := firebase.NewApp(ctx, nil, option.WithCredentialsJSON([]byte(credentialsJSON)))
	if err != nil {
		return nil, fmt.Errorf("firebase init: %w", err)
	}
	client, err := app.Messaging(ctx)
	if err != nil {
		return nil, fmt.Errorf("messaging client: %w", err)
	}
	return &FCMSender{client: client}, nil
}

func (s *FCMSender) SendDismiss(ctx context.Context, fcmToken, alarmID, firedAt string) error {
	// 데이터 메시지(high priority)로 보내 앱이 종료 상태여도 수신·처리하게 한다.
	_, err := s.client.Send(ctx, &messaging.Message{
		Token: fcmToken,
		Data: map[string]string{
			"type":    "dismiss",
			"alarmId": alarmID,
			"firedAt": firedAt,
		},
		Android: &messaging.AndroidConfig{Priority: "high"},
	})
	if err != nil {
		return fmt.Errorf("fcm send: %w", err)
	}
	return nil
}
