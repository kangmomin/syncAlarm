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
	"syncalarm/internal/service"
)

func main() {
	cfg := config.Load()

	logger := slog.New(slog.NewJSONHandler(os.Stdout, &slog.HandlerOptions{Level: cfg.LogLevel}))
	slog.SetDefault(logger)

	// Railway는 재배포 시 SIGTERM을 보낸다. 진행 중 요청을 정리한 뒤 종료하기 위해
	// 시그널 컨텍스트로 graceful shutdown을 건다(이후 WebSocket 허브 종료도 여기에 연결).
	ctx, stop := signal.NotifyContext(context.Background(), syscall.SIGINT, syscall.SIGTERM)
	defer stop()

	// DB는 선택적으로 연결한다. DATABASE_URL이 없으면 서버는 뜨되 /v1은 503,
	// /readyz도 503을 반환한다(헬스체크/로컬 기동 검증을 DB 없이도 가능하게).
	var pool *pgxpool.Pool
	if cfg.DatabaseURL != "" {
		if err := db.RunMigrations(cfg.DatabaseURL); err != nil {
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
	var authSvc *service.AuthService
	var deviceSvc *service.DeviceService
	if pool != nil {
		verifier := auth.NewGoogleVerifier(cfg.GoogleClientIDs)
		authSvc = service.NewAuthService(pool, verifier, jwtMgr)
		deviceSvc = service.NewDeviceService(pool)
	}

	handler := httpapi.NewRouter(httpapi.Deps{
		Pool:   pool,
		JWT:    jwtMgr,
		Auth:   authSvc,
		Device: deviceSvc,
		Logger: logger,
	})

	srv := &http.Server{
		Addr:              cfg.ListenAddr(),
		Handler:           handler,
		ReadHeaderTimeout: 10 * time.Second,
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
