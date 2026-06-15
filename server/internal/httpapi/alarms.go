package httpapi

import (
	"encoding/json"
	"errors"
	"net/http"
	"time"

	"github.com/go-chi/chi/v5"

	"syncalarm/internal/auth"
	"syncalarm/internal/db/sqlc"
	"syncalarm/internal/service"
)

type alarmHandler struct {
	svc *service.AlarmService
}

type alarmWriteRequest struct {
	TimeOfDay      string          `json:"timeOfDay"`
	RepeatDays     []int16         `json:"repeatDays"`
	Label          string          `json:"label"`
	Enabled        bool            `json:"enabled"`
	Missions       json.RawMessage `json:"missions"`
	Location       json.RawMessage `json:"location"`
	Sound          json.RawMessage `json:"sound"`
	Snooze         json.RawMessage `json:"snooze"`
	MaxDurationMin int32           `json:"maxDurationMin"`
	UpdatedAt      string          `json:"updatedAt"` // 수정 시 LWW 기준(RFC3339)
}

func (req alarmWriteRequest) toInput() service.AlarmInput {
	return service.AlarmInput{
		TimeOfDay:      req.TimeOfDay,
		RepeatDays:     req.RepeatDays,
		Label:          req.Label,
		Enabled:        req.Enabled,
		Missions:       req.Missions,
		Location:       req.Location,
		Sound:          req.Sound,
		Snooze:         req.Snooze,
		MaxDurationMin: req.MaxDurationMin,
	}
}

func (h *alarmHandler) create(w http.ResponseWriter, r *http.Request) {
	claims, _ := auth.ClaimsFrom(r.Context())
	var req alarmWriteRequest
	if !decodeJSON(w, r, &req) {
		return
	}
	a, err := h.svc.Create(r.Context(), claims.UserID, claims.DeviceID, req.toInput())
	if err != nil {
		writeServiceError(w, err)
		return
	}
	writeJSON(w, http.StatusCreated, alarmToDTO(a))
}

func (h *alarmHandler) get(w http.ResponseWriter, r *http.Request) {
	claims, _ := auth.ClaimsFrom(r.Context())
	a, err := h.svc.Get(r.Context(), claims.UserID, chi.URLParam(r, "id"))
	if err != nil {
		writeServiceError(w, err)
		return
	}
	writeJSON(w, http.StatusOK, alarmToDTO(a))
}

func (h *alarmHandler) list(w http.ResponseWriter, r *http.Request) {
	claims, _ := auth.ClaimsFrom(r.Context())
	var (
		alarms []sqlc.Alarm
		err    error
	)
	if sinceStr := r.URL.Query().Get("since"); sinceStr != "" {
		since, perr := time.Parse(time.RFC3339, sinceStr)
		if perr != nil {
			writeError(w, http.StatusBadRequest, "since must be RFC3339")
			return
		}
		alarms, err = h.svc.ListSince(r.Context(), claims.UserID, since)
	} else {
		alarms, err = h.svc.List(r.Context(), claims.UserID)
	}
	if err != nil {
		writeServiceError(w, err)
		return
	}
	out := make([]alarmDTO, 0, len(alarms))
	for _, a := range alarms {
		out = append(out, alarmToDTO(a))
	}
	writeJSON(w, http.StatusOK, map[string]any{"alarms": out})
}

func (h *alarmHandler) update(w http.ResponseWriter, r *http.Request) {
	claims, _ := auth.ClaimsFrom(r.Context())
	var req alarmWriteRequest
	if !decodeJSON(w, r, &req) {
		return
	}
	if req.UpdatedAt == "" {
		writeError(w, http.StatusBadRequest, "updatedAt is required for update (LWW)")
		return
	}
	expected, perr := time.Parse(time.RFC3339, req.UpdatedAt)
	if perr != nil {
		writeError(w, http.StatusBadRequest, "updatedAt must be RFC3339")
		return
	}
	a, err := h.svc.Update(r.Context(), claims.UserID, claims.DeviceID, chi.URLParam(r, "id"), req.toInput(), expected)
	if errors.Is(err, service.ErrConflict) {
		// LWW 충돌: 서버 최신본을 409로 돌려줘 클라가 채택하게 한다.
		writeJSON(w, http.StatusConflict, alarmToDTO(a))
		return
	}
	if err != nil {
		writeServiceError(w, err)
		return
	}
	writeJSON(w, http.StatusOK, alarmToDTO(a))
}

func (h *alarmHandler) delete(w http.ResponseWriter, r *http.Request) {
	claims, _ := auth.ClaimsFrom(r.Context())
	if err := h.svc.Delete(r.Context(), claims.UserID, claims.DeviceID, chi.URLParam(r, "id")); err != nil {
		writeServiceError(w, err)
		return
	}
	w.WriteHeader(http.StatusNoContent)
}
