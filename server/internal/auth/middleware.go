package auth

import (
	"context"
	"net/http"
	"strings"
)

type ctxKey int

const claimsKey ctxKey = iota

// ContextWithClaims는 검증된 Claims를 컨텍스트에 주입한다(httpapi 인증 미들웨어용).
func ContextWithClaims(ctx context.Context, c *Claims) context.Context {
	return context.WithValue(ctx, claimsKey, c)
}

// ClaimsFrom은 컨텍스트에서 인증 클레임을 꺼낸다.
func ClaimsFrom(ctx context.Context) (*Claims, bool) {
	c, ok := ctx.Value(claimsKey).(*Claims)
	return c, ok
}

// BearerToken은 Authorization 헤더에서 Bearer 토큰을 추출한다.
func BearerToken(r *http.Request) string {
	h := r.Header.Get("Authorization")
	if h == "" {
		return ""
	}
	parts := strings.SplitN(h, " ", 2)
	if len(parts) == 2 && strings.EqualFold(parts[0], "Bearer") {
		return strings.TrimSpace(parts[1])
	}
	return ""
}

// TokenFromRequest는 헤더(우선) 또는 ?token= 쿼리에서 토큰을 추출한다.
// WebSocket처럼 헤더를 못 붙이는 환경의 폴백용이다(짧은 TTL + TLS 전제).
func TokenFromRequest(r *http.Request) string {
	if t := BearerToken(r); t != "" {
		return t
	}
	return r.URL.Query().Get("token")
}
