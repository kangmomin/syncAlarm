package httpapi

import (
	"log/slog"
	"net/http"

	"github.com/go-chi/chi/v5"
	"github.com/go-chi/chi/v5/middleware"
	"github.com/jackc/pgx/v5/pgxpool"

	"syncalarm/internal/auth"
	"syncalarm/internal/service"
	"syncalarm/internal/ws"
)

// Deps는 라우터가 핸들러를 구성하는 데 필요한 의존성이다.
type Deps struct {
	Pool   *pgxpool.Pool
	JWT    *auth.JWTManager
	Auth   *service.AuthService
	Device *service.DeviceService
	Alarm  *service.AlarmService
	Hub    *ws.Hub
	Event  *service.EventService
	Logger *slog.Logger
}

func NewRouter(d Deps) http.Handler {
	r := chi.NewRouter()
	r.Use(middleware.RequestID)
	r.Use(middleware.RealIP)
	r.Use(middleware.Recoverer)
	r.Use(RequestLogger(d.Logger))

	// 라우팅 에러도 API 전역과 동일한 JSON 형식으로 응답한다.
	r.NotFound(func(w http.ResponseWriter, _ *http.Request) {
		writeError(w, http.StatusNotFound, "not found")
	})
	r.MethodNotAllowed(func(w http.ResponseWriter, _ *http.Request) {
		writeError(w, http.StatusMethodNotAllowed, "method not allowed")
	})

	r.Get("/healthz", Healthz)
	r.Get("/readyz", Readyz(d.Pool))

	r.Route("/v1", func(r chi.Router) {
		// DB가 없으면(개발 모드) /v1 전체를 503으로 처리한다.
		if d.Auth == nil {
			r.HandleFunc("/*", func(w http.ResponseWriter, _ *http.Request) {
				writeError(w, http.StatusServiceUnavailable, "database not configured")
			})
			return
		}

		ah := &authHandler{svc: d.Auth}
		r.Post("/auth/google", ah.googleLogin)

		// WebSocket은 자체 인증(헤더 또는 ?token=)을 하므로 JWT 미들웨어 밖에 둔다.
		wh := &wsHandler{jwt: d.JWT, devices: d.Device, hub: d.Hub, handler: d.Event}
		r.Get("/ws", wh.serve)

		// 보호 라우트(JWT + 기기 페어링 검증)
		am := &authMiddleware{jwt: d.JWT, devices: d.Device}
		r.Group(func(r chi.Router) {
			r.Use(am.handler)

			dh := &deviceHandler{svc: d.Device, hub: d.Hub}
			r.Get("/devices", dh.list)
			r.Patch("/devices/{id}", dh.update)
			r.Delete("/devices/{id}", dh.delete)

			alh := &alarmHandler{svc: d.Alarm}
			r.Get("/alarms", alh.list)
			r.Post("/alarms", alh.create)
			r.Get("/alarms/{id}", alh.get)
			r.Put("/alarms/{id}", alh.update)
			r.Delete("/alarms/{id}", alh.delete)

			eh := &eventHandler{svc: d.Event}
			r.Post("/alarms/{id}/dismiss", eh.dismiss)
			r.Get("/alarms/{id}/state", eh.state)
		})
	})

	return r
}
