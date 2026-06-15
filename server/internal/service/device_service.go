package service

import (
	"context"
	"errors"
	"fmt"

	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgxpool"

	"syncalarm/internal/db"
	"syncalarm/internal/db/sqlc"
)

type DeviceService struct {
	q *sqlc.Queries
}

func NewDeviceService(pool *pgxpool.Pool) *DeviceService {
	return &DeviceService{q: sqlc.New(pool)}
}

// Exists는 기기가 해당 사용자 소유로 존재하는지 확인한다.
// 기기 연결 해제/교체(F1.5/F1.6) 후 남은 JWT를 인증 미들웨어에서 거부하기 위함이다.
func (s *DeviceService) Exists(ctx context.Context, userID, deviceID string) (bool, error) {
	uid, err := db.ParseUUID(userID)
	if err != nil {
		return false, nil
	}
	did, err := db.ParseUUID(deviceID)
	if err != nil {
		return false, nil
	}
	if _, err := s.q.GetDevice(ctx, sqlc.GetDeviceParams{ID: did, UserID: uid}); err != nil {
		if errors.Is(err, pgx.ErrNoRows) {
			return false, nil
		}
		return false, fmt.Errorf("get device: %w", err)
	}
	return true, nil
}

func (s *DeviceService) List(ctx context.Context, userID string) ([]sqlc.Device, error) {
	uid, err := db.ParseUUID(userID)
	if err != nil {
		return nil, fmt.Errorf("%w: bad user id", ErrInvalidInput)
	}
	devices, err := s.q.ListDevicesByUser(ctx, uid)
	if err != nil {
		return nil, fmt.Errorf("list devices: %w", err)
	}
	return devices, nil
}

type UpdateDeviceInput struct {
	Name     *string
	FCMToken *string
}

func (s *DeviceService) Update(ctx context.Context, userID, deviceID string, in UpdateDeviceInput) (sqlc.Device, error) {
	uid, err := db.ParseUUID(userID)
	if err != nil {
		return sqlc.Device{}, fmt.Errorf("%w: bad user id", ErrInvalidInput)
	}
	did, err := db.ParseUUID(deviceID)
	if err != nil {
		return sqlc.Device{}, fmt.Errorf("%w: bad device id", ErrInvalidInput)
	}
	d, err := s.q.UpdateDevice(ctx, sqlc.UpdateDeviceParams{
		Name:     in.Name,
		FcmToken: in.FCMToken,
		ID:       did,
		UserID:   uid,
	})
	if errors.Is(err, pgx.ErrNoRows) {
		return sqlc.Device{}, ErrNotFound
	}
	if err != nil {
		return sqlc.Device{}, fmt.Errorf("update device: %w", err)
	}
	return d, nil
}

// SetOnline은 WebSocket 연결/해제에 따라 기기의 online 상태를 갱신한다(best-effort).
func (s *DeviceService) SetOnline(ctx context.Context, deviceID string, online bool) {
	did, err := db.ParseUUID(deviceID)
	if err != nil {
		return
	}
	_ = s.q.SetDeviceOnline(ctx, sqlc.SetDeviceOnlineParams{ID: did, Online: online})
}

// Delete는 멱등하다(없는 기기여도 에러 없음). 본인 소유 기기만 삭제된다.
func (s *DeviceService) Delete(ctx context.Context, userID, deviceID string) error {
	uid, err := db.ParseUUID(userID)
	if err != nil {
		return fmt.Errorf("%w: bad user id", ErrInvalidInput)
	}
	did, err := db.ParseUUID(deviceID)
	if err != nil {
		return fmt.Errorf("%w: bad device id", ErrInvalidInput)
	}
	if err := s.q.DeleteDevice(ctx, sqlc.DeleteDeviceParams{ID: did, UserID: uid}); err != nil {
		return fmt.Errorf("delete device: %w", err)
	}
	return nil
}
