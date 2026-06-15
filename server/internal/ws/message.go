// Package ws는 WebSocket 연결 허브와 실시간 fan-out을 담당한다.
// 도메인을 모르고 Envelope만 다룬다(서비스 계층이 도메인↔Envelope 변환).
package ws

import (
	"encoding/json"
	"time"
)

// Envelope는 WebSocket 양방향 메시지 봉투다.
type Envelope struct {
	Type    string          `json:"type"`
	TS      string          `json:"ts,omitempty"`
	Payload json.RawMessage `json:"payload,omitempty"`
}

func nowRFC3339() string {
	return time.Now().UTC().Format(time.RFC3339)
}

func helloEnvelope(deviceID string) Envelope {
	payload, _ := json.Marshal(map[string]string{
		"deviceId":   deviceID,
		"serverTime": nowRFC3339(), // 클라 clock skew 보정 참고용
	})
	return Envelope{Type: "hello", TS: nowRFC3339(), Payload: payload}
}
