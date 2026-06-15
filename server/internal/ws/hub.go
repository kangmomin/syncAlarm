package ws

import (
	"context"
	"log/slog"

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

	onConnect    func(userID, deviceID string)
	onDisconnect func(userID, deviceID string)
}

func NewHub() *Hub {
	return &Hub{
		register:   make(chan *Client),
		unregister: make(chan *Client),
		broadcast:  make(chan broadcastMsg, broadcastBuffer),
		clients:    make(map[string]map[string]*Client),
	}
}

// SetCallbacks는 연결/해제 시 호출될 콜백을 설정한다(devices.online 갱신용).
func (h *Hub) SetCallbacks(onConnect, onDisconnect func(userID, deviceID string)) {
	h.onConnect = onConnect
	h.onDisconnect = onDisconnect
}

// Run은 단일 고루틴에서 clients 맵을 독점 관리한다. ctx 취소 시 모든 연결을 닫는다.
func (h *Hub) Run(ctx context.Context) {
	for {
		select {
		case <-ctx.Done():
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
		delete(devs, c.deviceID)
		if len(devs) == 0 {
			delete(h.clients, c.userID)
		}
		if h.onDisconnect != nil {
			h.onDisconnect(c.userID, c.deviceID)
		}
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
			delete(devs, did)
		}
	}
	if len(devs) == 0 {
		delete(h.clients, m.userID)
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
