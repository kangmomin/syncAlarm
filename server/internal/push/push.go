// Package push는 앱이 완전 종료된(WebSocket 미연결) 기기를 깨우기 위한
// FCM 푸시 전송을 담당한다. 평소 전파는 WebSocket이 맡고, push는 폴백이다.
package push

import "context"

type Sender interface {
	// SendDismiss는 해제 이벤트를 대상 기기로 푸시한다(데이터 메시지).
	SendDismiss(ctx context.Context, fcmToken, alarmID, firedAt string) error
}
