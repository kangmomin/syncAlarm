// Package config는 환경변수에서 런타임 설정을 로드한다.
// Railway는 모든 설정을 env로 주입하므로 파일 기반 설정은 두지 않는다.
package config

import (
	"log/slog"
	"os"
	"strconv"
	"strings"
)

type Config struct {
	Env             string // dev | prod
	Port            string // Railway가 PORT를 주입한다(수동 설정 금지)
	LogLevel        slog.Level
	DatabaseURL     string   // 비어 있으면 DB 없이 기동(/readyz 503)
	JWTSecret       string   // 자체 JWT 서명 키
	JWTTTLSec       int      // JWT 만료(초)
	GoogleClientIDs []string // 허용 OAuth client_id(콤마 구분)
}

func Load() *Config {
	return &Config{
		Env:             getenv("ENV", "dev"),
		Port:            getenv("PORT", "8080"),
		LogLevel:        parseLevel(getenv("LOG_LEVEL", "info")),
		DatabaseURL:     getenv("DATABASE_URL", ""),
		JWTSecret:       getenv("JWT_SECRET", "dev-insecure-secret-change-me"),
		JWTTTLSec:       getenvInt("JWT_TTL_SEC", 3600),
		GoogleClientIDs: splitCSV(getenv("GOOGLE_CLIENT_IDS", "")),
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

func getenvInt(key string, fallback int) int {
	if v := strings.TrimSpace(os.Getenv(key)); v != "" {
		if n, err := strconv.Atoi(v); err == nil {
			return n
		}
	}
	return fallback
}

func splitCSV(s string) []string {
	if s == "" {
		return nil
	}
	parts := strings.Split(s, ",")
	out := make([]string, 0, len(parts))
	for _, p := range parts {
		if t := strings.TrimSpace(p); t != "" {
			out = append(out, t)
		}
	}
	return out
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
