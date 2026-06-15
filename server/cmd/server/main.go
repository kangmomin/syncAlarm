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

	"github.com/go-chi/chi/v5"
	"github.com/go-chi/chi/v5/middleware"
	"github.com/jackc/pgx/v5/pgxpool"

	"syncalarm/internal/config"
	"syncalarm/internal/db"
	"syncalarm/internal/httpapi"
)

func main() {
	cfg := config.Load()

	logger := slog.New(slog.NewJSONHandler(os.Stdout, &slog.HandlerOptions{Level: cfg.LogLevel}))
	slog.SetDefault(logger)

	// Railway는 재배포 시 SIGTERM을 보낸다. 진행 중 요청을 정리한 뒤 종료하기 위해
	// 시그널 컨텍스트로 graceful shutdown을 건다(이후 WebSocket 허브 종료도 여기에 연결).
	ctx, stop := signal.NotifyContext(context.Background(), syscall.SIGINT, syscall.SIGTERM)
	defer stop()

	// DB는 선택적으로 연결한다. DATABASE_URL이 없으면 서버는 뜨되 /readyz가 503을 반환한다
	// (헬스체크/로컬 기동 검증을 DB 없이도 가능하게). 설정되면 부팅 시 마이그레이션을 적용한다.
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
		slog.Warn("DATABASE_URL not set; running without database (/readyz will report 503)")
	}

	r := chi.NewRouter()
	r.Use(middleware.RequestID)
	r.Use(middleware.RealIP)
	r.Use(middleware.Recoverer)
	r.Use(httpapi.RequestLogger(logger))

	r.Get("/healthz", httpapi.Healthz)
	r.Get("/readyz", httpapi.Readyz(pool))

	srv := &http.Server{
		Addr:              cfg.ListenAddr(),
		Handler:           r,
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
