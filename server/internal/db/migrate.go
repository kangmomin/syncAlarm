package db

import (
	"database/sql"
	"fmt"

	_ "github.com/jackc/pgx/v5/stdlib" // database/sql 드라이버 등록(goose용)
	"github.com/pressly/goose/v3"

	"syncalarm/migrations"
)

// RunMigrations는 부팅 시 임베드된 마이그레이션을 적용한다.
// 마이그레이션 SQL을 바이너리에 내장(goose embed)하여 단일 바이너리 배포를 유지하고,
// Railway 재배포마다 최신 스키마를 자동 보장한다. goose는 database/sql을 요구하므로
// pgx의 stdlib 어댑터로 일회성 *sql.DB를 열어 사용한다(앱 쿼리는 pgxpool 사용).
func RunMigrations(url string) error {
	d, err := sql.Open("pgx", url)
	if err != nil {
		return fmt.Errorf("open db for migration: %w", err)
	}
	defer d.Close()

	goose.SetBaseFS(migrations.FS)
	if err := goose.SetDialect("postgres"); err != nil {
		return fmt.Errorf("set goose dialect: %w", err)
	}
	if err := goose.Up(d, "."); err != nil {
		return fmt.Errorf("goose up: %w", err)
	}
	return nil
}
