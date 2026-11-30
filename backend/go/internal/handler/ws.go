package handler

import (
	"bufio"
	"context"
	"crypto/sha1"
	"encoding/base64"
	"encoding/binary"
	"encoding/json"
	"errors"
	"io"
	"net"
	"net/http"
	"strings"
	"sync"
	"time"

	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgxpool"
	"telefam.company/backend/internal/cgo"
	"telefam.company/backend/internal/middleware"
)

const wsAcceptGUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"

// WSHub manages millions-scale sharded real-time WebSocket connections.
type WSHub struct {
	Engine *cgo.Engine
	DB     *pgxpool.Pool
	Guard  *RateGuard

	shards [64]wsShard
}

type wsShard struct {
	mu    sync.RWMutex
	conns map[string]map[*wsClient]struct{}
}

type wsClient struct {
	accountID string
	deviceFP  string
	conn      net.Conn
	br        *bufio.Reader
	sendCh    chan []byte
	closed    chan struct{}
	closeOnce sync.Once
}

type wsIncomingFrame struct {
	Type           string `json:"type"`
	ConversationID string `json:"conversation_id,omitempty"`
	PeerUserID     string `json:"peer_user_id,omitempty"`
	MessageID      string `json:"message_id,omitempty"`
	Typing         bool   `json:"typing,omitempty"`
}

func NewWSHub(engine *cgo.Engine, db *pgxpool.Pool, guard *RateGuard) *WSHub {
	h := &WSHub{Engine: engine, DB: db, Guard: guard}
	for i := range h.shards {
		h.shards[i].conns = make(map[string]map[*wsClient]struct{})
	}
	return h
}

func (h *WSHub) shardFor(accountID string) *wsShard {
	var sum uint32
	for i := 0; i < len(accountID); i++ {
		sum = sum*31 + uint32(accountID[i])
	}
	return &h.shards[sum&63]
}

func (h *WSHub) IsOnline(accountID string) bool {
	s := h.shardFor(accountID)
	s.mu.RLock()
	defer s.mu.RUnlock()
	return len(s.conns[accountID]) > 0
}

func (h *WSHub) SendToAccount(accountID string, event any) {
	raw, err := json.Marshal(event)
	if err != nil {
		return
	}
	s := h.shardFor(accountID)
	s.mu.RLock()
	set := s.conns[accountID]
	clients := make([]*wsClient, 0, len(set))
	for c := range set {
		clients = append(clients, c)
	}
	s.mu.RUnlock()

	for _, c := range clients {
		select {
		case c.sendCh <- raw:
		default:
			// Slow consumer dropped cleanly without blocking hub
			c.close()
		}
	}
}

func (h *WSHub) register(c *wsClient) {
	s := h.shardFor(c.accountID)
	s.mu.Lock()
	if s.conns[c.accountID] == nil {
		s.conns[c.accountID] = make(map[*wsClient]struct{})
	}
	s.conns[c.accountID][c] = struct{}{}
	s.mu.Unlock()
}

func (h *WSHub) unregister(c *wsClient) {
	s := h.shardFor(c.accountID)
	s.mu.Lock()
	if set := s.conns[c.accountID]; set != nil {
		delete(set, c)
		if len(set) == 0 {
			delete(s.conns, c.accountID)
		}
	}
	s.mu.Unlock()
}

func (c *wsClient) close() {
	c.closeOnce.Do(func() {
		close(c.closed)
		_ = c.conn.Close()
	})
}

