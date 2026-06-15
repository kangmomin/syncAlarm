package httpapi

import (
	"net/http"
	"time"

	"syncalarm/internal/db"
	"syncalarm/internal/service"
)

type authHandler struct {
	svc *service.AuthService
}

type googleLoginRequest struct {
	IDToken    string  `json:"idToken"`
	DeviceType string  `json:"deviceType"`
	DeviceName string  `json:"deviceName"`
	FCMToken   *string `json:"fcmToken"`
}

func (h *authHandler) googleLogin(w http.ResponseWriter, r *http.Request) {
	var req googleLoginRequest
	if !decodeJSON(w, r, &req) {
		return
	}
	if req.IDToken == "" {
		writeError(w, http.StatusBadRequest, "idToken is required")
		return
	}

	res, err := h.svc.LoginWithGoogle(r.Context(), service.LoginInput{
		IDToken:    req.IDToken,
		DeviceType: req.DeviceType,
		DeviceName: req.DeviceName,
		FCMToken:   req.FCMToken,
	})
	if err != nil {
		writeServiceError(w, err)
		return
	}

	writeJSON(w, http.StatusOK, map[string]any{
		"token":        res.Token,
		"expiresInSec": int(time.Until(res.ExpiresAt).Seconds()),
		"user": map[string]any{
			"id":    db.UUIDString(res.User.ID),
			"email": res.User.Email,
		},
		"device": deviceToDTO(res.Device),
	})
}
