package httpapi

import (
	"net/http"

	"github.com/go-chi/chi/v5"

	"syncalarm/internal/auth"
	"syncalarm/internal/service"
	"syncalarm/internal/ws"
)

type deviceHandler struct {
	svc *service.DeviceService
	hub *ws.Hub
}

func (h *deviceHandler) list(w http.ResponseWriter, r *http.Request) {
	claims, _ := auth.ClaimsFrom(r.Context())
	devices, err := h.svc.List(r.Context(), claims.UserID)
	if err != nil {
		writeServiceError(w, err)
		return
	}
	out := make([]deviceDTO, 0, len(devices))
	for _, d := range devices {
		dto := deviceToDTO(d)
		dto.Online = h.hub.IsOnline(claims.UserID, dto.ID) // 라이브 WS 멤버십이 진실
		out = append(out, dto)
	}
	writeJSON(w, http.StatusOK, map[string]any{"devices": out})
}

func (h *deviceHandler) update(w http.ResponseWriter, r *http.Request) {
	claims, _ := auth.ClaimsFrom(r.Context())
	id := chi.URLParam(r, "id")
	var req struct {
		Name     *string `json:"name"`
		FCMToken *string `json:"fcmToken"`
	}
	if !decodeJSON(w, r, &req) {
		return
	}
	d, err := h.svc.Update(r.Context(), claims.UserID, id, service.UpdateDeviceInput{
		Name:     req.Name,
		FCMToken: req.FCMToken,
	})
	if err != nil {
		writeServiceError(w, err)
		return
	}
	writeJSON(w, http.StatusOK, deviceToDTO(d))
}

func (h *deviceHandler) delete(w http.ResponseWriter, r *http.Request) {
	claims, _ := auth.ClaimsFrom(r.Context())
	id := chi.URLParam(r, "id")
	if err := h.svc.Delete(r.Context(), claims.UserID, id); err != nil {
		writeServiceError(w, err)
		return
	}
	w.WriteHeader(http.StatusNoContent)
}
