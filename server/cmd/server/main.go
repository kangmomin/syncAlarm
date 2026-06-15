package main

import (
	"context"
	"errors"
	"log/slog"
	"net/http"
	"os"
	"os/signal"
	"syscall"
	"time"

	"github.com/jackc/pgx/v5/pgxpool"

	"syncalarm/internal/auth"
	"syncalarm/internal/config"
	"syncalarm/internal/db"
	"syncalarm/internal/httpapi"
	"syncalarm/internal/push"
	"syncalarm/internal/service"
	"syncalarm/internal/ws"
)

func main() {
	cfg := config.Load()

	logger := slog.New(slog.NewJSONHandler(os.Stdout, &slog.HandlerOptions{Level: cfg.LogLevel}))
	slog.SetDefault(logger)

	if err := cfg.Validate(); err != nil {
		slog.Error("invalid configuration", "err", err)
		os.Exit(1)
	}

	// Railway는 재배포 시 SIGTERM을 보낸다. 진행 중 요청을 정리한 뒤 종료하기 위해
	// 시그널 컨텍스트로 graceful shutdown을 건다(이후 WebSocket 허브 종료도 여기에 연결).
	ctx, stop := signal.NotifyContext(context.Background(), syscall.SIGINT, syscall.SIGTERM)
	defer stop()

	// DB는 선택적으로 연결한다. DATABASE_URL이 없으면 서버는 뜨되 /v1은 503,
	// /readyz도 503을 반환한다(헬스체크/로컬 기동 검증을 DB 없이도 가능하게).
	var pool *pgxpool.Pool
	if cfg.DatabaseURL != "" {
		// 마이그레이션에 데드라인을 두어 DB가 느리거나 unreachable일 때
		// 부팅이 무기한 블로킹되지 않고 SIGTERM/타임아웃에 응답하게 한다.
		migrateCtx, cancel := context.WithTimeout(ctx, 60*time.Second)
		err := db.RunMigrations(migrateCtx, cfg.DatabaseURL)
		cancel()
		if err != nil {
			slog.Error("migration failed", "err", err)
			os.Exit(1)
		}
		p, err := db.NewPool(ctx, cfg.DatabaseURL)
		if err != nil {
			slog.Error("database connect failed", "err", err)
			os.Exit(1)
		}
		pool = p
		defer pool.Close()
		slog.Info("database connected, migrations applied")
	} else {
		slog.Warn("DATABASE_URL not set; running without database (/v1 and /readyz will report 503)")
	}

	jwtMgr := auth.NewJWTManager(cfg.JWTSecret, cfg.JWTTTLSec)

	// WebSocket 허브를 시작한다. ctx 취소(SIGTERM) 시 모든 연결을 닫는다.
	hub := ws.NewHub()
	go hub.Run(ctx)

	var authSvc *service.AuthService
	var deviceSvc *service.DeviceService
	var alarmSvc *service.AlarmService
	var eventSvc *service.EventService
	if pool != nil {
		verifier := auth.NewGoogleVerifier(cfg.GoogleClientIDs)
		authSvc = service.NewAuthService(pool, verifier, jwtMgr)
		deviceSvc = service.NewDeviceService(pool)
		alarmSvc = service.NewAlarmService(pool, hub)

		var sender push.Sender = push.NoopSender{}
		if cfg.FCMCredentialsJSON != "" {
			fcm, ferr := push.NewFCMSender(ctx, cfg.FCMCredentialsJSON)
			if ferr != nil {
				slog.Error("fcm init failed", "err", ferr)
				os.Exit(1)
			}
			sender = fcm
			slog.Info("FCM sender initialized")
		} else {
			slog.Warn("FCM_CREDENTIALS_JSON not set; using noop push sender")
		}
		eventSvc = service.NewEventService(pool, hub, sender)

		// 연결/해제에 따라 devices.online 갱신(허브 고루틴을 막지 않게 비동기).
		hub.SetCallbacks(
			func(_, deviceID string) { go deviceSvc.SetOnline(context.Background(), deviceID, true) },
			func(_, deviceID string) { go deviceSvc.SetOnline(context.Background(), deviceID, false) },
		)
	}

	handler := httpapi.NewRouter(httpapi.Deps{
		Pool:   pool,
		JWT:    jwtMgr,
		Auth:   authSvc,
		Device: deviceSvc,
		Alarm:  alarmSvc,
		Hub:    hub,
		Event:  eventSvc,
		Logger: logger,
	})

	srv := &http.Server{
		Addr:              cfg.ListenAddr(),
		Handler:           handler,
		ReadHeaderTimeout: 10 * time.Second,
		ReadTimeout:       15 * time.Second,
		WriteTimeout:      30 * time.Second,
		IdleTimeout:       120 * time.Second,
		// 주의: 6단계 WebSocket 추가 시 WriteTimeout이 장기 연결을 끊으므로
		// WS 라우트는 별도 서버로 분리하거나 http.ResponseController로 데드라인을 재설정한다.
	}

	go func() {
		slog.Info("server starting", "addr", srv.Addr, "env", cfg.Env)
		if err := srv.ListenAndServe(); err != nil && !errors.Is(err, http.ErrServerClosed) {
			slog.Error("listen failed", "err", err)
			stop()
		}
	}()

	<-ctx.Done()
	slog.Info("shutdown signal received")

	shutdownCtx, cancel := context.WithTimeout(context.Background(), 15*time.Second)
	defer cancel()
	if err := srv.Shutdown(shutdownCtx); err != nil {
		slog.Error("graceful shutdown failed", "err", err)
		os.Exit(1)
	}
	slog.Info("server stopped cleanly")
}
