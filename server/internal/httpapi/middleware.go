package httpapi

import (
	"net/http"

	"syncalarm/internal/auth"
	"syncalarm/internal/service"
)

// authMiddleware는 JWT를 검증하고, 토큰이 가리키는 기기가 여전히 페어링되어 있는지
// 확인한 뒤 Claims를 컨텍스트에 주입한다. 에러는 API 전역과 동일한 JSON 형식으로 반환한다.
// (auth 패키지는 httpapi를 import할 수 없어 미들웨어를 이쪽에 둔다.)
type authMiddleware struct {
	jwt     *auth.JWTManager
	devices *service.DeviceService
}

func (m *authMiddleware) handler(next http.Handler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		tok := auth.TokenFromRequest(r)
		if tok == "" {
			writeError(w, http.StatusUnauthorized, "missing bearer token")
			return
		}
		claims, err := m.jwt.Parse(tok)
		if err != nil {
			writeError(w, http.StatusUnauthorized, "invalid token")
			return
		}
		// 기기 연결 해제/교체(F1.5/F1.6) 후 남은 토큰을 거부한다(서버측 무효화).
		ok, err := m.devices.Exists(r.Context(), claims.UserID, claims.DeviceID)
		if err != nil {
			writeServiceError(w, err)
			return
		}
		if !ok {
			writeError(w, http.StatusUnauthorized, "device no longer paired")
			return
		}
		next.ServeHTTP(w, r.WithContext(auth.ContextWithClaims(r.Context(), claims)))
	})
}
