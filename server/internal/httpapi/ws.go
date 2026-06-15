package httpapi

import (
	"net/http"

	"github.com/coder/websocket"

	"syncalarm/internal/auth"
	"syncalarm/internal/service"
	"syncalarm/internal/ws"
)

type wsHandler struct {
	jwt     *auth.JWTManager
	devices *service.DeviceService
	hub     *ws.Hub
	handler ws.MessageHandler
}

func (h *wsHandler) serve(w http.ResponseWriter, r *http.Request) {
	// WebSocket은 헤더(우선) 또는 ?token= 쿼리로 인증한다.
	tok := auth.TokenFromRequest(r)
	if tok == "" {
		writeError(w, http.StatusUnauthorized, "missing token")
		return
	}
	claims, err := h.jwt.Parse(tok)
	if err != nil {
		writeError(w, http.StatusUnauthorized, "invalid token")
		return
	}
	ok, err := h.devices.Exists(r.Context(), claims.UserID, claims.DeviceID)
	if err != nil {
		writeServiceError(w, err)
		return
	}
	if !ok {
		writeError(w, http.StatusUnauthorized, "device no longer paired")
		return
	}

	conn, err := websocket.Accept(w, r, &websocket.AcceptOptions{
		InsecureSkipVerify: true, // 네이티브 클라(브라우저 아님) → Origin 검사 불필요
	})
	if err != nil {
		return
	}
	// readPump가 이 고루틴에서 돌며 연결 수명을 유지한다(반환 시 정리).
	h.hub.Connect(r.Context(), conn, claims.UserID, claims.DeviceID, h.handler)
}
