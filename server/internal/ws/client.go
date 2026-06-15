package ws

import (
	"context"
	"sync"
	"time"

	"github.com/coder/websocket"
	"github.com/coder/websocket/wsjson"
)

// MessageHandler는 클라이언트가 보낸 메시지를 처리하고 응답 Envelope들을 반환한다.
type MessageHandler interface {
	Handle(ctx context.Context, userID, deviceID string, env Envelope) []Envelope
}

type Client struct {
	hub      *Hub
	conn     *websocket.Conn
	userID   string
	deviceID string
	send     chan Envelope
	done     chan struct{}
	once     sync.Once
}

// Connect는 새 연결을 등록하고 read/write 펌프를 시작한다.
// readPump는 호출 고루틴(HTTP 핸들러)에서 돌아 연결 수명을 유지한다.
func (h *Hub) Connect(ctx context.Context, conn *websocket.Conn, userID, deviceID string, handler MessageHandler) {
	c := &Client{
		hub:      h,
		conn:     conn,
		userID:   userID,
		deviceID: deviceID,
		send:     make(chan Envelope, sendBuffer),
		done:     make(chan struct{}),
	}
	// 허브가 종료 중이면(셧다운 윈도우) register 송신이 영구 블록되지 않게 이탈한다.
	select {
	case h.register <- c:
	case <-h.done:
		_ = conn.Close(websocket.StatusGoingAway, "server shutting down")
		return
	}
	c.trySend(helloEnvelope(deviceID))

	go c.writePump(ctx)
	c.readPump(ctx, handler)
}

// close는 한 번만 실행된다(once). send 채널은 닫지 않고 done 신호로 펌프를 종료시켜
// 다른 고루틴(fan-out/read)의 send가 닫힌 채널에 쓰는 panic을 방지한다.
func (c *Client) close(code websocket.StatusCode, reason string) {
	c.once.Do(func() {
		_ = c.conn.Close(code, reason)
		close(c.done)
	})
}

func (c *Client) trySend(env Envelope) {
	select {
	case c.send <- env:
	case <-c.done:
	default:
	}
}

func (c *Client) writePump(ctx context.Context) {
	for {
		select {
		case <-ctx.Done():
			return
		case <-c.done:
			return
		case env := <-c.send:
			writeCtx, cancel := context.WithTimeout(ctx, 10*time.Second)
			err := wsjson.Write(writeCtx, c.conn, env)
			cancel()
			if err != nil {
				c.close(websocket.StatusInternalError, "write failed")
				return
			}
		}
	}
}

func (c *Client) readPump(ctx context.Context, handler MessageHandler) {
	defer func() {
		select {
		case c.hub.unregister <- c:
		case <-ctx.Done():
		}
	}()
	for {
		// idle 타임아웃: 이 시간 내 메시지/ping이 없으면 죽은 연결로 보고 종료한다
		// (앱 강제 종료 등 TCP 미감지 상황에서 presence/online을 회수). 클라는 주기적으로 ping을 보낸다.
		readCtx, cancel := context.WithTimeout(ctx, 90*time.Second)
		var env Envelope
		err := wsjson.Read(readCtx, c.conn, &env)
		cancel()
		if err != nil {
			return
		}
		// 응답(에러/pong/resync)은 직접 요청에 대한 1:1 응답이라 유실하면 안 된다.
		// 버퍼가 차면 백프레셔로 블로킹한다(default 드롭 금지 — resync 부분 유실 방지).
		for _, resp := range handler.Handle(ctx, c.userID, c.deviceID, env) {
			select {
			case c.send <- resp:
			case <-c.done:
				return
			}
		}
	}
}
