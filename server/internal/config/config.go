// Package config는 환경변수에서 런타임 설정을 로드한다.
// Railway는 모든 설정을 env로 주입하므로 파일 기반 설정은 두지 않는다.
package config

import (
	"errors"
	"fmt"
	"log/slog"
	"os"
	"strconv"
	"strings"
)

// devJWTSecret은 ENV=dev에서만 허용되는 기본 시크릿이다.
// 비-dev 환경에서 이 값(또는 빈 값)으로 기동하면 Validate가 거부한다.
const devJWTSecret = "dev-insecure-secret-change-me"

type Config struct {
	Env             string // dev | prod
	Port            string // Railway가 PORT를 주입한다(수동 설정 금지)
	LogLevel        slog.Level
	DatabaseURL     string   // 비어 있으면 DB 없이 기동(/readyz 503)
	JWTSecret          string   // 자체 JWT 서명 키
	JWTTTLSec          int      // JWT 만료(초)
	GoogleClientIDs    []string // 허용 OAuth client_id(콤마 구분)
	FCMCredentialsJSON string   // FCM 서비스 계정 JSON(비어 있으면 noop)
}

func Load() *Config {
	return &Config{
		Env:             getenv("ENV", "dev"),
		Port:            getenv("PORT", "8080"),
		LogLevel:        parseLevel(getenv("LOG_LEVEL", "info")),
		DatabaseURL:     getenv("DATABASE_URL", ""),
		JWTSecret:       getenv("JWT_SECRET", devJWTSecret),
		JWTTTLSec:       getenvInt("JWT_TTL_SEC", 3600),
		GoogleClientIDs:    splitCSV(getenv("GOOGLE_CLIENT_IDS", "")),
		FCMCredentialsJSON: getenv("FCM_CREDENTIALS_JSON", ""),
	}
}

// Validate는 안전하지 않은 설정으로 기동하는 것을 막는다.
// HS256 JWT는 대칭키라 기본 시크릿이 노출되면 임의 사용자 토큰 위조가 가능하므로,
// 비-dev 환경에서는 강한 비기본 시크릿을 강제한다(인증 우회 방지).
func (c *Config) Validate() error {
	if c.Env != "dev" {
		if c.JWTSecret == "" || c.JWTSecret == devJWTSecret {
			return errors.New("JWT_SECRET must be set to a strong, non-default secret when ENV is not 'dev'")
		}
		if len(c.JWTSecret) < 32 {
			return fmt.Errorf("JWT_SECRET must be at least 32 bytes (got %d)", len(c.JWTSecret))
		}
	}
	return nil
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
