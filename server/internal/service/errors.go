// Package service는 유스케이스(인증·기기·알람·이벤트)를 구현한다.
package service

import "errors"

// 서비스 계층 공통 센티넬 에러. httpapi가 이를 HTTP 상태로 매핑한다.
var (
	ErrUnauthenticated = errors.New("unauthenticated")
	ErrInvalidInput    = errors.New("invalid input")
	ErrNotFound        = errors.New("not found")
	ErrConflict        = errors.New("conflict")
)