func (h *WSHub) HandleWS(w http.ResponseWriter, r *http.Request) {
	accountID, deviceFP, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}

	if h.Guard != nil {
		ipFP, _ := h.Engine.HashIPFingerprint(middleware.ExtractClientIP(r), r.UserAgent())
		allowed, riskBlocked := h.Guard.CheckAndScore(r.Context(), accountID, deviceFP, ipFP, "chat_ws")
		if !allowed || riskBlocked {
			middleware.WriteSanitizedError(w, http.StatusTooManyRequests, "Too many requests. Please wait before trying again.")
			return
		}
	}

	if !strings.EqualFold(r.Header.Get("Upgrade"), "websocket") {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred.")
		return
	}
	wsKey := strings.TrimSpace(r.Header.Get("Sec-WebSocket-Key"))
	if wsKey == "" {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred.")
		return
	}

	hijacker, canHijack := w.(http.Hijacker)
	if !canHijack {
		middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred.")
		return
	}
	conn, rw, err := hijacker.Hijack()
	if err != nil {
		return
	}

	sum := sha1.Sum([]byte(wsKey + wsAcceptGUID))
	accept := base64.StdEncoding.EncodeToString(sum[:])

	_, _ = rw.WriteString(
		"HTTP/1.1 101 Switching Protocols\r\n" +
			"Upgrade: websocket\r\n" +
			"Connection: Upgrade\r\n" +
			"Sec-WebSocket-Accept: " + accept + "\r\n\r\n",
	)
	_ = rw.Flush()

	client := &wsClient{
		accountID: accountID,
		deviceFP:  deviceFP,
		conn:      conn,
		br:        rw.Reader,
		sendCh:    make(chan []byte, 64),
		closed:    make(chan struct{}),
	}

	h.register(client)
	defer func() {
		h.unregister(client)
		client.close()
		h.broadcastPresence(accountID, false)
	}()

	h.broadcastPresence(accountID, true)
	go h.writePump(client)
	h.readPump(client)
}

func (h *WSHub) writePump(c *wsClient) {
	pingTicker := time.NewTicker(25 * time.Second)
	defer pingTicker.Stop()

	for {
		select {
		case <-c.closed:
			return
		case payload := <-c.sendCh:
			if err := writeWSFrame(c.conn, 0x1, payload); err != nil {
				c.close()
				return
			}
		case <-pingTicker.C:
			if err := writeWSFrame(c.conn, 0x9, []byte("ping")); err != nil {
				c.close()
				return
			}
		}
	}
}

func (h *WSHub) readPump(c *wsClient) {
	for {
		_ = c.conn.SetReadDeadline(time.Now().Add(70 * time.Second))
		opcode, payload, err := readWSFrame(c.br)
		if err != nil {
			return
		}
		switch opcode {
		case 0x8: // close
			_ = writeWSFrame(c.conn, 0x8, nil)
			return
		case 0x9: // ping
			_ = writeWSFrame(c.conn, 0xA, payload)
		case 0xA: // pong
			continue
		case 0x1: // text JSON frame
			var frame wsIncomingFrame
			if json.Unmarshal(payload, &frame) == nil {
				h.handleIncomingFrame(c, frame)
			}
		}
	}
}

func (h *WSHub) handleIncomingFrame(c *wsClient, frame wsIncomingFrame) {
	switch frame.Type {
	case "ping":
		c.sendCh <- []byte(`{"type":"pong"}`)
	case "typing":
		if !isValidUUID(frame.PeerUserID) || !isValidUUID(frame.ConversationID) {
			return
		}
		if !h.allowsTypingIndicator(c.accountID) {
			return
		}
		h.SendToAccount(frame.PeerUserID, map[string]any{
			"type":            "typing.update",
			"conversation_id": frame.ConversationID,
			"sender_id":       c.accountID,
			"typing":          frame.Typing,
		})
	case "ack_delivered":
		if !isValidUUID(frame.ConversationID) || !isValidUUID(frame.MessageID) {
			return
		}
		var senderID = frame.PeerUserID
		if h.DB != nil {
			ctx, cancel := context.WithTimeout(context.Background(), 3*time.Second)
			defer cancel()
			tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{})
			if err == nil {
				defer tx.Rollback(ctx)
				_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_auth_worker")
				var dbSender string
				if tx.QueryRow(ctx, `
					UPDATE telefam_messages
					SET status = CASE WHEN status = 'seen' THEN 'seen' ELSE 'delivered' END
					WHERE message_id = $1::uuid AND conversation_id = $2::uuid AND recipient_id = $3::uuid
					RETURNING sender_id::text
				`, frame.MessageID, frame.ConversationID, c.accountID).Scan(&dbSender) == nil && isValidUUID(dbSender) {
					senderID = dbSender
				}
				_ = tx.Commit(ctx)
			}
		}
		if isValidUUID(senderID) {
			h.SendToAccount(senderID, map[string]any{
				"type":            "message.status",
				"conversation_id": frame.ConversationID,
				"message_id":      frame.MessageID,
				"status":          "delivered",
			})
		}
	}
}

