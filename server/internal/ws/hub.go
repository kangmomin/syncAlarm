package ws

import (
	"context"
	"log/slog"
	"sync"

	"github.com/coder/websocket"
)

const (
	sendBuffer      = 32
	broadcastBuffer = 64
)

type broadcastMsg struct {
	userID       string
	exceptDevice string
	env          Envelope
}

// Hub는 사용자별 WebSocket 연결을 관리하고 이벤트를 fan-out한다.
// clients 맵은 Run 단일 고루틴만 접근하므로 뮤텍스가 필요 없다.
type Hub struct {
	register   chan *Client
	unregister chan *Client
	broadcast  chan broadcastMsg
	clients    map[string]map[string]*Client // userID -> deviceID -> client
	presence   sync.Map                      // presenceKey -> struct{}: 라이브 멤버십(외부 조회용)
	done       chan struct{}

	onConnect    func(userID, deviceID string)
	onDisconnect func(userID, deviceID string)
}

func NewHub() *Hub {
	return &Hub{
		register:   make(chan *Client),
		unregister: make(chan *Client),
		broadcast:  make(chan broadcastMsg, broadcastBuffer),
		clients:    make(map[string]map[string]*Client),
		done:       make(chan struct{}),
	}
}

// SetCallbacks는 연결/해제 시 호출될 콜백을 설정한다(devices.online 갱신용).
func (h *Hub) SetCallbacks(onConnect, onDisconnect func(userID, deviceID string)) {
	h.onConnect = onConnect
	h.onDisconnect = onDisconnect
}

// Done은 허브 종료 시 닫힌다(Connect의 register 송신 이탈용).
func (h *Hub) Done() <-chan struct{} { return h.done }

// IsOnline은 해당 기기가 현재 WS로 연결돼 있는지 반환한다(FCM 발송 결정의 진실).
func (h *Hub) IsOnline(userID, deviceID string) bool {
	_, ok := h.presence.Load(presenceKey(userID, deviceID))
	return ok
}

func presenceKey(userID, deviceID string) string { return userID + "|" + deviceID }

// Run은 단일 고루틴에서 clients 맵을 독점 관리한다. ctx 취소 시 모든 연결을 닫는다.
func (h *Hub) Run(ctx context.Context) {
	for {
		select {
		case <-ctx.Done():
			close(h.done)
			h.closeAll()
			return
		case c := <-h.register:
			h.addClient(c)
		case c := <-h.unregister:
			h.removeClient(c)
		case m := <-h.broadcast:
			h.fanout(m)
		}
	}
}

func (h *Hub) addClient(c *Client) {
	devs := h.clients[c.userID]
	if devs == nil {
		devs = make(map[string]*Client)
		h.clients[c.userID] = devs
	}
	// 같은 기기의 기존 연결이 있으면 교체한다(중복 연결 정리).
	if old, ok := devs[c.deviceID]; ok {
		old.close(websocket.StatusPolicyViolation, "replaced by new connection")
	}
	devs[c.deviceID] = c
	h.presence.Store(presenceKey(c.userID, c.deviceID), struct{}{})
	if h.onConnect != nil {
		h.onConnect(c.userID, c.deviceID)
	}
}

func (h *Hub) removeClient(c *Client) {
	devs := h.clients[c.userID]
	if devs == nil {
		c.close(websocket.StatusNormalClosure, "")
		return
	}
	// 현재 등록된 연결이 c일 때만 제거(교체로 이미 다른 연결이 등록됐을 수 있음).
	if cur, ok := devs[c.deviceID]; ok && cur == c {
		h.evict(c.userID, c.deviceID, devs)
	}
	c.close(websocket.StatusNormalClosure, "")
}

func (h *Hub) fanout(m broadcastMsg) {
	devs := h.clients[m.userID]
	for did, c := range devs {
		if did == m.exceptDevice {
			continue
		}
		select {
		case c.send <- m.env:
		default:
			// 느린 소비자: 연결을 닫고 제거한다(재연결 시 resync로 복구).
			c.close(websocket.StatusPolicyViolation, "send buffer full")
			h.evict(m.userID, did, devs)
		}
	}
}

// evict는 연결을 레지스트리/presence에서 제거하고 onDisconnect를 호출한다(정리 단일 경로).
func (h *Hub) evict(userID, deviceID string, devs map[string]*Client) {
	delete(devs, deviceID)
	if len(devs) == 0 {
		delete(h.clients, userID)
	}
	h.presence.Delete(presenceKey(userID, deviceID))
	if h.onDisconnect != nil {
		h.onDisconnect(userID, deviceID)
	}
}

func (h *Hub) closeAll() {
	for _, devs := range h.clients {
		for _, c := range devs {
			c.close(websocket.StatusGoingAway, "server shutting down")
		}
	}
}

// Broadcast는 같은 userID의 다른 기기로 이벤트를 fan-out한다.
// exceptDevice가 빈 문자열이면 모든 기기로 보낸다.
func (h *Hub) Broadcast(userID, exceptDevice string, env Envelope) {
	select {
	case h.broadcast <- broadcastMsg{userID: userID, exceptDevice: exceptDevice, env: env}:
	default:
		slog.Warn("hub broadcast queue full; dropping (clients will resync)", "user", userID, "type", env.Type)
	}
}
