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

func (s *DeviceService) List(ctx context.Context, userID string) ([]sqlc.Device, error) {
	uid, err := db.ParseUUID(userID)
	if err != nil {
		return nil, fmt.Errorf("%w: bad user id", ErrInvalidInput)
	}
	return s.q.ListDevicesByUser(ctx, uid)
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
	return s.q.DeleteDevice(ctx, sqlc.DeleteDeviceParams{ID: did, UserID: uid})
}
