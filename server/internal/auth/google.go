package auth

import (
	"context"
	"errors"
	"fmt"
	"time"

	"google.golang.org/api/idtoken"
)

type GoogleVerifier struct {
	clientIDs []string
}

func NewGoogleVerifier(clientIDs []string) *GoogleVerifier {
	return &GoogleVerifier{clientIDs: clientIDs}
}

type GoogleIdentity struct {
	Sub           string
	Email         string
	EmailVerified bool
}

// Verify는 Google ID 토큰의 서명·만료·audience를 검증한다.
// 모바일·데스크톱이 서로 다른 OAuth client_id를 쓰므로, 등록된 client_id 중
// 하나라도 audience와 일치하면 통과시킨다.
func (v *GoogleVerifier) Verify(ctx context.Context, idToken string) (*GoogleIdentity, error) {
	if len(v.clientIDs) == 0 {
		return nil, errors.New("no google client ids configured")
	}
	// idtoken.Validate는 JWKS를 가져오는 외부 HTTPS I/O를 할 수 있다.
	// 요청 컨텍스트와 별개로 상한을 두어 핸들러 고루틴이 무기한 블로킹되지 않게 한다.
	ctx, cancel := context.WithTimeout(ctx, 5*time.Second)
	defer cancel()

	var lastErr error
	for _, aud := range v.clientIDs {
		payload, err := idtoken.Validate(ctx, idToken, aud)
		if err != nil {
			lastErr = err
			continue
		}
		id := &GoogleIdentity{Sub: payload.Subject}
		if e, ok := payload.Claims["email"].(string); ok {
			id.Email = e
		}
		if ev, ok := payload.Claims["email_verified"].(bool); ok {
			id.EmailVerified = ev
		}
		return id, nil
	}
	return nil, fmt.Errorf("invalid google id token: %w", lastErr)
}
