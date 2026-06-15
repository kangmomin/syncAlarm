package service

import (
	"context"
	"fmt"
	"time"

	"github.com/jackc/pgx/v5/pgxpool"

	"syncalarm/internal/auth"
	"syncalarm/internal/db"
	"syncalarm/internal/db/sqlc"
)

type AuthService struct {
	q        *sqlc.Queries
	verifier *auth.GoogleVerifier
	jwt      *auth.JWTManager
}

func NewAuthService(pool *pgxpool.Pool, verifier *auth.GoogleVerifier, jwtMgr *auth.JWTManager) *AuthService {
	return &AuthService{q: sqlc.New(pool), verifier: verifier, jwt: jwtMgr}
}

type LoginInput struct {
	IDToken    string
	DeviceType string
	DeviceName string
	FCMToken   *string
}

type LoginResult struct {
	Token     string
	ExpiresAt time.Time
	User      sqlc.User
	Device    sqlc.Device
}

// LoginWithGoogle은 Google ID 토큰을 검증해 사용자/기기를 upsert하고 자체 JWT를 발급한다.
func (s *AuthService) LoginWithGoogle(ctx context.Context, in LoginInput) (*LoginResult, error) {
	if in.DeviceType != "android" && in.DeviceType != "windows" {
		return nil, fmt.Errorf("%w: deviceType must be 'android' or 'windows'", ErrInvalidInput)
	}

	identity, err := s.verifier.Verify(ctx, in.IDToken)
	if err != nil {
		return nil, fmt.Errorf("%w: %v", ErrUnauthenticated, err)
	}
	// 미검증 이메일은 신뢰 식별 정보로 저장하지 않는다(Google 권고).
	if !identity.EmailVerified {
		return nil, fmt.Errorf("%w: email not verified", ErrUnauthenticated)
	}

	user, err := s.q.UpsertUser(ctx, sqlc.UpsertUserParams{
		GoogleSub: identity.Sub,
		Email:     identity.Email,
	})
	if err != nil {
		return nil, fmt.Errorf("upsert user: %w", err)
	}

	device, err := s.q.UpsertDevice(ctx, sqlc.UpsertDeviceParams{
		UserID:   user.ID,
		Type:     in.DeviceType,
		Name:     in.DeviceName,
		FcmToken: in.FCMToken,
	})
	if err != nil {
		return nil, fmt.Errorf("upsert device: %w", err)
	}

	token, exp, err := s.jwt.Issue(db.UUIDString(user.ID), db.UUIDString(device.ID))
	if err != nil {
		return nil, fmt.Errorf("issue jwt: %w", err)
	}
	return &LoginResult{Token: token, ExpiresAt: exp, User: user, Device: device}, nil
}
