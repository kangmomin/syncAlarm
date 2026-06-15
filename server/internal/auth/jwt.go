// Package auth는 Google ID 토큰 검증과 자체 JWT 발급/검증을 담당한다.
package auth

import (
	"fmt"
	"time"

	"github.com/golang-jwt/jwt/v5"
)

// Claims는 자체 발급 JWT의 페이로드다. userID/deviceID로 요청 주체를 식별한다.
type Claims struct {
	UserID   string `json:"uid"`
	DeviceID string `json:"did"`
	jwt.RegisteredClaims
}

type JWTManager struct {
	secret []byte
	ttl    time.Duration
}

func NewJWTManager(secret string, ttlSec int) *JWTManager {
	return &JWTManager{secret: []byte(secret), ttl: time.Duration(ttlSec) * time.Second}
}

// Issue는 사용자/기기에 대한 서명된 JWT와 만료 시각을 발급한다.
func (m *JWTManager) Issue(userID, deviceID string) (string, time.Time, error) {
	now := time.Now()
	exp := now.Add(m.ttl)
	claims := Claims{
		UserID:   userID,
		DeviceID: deviceID,
		RegisteredClaims: jwt.RegisteredClaims{
			Issuer:    "syncalarm",
			Subject:   userID,
			IssuedAt:  jwt.NewNumericDate(now),
			ExpiresAt: jwt.NewNumericDate(exp),
		},
	}
	tok := jwt.NewWithClaims(jwt.SigningMethodHS256, claims)
	signed, err := tok.SignedString(m.secret)
	if err != nil {
		return "", time.Time{}, fmt.Errorf("sign jwt: %w", err)
	}
	return signed, exp, nil
}

// Parse는 JWT를 검증하고 Claims를 반환한다(서명 알고리즘·만료 검증 포함).
func (m *JWTManager) Parse(tokenStr string) (*Claims, error) {
	claims := &Claims{}
	_, err := jwt.ParseWithClaims(tokenStr, claims, func(t *jwt.Token) (any, error) {
		if _, ok := t.Method.(*jwt.SigningMethodHMAC); !ok {
			return nil, fmt.Errorf("unexpected signing method: %v", t.Header["alg"])
		}
		return m.secret, nil
	},
		jwt.WithValidMethods([]string{"HS256"}), // alg confusion 방지(선언적)
		jwt.WithIssuer("syncalarm"),             // 다른 용도로 같은 시크릿을 쓴 토큰 거부
		jwt.WithExpirationRequired(),            // exp 누락 토큰 거부
	)
	if err != nil {
		return nil, err
	}
	return claims, nil
}