func (h *WSHub) allowsOnlineIndicator(accountID string) bool {
	if h.DB == nil {
		return true
	}
	ctx, cancel := context.WithTimeout(context.Background(), 2*time.Second)
	defer cancel()
	tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{AccessMode: pgx.ReadOnly})
	if err != nil {
		return true
	}
	defer tx.Rollback(ctx)
	_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_auth_worker")
	var val string
	err = tx.QueryRow(ctx, `SELECT online_indicators FROM telefam_privacy_settings WHERE account_id = $1::uuid`, accountID).Scan(&val)
	if err != nil {
		return true
	}
	return val != "no_one"
}

func (h *WSHub) allowsTypingIndicator(accountID string) bool {
	if h.DB == nil {
		return true
	}
	ctx, cancel := context.WithTimeout(context.Background(), 2*time.Second)
	defer cancel()
	tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{AccessMode: pgx.ReadOnly})
	if err != nil {
		return true
	}
	defer tx.Rollback(ctx)
	_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_auth_worker")
	var val string
	err = tx.QueryRow(ctx, `SELECT typing_indicators FROM telefam_privacy_settings WHERE account_id = $1::uuid`, accountID).Scan(&val)
	if err != nil {
		return true
	}
	return val != "no_one"
}

func (h *WSHub) broadcastPresence(accountID string, online bool) {
	if h.DB == nil || !h.allowsOnlineIndicator(accountID) {
		return
	}
	ctx, cancel := context.WithTimeout(context.Background(), 3*time.Second)
	defer cancel()
	tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{AccessMode: pgx.ReadOnly})
	if err != nil {
		return
	}
	defer tx.Rollback(ctx)
	_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_auth_worker")

	rows, err := tx.Query(ctx, `
		SELECT CASE WHEN user_a = $1::uuid THEN user_b::text ELSE user_a::text END
		FROM telefam_conversations
		WHERE user_a = $1::uuid OR user_b = $1::uuid
		LIMIT 200
	`, accountID)
	if err != nil {
		return
	}
	defer rows.Close()
	for rows.Next() {
		var peerID string
		if rows.Scan(&peerID) == nil && h.IsOnline(peerID) {
			h.SendToAccount(peerID, map[string]any{
				"type":         "presence.update",
				"user_id":      accountID,
				"online":       online,
				"last_seen_ms": time.Now().UnixMilli(),
			})
		}
	}
}

func readWSFrame(r *bufio.Reader) (byte, []byte, error) {
	var hdr [2]byte
	if _, err := io.ReadFull(r, hdr[:]); err != nil {
		return 0, nil, err
	}
	opcode := hdr[0] & 0x0F
	masked := (hdr[1] & 0x80) != 0
	length := uint64(hdr[1] & 0x7F)
	switch length {
	case 126:
		var ext [2]byte
		if _, err := io.ReadFull(r, ext[:]); err != nil {
			return 0, nil, err
		}
		length = uint64(binary.BigEndian.Uint16(ext[:]))
	case 127:
		var ext [8]byte
		if _, err := io.ReadFull(r, ext[:]); err != nil {
			return 0, nil, err
		}
		length = binary.BigEndian.Uint64(ext[:])
	}
	if length > 512*1024 {
		return 0, nil, errors.New("frame too large")
	}
	var mask [4]byte
	if masked {
		if _, err := io.ReadFull(r, mask[:]); err != nil {
			return 0, nil, err
		}
	}
	payload := make([]byte, length)
	if length > 0 {
		if _, err := io.ReadFull(r, payload); err != nil {
			return 0, nil, err
		}
		if masked {
			for i := range payload {
				payload[i] ^= mask[i%4]
			}
		}
	}
	return opcode, payload, nil
}

func writeWSFrame(conn net.Conn, opcode byte, payload []byte) error {
	_ = conn.SetWriteDeadline(time.Now().Add(8 * time.Second))
	n := len(payload)
	var header [10]byte
	header[0] = 0x80 | (opcode & 0x0F)
	hlen := 2
	switch {
	case n < 126:
		header[1] = byte(n)
	case n <= 65535:
		header[1] = 126
		binary.BigEndian.PutUint16(header[2:4], uint16(n))
		hlen = 4
	default:
		header[1] = 127
		binary.BigEndian.PutUint64(header[2:10], uint64(n))
		hlen = 10
	}
	if _, err := conn.Write(header[:hlen]); err != nil {
		return err
	}
	if n > 0 {
		_, err := conn.Write(payload)
		return err
	}
	return nil
}
