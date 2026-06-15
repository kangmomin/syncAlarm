// Package config는 환경변수에서 런타임 설정을 로드한다.
// Railway는 모든 설정을 env로 주입하므로 파일 기반 설정은 두지 않는다.
package config

import (
	"log/slog"
	"os"
	"strings"
)

type Config struct {
	Env         string // dev | prod
	Port        string // Railway가 PORT를 주입한다(수동 설정 금지)
	LogLevel    slog.Level
	DatabaseURL string // 비어 있으면 DB 없이 기동(/readyz 503)
}

func Load() *Config {
	return &Config{
		Env:         getenv("ENV", "dev"),
		Port:        getenv("PORT", "8080"),
		LogLevel:    parseLevel(getenv("LOG_LEVEL", "info")),
		DatabaseURL: getenv("DATABASE_URL", ""),
	}
}

// ListenAddr는 항상 0.0.0.0에 바인딩한다.
// Railway 컨테이너는 외부에서 접근하므로 localhost 바인딩은 헬스체크 실패를 유발한다.
func (c *Config) ListenAddr() string {
	return "0.0.0.0:" + c.Port
}

func getenv(key, fallback string) string {
	if v := strings.TrimSpace(os.Getenv(key)); v != "" {
		return v
	}
	return fallback
}

func parseLevel(s string) slog.Level {
	switch strings.ToLower(s) {
	case "debug":
		return slog.LevelDebug
	case "warn":
		return slog.LevelWarn
	case "error":
		return slog.LevelError
	default:
		return slog.LevelInfo
	}
}
