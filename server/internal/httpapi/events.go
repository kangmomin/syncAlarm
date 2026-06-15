package httpapi

import (
	"net/http"

	"github.com/go-chi/chi/v5"

	"syncalarm/internal/auth"
	"syncalarm/internal/service"
)

type eventHandler struct {
	svc *service.EventService
}

// dismiss는 WebSocket이 끊긴 기기를 위한 해제 백업 경로다(멱등, WS와 동일 로직).
func (h *eventHandler) dismiss(w http.ResponseWriter, r *http.Request) {
	claims, _ := auth.ClaimsFrom(r.Context())
	var req struct {
		FiredAt string `json:"firedAt"`
	}
	if !decodeJSON(w, r, &req) {
		return
	}
	if req.FiredAt == "" {
		writeError(w, http.StatusBadRequest, "firedAt is required")
		return
	}
	if err := h.svc.Dismiss(r.Context(), claims.UserID, claims.DeviceID, chi.URLParam(r, "id"), req.FiredAt); err != nil {
		writeServiceError(w, err)
		return
	}
	w.WriteHeader(http.StatusNoContent)
}

// state는 회차 해제 상태를 조회한다(오프라인 복귀 동기화 폴백, F5.3).
func (h *eventHandler) state(w http.ResponseWriter, r *http.Request) {
	claims, _ := auth.ClaimsFrom(r.Context())
	firedAt := r.URL.Query().Get("firedAt")
	if firedAt == "" {
		writeError(w, http.StatusBadRequest, "firedAt query param is required")
		return
	}
	st, err := h.svc.DismissState(r.Context(), claims.UserID, chi.URLParam(r, "id"), firedAt)
	if err != nil {
		writeServiceError(w, err)
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{
		"alarmId":     st.AlarmID,
		"firedAt":     st.FiredAt,
		"dismissed":   st.Dismissed,
		"dismissedAt": st.DismissedAt,
	})
}
