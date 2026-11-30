package handler

import (
	"context"
	"encoding/base64"
	"net/http"
	"strconv"
	"strings"
	"time"

	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgxpool"
	"telefam.company/backend/internal/cgo"
	"telefam.company/backend/internal/middleware"
)

type ChatHandler struct {
	Engine *cgo.Engine
	DB     *pgxpool.Pool
	Guard  *RateGuard
	Hub    *WSHub
	FCM    *FCMHandler
}

type SignalPreKeyItem struct {
	PreKeyID     int32  `json:"prekey_id"`
	PublicKeyB64 string `json:"public_key_b64"`
}

type PublishSignalKeysRequest struct {
	DeviceID           int32              `json:"device_id"`
	RegistrationID     int32              `json:"registration_id"`
	IdentityKeyB64     string             `json:"identity_key_b64"`
	SignedPreKeyID     int32              `json:"signed_prekey_id"`
	SignedPreKeyB64    string             `json:"signed_prekey_b64"`
	SignedPreKeySigB64 string             `json:"signed_prekey_sig_b64"`
	OneTimePreKeys     []SignalPreKeyItem `json:"one_time_prekeys"`
}

type SignalBundleResponse struct {
	Status             string `json:"status"`
	UserID             string `json:"user_id"`
	DeviceID           int32  `json:"device_id"`
	RegistrationID     int32  `json:"registration_id"`
	IdentityKeyB64     string `json:"identity_key_b64"`
	SignedPreKeyID     int32  `json:"signed_prekey_id"`
	SignedPreKeyB64    string `json:"signed_prekey_b64"`
	SignedPreKeySigB64 string `json:"signed_prekey_sig_b64"`
	OneTimePreKeyID    int32  `json:"one_time_prekey_id,omitempty"`
	OneTimePreKeyB64   string `json:"one_time_prekey_b64,omitempty"`
}

type OpenConversationRequest struct {
	PeerUserID string `json:"peer_user_id"`
}

type MessageReactionDTO struct {
	UserID      string `json:"user_id"`
	ReactionKey string `json:"reaction_key"`
	UpdatedAtMs int64  `json:"updated_at_ms"`
}

type ConversationSummaryDTO struct {
	ConversationID      string `json:"conversation_id"`
	PeerUserID          string `json:"peer_user_id"`
	PeerDisplayName     string `json:"peer_display_name"`
	PeerUsername        string `json:"peer_username"`
	PeerAvatarBase64    string `json:"peer_avatar_base64"`
	PeerOnline          bool   `json:"peer_online"`
	DisappearingTTLSec  int64  `json:"disappearing_ttl_sec"`
	PinnedMessageID     string `json:"pinned_message_id"`
	MutedUntilMs        int64  `json:"muted_until_ms"`
	UnreadCount         int32  `json:"unread_count"`
	LastMessageID       string `json:"last_message_id"`
	LastMessageSeq      int64  `json:"last_message_seq"`
	LastMessageType     string `json:"last_message_type"`
	LastMessageProtocol string `json:"last_message_protocol"`
	LastCiphertextB64   string `json:"last_ciphertext_b64"`
	LastMessageStatus   string `json:"last_message_status"`
	LastMessageOutgoing bool   `json:"last_message_outgoing"`
	LastMessageAtMs     int64  `json:"last_message_at_ms"`
	IsBlocked           bool   `json:"is_blocked"`
	PeerAllowCopy       bool   `json:"peer_allow_copy"`
	PeerAllowForward    bool   `json:"peer_allow_forward"`
	PeerAllowScreenshot bool   `json:"peer_allow_screenshot"`
	PeerAllowSaveMedia  bool   `json:"peer_allow_save_media"`
}

type ChatMessageDTO struct {
	MessageID        string               `json:"message_id"`
	ConversationID   string               `json:"conversation_id"`
	SeqID            int64                `json:"seq_id"`
	SenderID         string               `json:"sender_id"`
	RecipientID      string               `json:"recipient_id"`
	MsgType          string               `json:"msg_type"`
	E2EEProtocol     string               `json:"e2ee_protocol"`
	CiphertextB64    string               `json:"ciphertext_b64"`
	ReplyToMessageID string               `json:"reply_to_message_id,omitempty"`
	IsForwarded      bool                 `json:"is_forwarded"`
	MediaURL         string               `json:"media_url,omitempty"`
	MediaDurationMs  int32                `json:"media_duration_ms"`
	Status           string               `json:"status"`
	ViewOnceConsumed bool                 `json:"view_once_consumed"`
	EditedAtMs       int64                `json:"edited_at_ms"`
	Reactions        []MessageReactionDTO `json:"reactions,omitempty"`
	ExpiresAtMs      int64                `json:"expires_at_ms"`
	CreatedAtMs      int64                `json:"created_at_ms"`
}

type SendMessageRequest struct {
	MessageID           string `json:"message_id"`
	ConversationID      string `json:"conversation_id"`
	RecipientID         string `json:"recipient_id"`
	MsgType             string `json:"msg_type"`
	E2EEProtocol        string `json:"e2ee_protocol"`
	CiphertextB64       string `json:"ciphertext_b64"`
	ReplyToMessageID    string `json:"reply_to_message_id,omitempty"`
	ForwardedFromUserID string `json:"forwarded_from_user_id,omitempty"`
	IsForwarded         bool   `json:"is_forwarded,omitempty"`
	MediaURL            string `json:"media_url,omitempty"`
	MediaDurationMs     int32  `json:"media_duration_ms"`
}

type ReactMessageRequest struct {
	ConversationID string `json:"conversation_id"`
	MessageID      string `json:"message_id"`
	ReactionKey    string `json:"reaction_key"`
}

type EditMessageRequest struct {
	ConversationID string `json:"conversation_id"`
	MessageID      string `json:"message_id"`
	E2EEProtocol   string `json:"e2ee_protocol"`
	CiphertextB64  string `json:"ciphertext_b64"`
}

type PinMessageRequest struct {
	ConversationID string `json:"conversation_id"`
	MessageID      string `json:"message_id"`
}

type DeleteMessageRequest struct {
	ConversationID string `json:"conversation_id"`
	MessageID      string `json:"message_id"`
	Scope          string `json:"scope"`
}

type ReceiptRequest struct {
	ConversationID string `json:"conversation_id"`
	MessageID      string `json:"message_id"`
	Status         string `json:"status"`
}

type ConsumeViewOnceRequest struct {
	MessageID string `json:"message_id"`
}

type DisappearingRequest struct {
	ConversationID string `json:"conversation_id"`
	TTLSeconds     int64  `json:"ttl_seconds"`
}

type MuteConversationRequest struct {
	ConversationID string `json:"conversation_id"`
	MutedUntilMs   int64  `json:"muted_until_ms"`
}

func (h *ChatHandler) PublishKeys(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	accountID, deviceFP, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}
	var req PublishSignalKeysRequest
	if err := decodeStrictJSON(r, &req); err != nil {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}
	if req.RegistrationID <= 0 || req.IdentityKeyB64 == "" || req.SignedPreKeyB64 == "" ||
		req.SignedPreKeySigB64 == "" || len(req.OneTimePreKeys) > 100 {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}
	if req.DeviceID <= 0 {
		req.DeviceID = 1
	}

	ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
	defer cancel()
	if h.Guard != nil {
		ipFP, _ := h.Engine.HashIPFingerprint(middleware.ExtractClientIP(r), r.UserAgent())
		allowed, riskBlocked := h.Guard.CheckAndScore(ctx, accountID, deviceFP, ipFP, "chat_key")
		if !allowed || riskBlocked {
			middleware.WriteSanitizedError(w, http.StatusTooManyRequests, "Too many requests. Please wait before trying again.")
			return
		}
	}

	if h.DB != nil {
		tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{})
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
		defer tx.Rollback(ctx)
		_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_api_role")
		_, _ = tx.Exec(ctx, "SELECT set_config('app.current_account_id', $1, true)", accountID)

		_, err = tx.Exec(ctx, `
			INSERT INTO telefam_signal_identities (
				account_id, device_id, registration_id, identity_key_b64,
				signed_prekey_id, signed_prekey_b64, signed_prekey_sig_b64, updated_at
			)
			VALUES ($1::uuid, $2, $3, $4, $5, $6, $7, NOW())
			ON CONFLICT (account_id, device_id) DO UPDATE SET
				registration_id = EXCLUDED.registration_id,
				identity_key_b64 = EXCLUDED.identity_key_b64,
				signed_prekey_id = EXCLUDED.signed_prekey_id,
				signed_prekey_b64 = EXCLUDED.signed_prekey_b64,
				signed_prekey_sig_b64 = EXCLUDED.signed_prekey_sig_b64,
				updated_at = NOW()
		`, accountID, req.DeviceID, req.RegistrationID, req.IdentityKeyB64,
			req.SignedPreKeyID, req.SignedPreKeyB64, req.SignedPreKeySigB64)
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
			return
		}

		for _, pk := range req.OneTimePreKeys {
			if pk.PublicKeyB64 == "" {
				continue
			}
			_, _ = tx.Exec(ctx, `
				INSERT INTO telefam_signal_prekeys (account_id, device_id, prekey_id, public_key_b64, consumed)
				VALUES ($1::uuid, $2, $3, $4, FALSE)
				ON CONFLICT (account_id, device_id, prekey_id) DO NOTHING
			`, accountID, req.DeviceID, pk.PreKeyID, pk.PublicKeyB64)
		}

		if tx.Commit(ctx) != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
	}

	writeJSON(w, http.StatusOK, map[string]any{"status": "ok"})
}

func (h *ChatHandler) GetKeyBundle(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	accountID, _, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}
	peerID := strings.TrimSpace(r.URL.Query().Get("user_id"))
	if !isValidUUID(peerID) {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	resp := SignalBundleResponse{Status: "ok", UserID: peerID, DeviceID: 1}
	if h.DB != nil {
		ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
		defer cancel()
		tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{})
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
		defer tx.Rollback(ctx)
		_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_auth_worker")

		if blockedEitherWay(ctx, tx, accountID, peerID) {
			middleware.WriteSanitizedError(w, http.StatusForbidden, "An error has occurred.")
			return
		}

		err = tx.QueryRow(ctx, `
			SELECT device_id, registration_id, identity_key_b64,
			       signed_prekey_id, signed_prekey_b64, signed_prekey_sig_b64
			FROM telefam_signal_identities
			WHERE account_id = $1::uuid
			ORDER BY updated_at DESC
			LIMIT 1
		`, peerID).Scan(
			&resp.DeviceID, &resp.RegistrationID, &resp.IdentityKeyB64,
			&resp.SignedPreKeyID, &resp.SignedPreKeyB64, &resp.SignedPreKeySigB64,
		)
		if err == pgx.ErrNoRows {
			middleware.WriteSanitizedError(w, http.StatusNotFound, "An error has occurred. Please try again.")
			return
		} else if err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}

		var otkID int32
		var otkPub string
		err = tx.QueryRow(ctx, `
			WITH next_key AS (
				SELECT prekey_id
				FROM telefam_signal_prekeys
				WHERE account_id = $1::uuid AND device_id = $2 AND consumed = FALSE
				ORDER BY prekey_id ASC
				LIMIT 1
				FOR UPDATE SKIP LOCKED
			)
			UPDATE telefam_signal_prekeys p
			SET consumed = TRUE
			FROM next_key
			WHERE p.account_id = $1::uuid AND p.device_id = $2 AND p.prekey_id = next_key.prekey_id
			RETURNING p.prekey_id, p.public_key_b64
		`, peerID, resp.DeviceID).Scan(&otkID, &otkPub)
		if err == nil {
			resp.OneTimePreKeyID = otkID
			resp.OneTimePreKeyB64 = otkPub
		}
		_ = tx.Commit(ctx)
	}
	writeJSON(w, http.StatusOK, resp)
}

func (h *ChatHandler) PreKeyCount(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	accountID, _, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}
	var count int32
	if h.DB != nil {
		ctx, cancel := context.WithTimeout(r.Context(), 3*time.Second)
		defer cancel()
		tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{AccessMode: pgx.ReadOnly})
		if err == nil {
			defer tx.Rollback(ctx)
			_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_api_role")
			_, _ = tx.Exec(ctx, "SELECT set_config('app.current_account_id', $1, true)", accountID)
			_ = tx.QueryRow(ctx, `
				SELECT COUNT(*)::int FROM telefam_signal_prekeys
				WHERE account_id = $1::uuid AND consumed = FALSE
			`, accountID).Scan(&count)
		}
	}
	writeJSON(w, http.StatusOK, map[string]any{"status": "ok", "count": count})
}

func (h *ChatHandler) ListConversations(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	accountID, _, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}

	limit := 30
	if raw := strings.TrimSpace(r.URL.Query().Get("limit")); raw != "" {
		if v, err := strconv.Atoi(raw); err == nil && v >= 1 && v <= 50 {
			limit = v
		}
	}

	items := make([]ConversationSummaryDTO, 0)
	if h.DB != nil {
		ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
		defer cancel()
		tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{AccessMode: pgx.ReadOnly})
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
		defer tx.Rollback(ctx)
		_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_auth_worker")

		rows, err := tx.Query(ctx, `
			SELECT c.conversation_id::text,
			       CASE WHEN c.user_a = $1::uuid THEN c.user_b::text ELSE c.user_a::text END AS peer_id,
			       c.disappearing_ttl_sec,
			       COALESCE(c.pinned_message_id::text, ''),
			       COALESCE(EXTRACT(EPOCH FROM cs.muted_until)::bigint * 1000, 0) AS muted_ms,
			       COALESCE(cs.unread_count, 0),
			       COALESCE(c.last_message_id::text, ''),
			       c.last_message_seq,
			       EXTRACT(EPOCH FROM c.last_message_at)::bigint * 1000
			FROM telefam_conversations c
			LEFT JOIN telefam_conversation_settings cs
			  ON cs.conversation_id = c.conversation_id AND cs.account_id = $1::uuid
			WHERE c.user_a = $1::uuid OR c.user_b = $1::uuid
			ORDER BY c.last_message_at DESC
			LIMIT $2
		`, accountID, limit)
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
		for rows.Next() {
			var dto ConversationSummaryDTO
			if rows.Scan(
				&dto.ConversationID, &dto.PeerUserID, &dto.DisappearingTTLSec,
				&dto.PinnedMessageID, &dto.MutedUntilMs, &dto.UnreadCount,
				&dto.LastMessageID, &dto.LastMessageSeq, &dto.LastMessageAtMs,
			) == nil {
				dto.PeerAllowCopy = true
				dto.PeerAllowForward = true
				dto.PeerAllowScreenshot = true
				dto.PeerAllowSaveMedia = true
				items = append(items, dto)
			}
		}
		rows.Close()

		for i := range items {
			peerID := items[i].PeerUserID
			var encName, encUser []byte
			var avatarID string
			if tx.QueryRow(ctx, `
				SELECT encrypted_full_name, encrypted_username, COALESCE(avatar_upload_id::text, '')
				FROM telefam_profiles WHERE account_id = $1::uuid
			`, peerID).Scan(&encName, &encUser, &avatarID) == nil {
				if plain, err := h.Engine.OpenAtRest(encName, []byte("profile:name:"+peerID)); err == nil {
					items[i].PeerDisplayName = string(plain)
				}
				if plain, err := h.Engine.OpenAtRest(encUser, []byte("profile:user:"+peerID)); err == nil {
					items[i].PeerUsername = string(plain)
				}
			}
			var encNick []byte
			if tx.QueryRow(ctx, `
				SELECT encrypted_nickname FROM telefam_user_nicknames
				WHERE owner_account_id = $1::uuid AND target_account_id = $2::uuid
			`, accountID, peerID).Scan(&encNick) == nil {
				if plain, err := h.Engine.OpenAtRest(encNick, []byte("nickname:"+accountID+":"+peerID)); err == nil && len(plain) > 0 {
					items[i].PeerDisplayName = string(plain)
				}
			}
			if avatarID != "" {
				var fp string
				var sealed []byte
				if tx.QueryRow(ctx, `
					SELECT upload_fingerprint, compressed_encrypted
					FROM telefam_media_uploads
					WHERE upload_id = $1::uuid AND account_id = $2::uuid
				`, avatarID, peerID).Scan(&fp, &sealed) == nil {
					if plain, err := h.Engine.OpenAtRest(sealed, []byte("avatar:v1:"+fp)); err == nil {
						if rawImg, err := decompressZlibBytes(plain); err == nil {
							items[i].PeerAvatarBase64 = base64.StdEncoding.EncodeToString(rawImg)
						}
					}
				}
			}

			allowCopy, allowFwd, allowShot, allowSave := readPeerPrivacyFlags(ctx, tx, peerID)
			items[i].PeerAllowCopy = allowCopy
			items[i].PeerAllowForward = allowFwd
			items[i].PeerAllowScreenshot = allowShot
			items[i].PeerAllowSaveMedia = allowSave

			// Resolve the latest non-deleted message visible to this user (never show deleted watermark)
			var lastMsgID, senderID, msgType, proto, status string
			var lastSeq, lastAtMs int64
			var ct []byte
			errLast := tx.QueryRow(ctx, `
				SELECT m.message_id::text, m.seq_id, m.sender_id::text, m.msg_type,
				       m.e2ee_protocol, m.ciphertext_blob, m.status,
				       EXTRACT(EPOCH FROM m.created_at)::bigint * 1000
				FROM telefam_messages m
				JOIN telefam_conversations c ON c.conversation_id = m.conversation_id
				WHERE m.conversation_id = $1::uuid
				  AND (m.expires_at IS NULL OR m.expires_at > NOW())
				  AND ((c.user_a = $2::uuid AND m.deleted_for_a = FALSE) OR (c.user_b = $2::uuid AND m.deleted_for_b = FALSE))
				ORDER BY m.seq_id DESC
				LIMIT 1
			`, items[i].ConversationID, accountID).Scan(
				&lastMsgID, &lastSeq, &senderID, &msgType,
				&proto, &ct, &status, &lastAtMs,
			)
			if errLast == nil {
				items[i].LastMessageID = lastMsgID
				items[i].LastMessageSeq = lastSeq
				items[i].LastMessageType = msgType
				items[i].LastMessageProtocol = proto
				items[i].LastCiphertextB64 = base64.StdEncoding.EncodeToString(ct)
				items[i].LastMessageStatus = status
				items[i].LastMessageOutgoing = (senderID == accountID)
				items[i].LastMessageAtMs = lastAtMs
			} else {
				items[i].LastMessageID = ""
				items[i].LastMessageSeq = 0
				items[i].LastMessageType = ""
				items[i].LastMessageProtocol = ""
				items[i].LastCiphertextB64 = ""
			}

			items[i].IsBlocked = blockedEitherWay(ctx, tx, accountID, peerID)
			if h.Hub != nil && h.Hub.IsOnline(peerID) && h.Hub.allowsOnlineIndicator(peerID) {
				items[i].PeerOnline = true
			}
		}
	}

	writeJSON(w, http.StatusOK, map[string]any{
		"status":        "ok",
		"user_id":       accountID,
		"conversations": items,
	})
}

func (h *ChatHandler) OpenConversation(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	accountID, _, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}
	var req OpenConversationRequest
	if err := decodeStrictJSON(r, &req); err != nil || !isValidUUID(req.PeerUserID) || req.PeerUserID == accountID {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}
	pairHMAC, err := h.Engine.CanonicalPairHMAC(accountID, req.PeerUserID)
	if err != nil {
		middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
		return
	}
	userA, userB := accountID, req.PeerUserID
	if userB < userA {
		userA, userB = userB, userA
	}

	var convID, pinnedID string
	var ttlSec int64
	allowCopy, allowFwd, allowShot, allowSave := true, true, true, true
	if h.DB != nil {
		ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
		defer cancel()
		tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{})
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
		defer tx.Rollback(ctx)
		_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_auth_worker")

		if blockedEitherWay(ctx, tx, accountID, req.PeerUserID) {
			middleware.WriteSanitizedError(w, http.StatusForbidden, "An error has occurred.")
			return
		}

		if !canSendMessageByPrivacy(ctx, tx, accountID, req.PeerUserID) {
			middleware.WriteSanitizedError(w, http.StatusForbidden, "An error has occurred.")
			return
		}

		err = tx.QueryRow(ctx, `
			INSERT INTO telefam_conversations (user_a, user_b, pair_hmac)
			VALUES ($1::uuid, $2::uuid, $3)
			ON CONFLICT (pair_hmac) DO UPDATE SET pair_hmac = EXCLUDED.pair_hmac
			RETURNING conversation_id::text, disappearing_ttl_sec, COALESCE(pinned_message_id::text, '')
		`, userA, userB, pairHMAC).Scan(&convID, &ttlSec, &pinnedID)
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
			return
		}
		allowCopy, allowFwd, allowShot, allowSave = readPeerPrivacyFlags(ctx, tx, req.PeerUserID)
		if tx.Commit(ctx) != nil {
			middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
			return
		}
	}

	writeJSON(w, http.StatusOK, map[string]any{
		"status":                "ok",
		"conversation_id":       convID,
		"disappearing_ttl_sec":  ttlSec,
		"pinned_message_id":     pinnedID,
		"peer_allow_copy":       allowCopy,
		"peer_allow_forward":    allowFwd,
		"peer_allow_screenshot": allowShot,
		"peer_allow_save_media": allowSave,
	})
}

func (h *ChatHandler) GetMessagesPaged(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	accountID, _, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}
	convID := strings.TrimSpace(r.URL.Query().Get("conversation_id"))
	if !isValidUUID(convID) {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}
	limit := 30
	if raw := strings.TrimSpace(r.URL.Query().Get("limit")); raw != "" {
		if v, err := strconv.Atoi(raw); err == nil && v >= 1 && v <= 50 {
			limit = v
		}
	}
	var beforeSeq int64 = 9_223_372_036_854_775_000
	if raw := strings.TrimSpace(r.URL.Query().Get("before_seq")); raw != "" {
		if v, err := strconv.ParseInt(raw, 10, 64); err == nil && v > 0 {
			beforeSeq = v
		}
	}

	messages := make([]ChatMessageDTO, 0)
	if h.DB != nil {
		ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
		defer cancel()
		tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{AccessMode: pgx.ReadOnly})
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
		defer tx.Rollback(ctx)
		_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_api_role")
		_, _ = tx.Exec(ctx, "SELECT set_config('app.current_account_id', $1, true)", accountID)

		rows, err := tx.Query(ctx, `
			SELECT m.message_id::text, m.conversation_id::text, m.seq_id,
			       m.sender_id::text, m.recipient_id::text, m.msg_type, m.e2ee_protocol,
			       m.ciphertext_blob, COALESCE(m.reply_to_message_id::text, ''),
			       (m.forwarded_from_user_id IS NOT NULL),
			       m.media_url, m.media_duration_ms, m.status, m.view_once_consumed,
			       COALESCE(EXTRACT(EPOCH FROM m.edited_at)::bigint * 1000, 0),
			       COALESCE(EXTRACT(EPOCH FROM m.expires_at)::bigint * 1000, 0),
			       EXTRACT(EPOCH FROM m.created_at)::bigint * 1000
			FROM telefam_messages m
			JOIN telefam_conversations c ON c.conversation_id = m.conversation_id
			WHERE m.conversation_id = $1::uuid
			  AND m.seq_id < $2
			  AND (m.expires_at IS NULL OR m.expires_at > NOW())
			  AND ((c.user_a = $3::uuid AND m.deleted_for_a = FALSE) OR (c.user_b = $3::uuid AND m.deleted_for_b = FALSE))
			ORDER BY m.seq_id DESC
			LIMIT $4
		`, convID, beforeSeq, accountID, limit)
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
		for rows.Next() {
			var m ChatMessageDTO
			var ct []byte
			if rows.Scan(
				&m.MessageID, &m.ConversationID, &m.SeqID,
				&m.SenderID, &m.RecipientID, &m.MsgType, &m.E2EEProtocol,
				&ct, &m.ReplyToMessageID, &m.IsForwarded, &m.MediaURL, &m.MediaDurationMs,
				&m.Status, &m.ViewOnceConsumed, &m.EditedAtMs, &m.ExpiresAtMs, &m.CreatedAtMs,
			) == nil {
				if !m.ViewOnceConsumed && len(ct) > 0 {
					m.CiphertextB64 = base64.StdEncoding.EncodeToString(ct)
				}
				messages = append(messages, m)
			}
		}
		rows.Close()

		if len(messages) > 0 {
			msgIDs := make([]string, len(messages))
			idxByID := make(map[string]int, len(messages))
			for i, m := range messages {
				msgIDs[i] = m.MessageID
				idxByID[m.MessageID] = i
			}
			rRows, rErr := tx.Query(ctx, `
				SELECT message_id::text, account_id::text, reaction_key,
				       EXTRACT(EPOCH FROM updated_at)::bigint * 1000
				FROM telefam_message_reactions
				WHERE conversation_id = $1::uuid AND message_id::text = ANY($2)
				ORDER BY updated_at ASC
			`, convID, msgIDs)
			if rErr == nil {
				for rRows.Next() {
					var mID, uID, rKey string
					var updMs int64
					if rRows.Scan(&mID, &uID, &rKey, &updMs) == nil {
						if idx, exists := idxByID[mID]; exists {
							messages[idx].Reactions = append(messages[idx].Reactions, MessageReactionDTO{
								UserID:      uID,
								ReactionKey: rKey,
								UpdatedAtMs: updMs,
							})
						}
					}
				}
				rRows.Close()
			}
		}
	}

	writeJSON(w, http.StatusOK, map[string]any{
		"status":   "ok",
		"messages": messages,
		"has_more": len(messages) == limit,
	})
}

func (h *ChatHandler) SendMessage(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	accountID, deviceFP, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}
	var req SendMessageRequest
	if err := decodeStrictJSON(r, &req); err != nil {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}
	if !isValidUUID(req.MessageID) || !isValidUUID(req.ConversationID) || !isValidUUID(req.RecipientID) ||
		req.RecipientID == accountID {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}
	if !isValidMsgType(req.MsgType) || !isValidE2EEProtocol(req.E2EEProtocol) {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}
	ctBytes, err := base64.StdEncoding.DecodeString(req.CiphertextB64)
	if err != nil || len(ctBytes) == 0 || len(ctBytes) > 4*1024*1024 {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
	defer cancel()
	if h.Guard != nil {
		ipFP, _ := h.Engine.HashIPFingerprint(middleware.ExtractClientIP(r), r.UserAgent())
		allowed, riskBlocked := h.Guard.CheckAndScore(ctx, accountID, deviceFP, ipFP, "chat_send")
		if riskBlocked && h.FCM != nil {
			h.FCM.TriggerSecurityLockout(context.Background(), accountID, deviceFP, "automated_chat_flood", 15*time.Minute)
			middleware.WriteSanitizedError(w, http.StatusForbidden, "An error has occurred.")
			return
		}
		if !allowed {
			middleware.WriteSanitizedError(w, http.StatusTooManyRequests, "Too many requests. Please wait before trying again.")
			return
		}
	}

	var dto ChatMessageDTO
	if h.DB != nil {
		tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{})
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
		defer tx.Rollback(ctx)
		_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_auth_worker")

		if blockedEitherWay(ctx, tx, accountID, req.RecipientID) || !canSendMessageByPrivacy(ctx, tx, accountID, req.RecipientID) {
			middleware.WriteSanitizedError(w, http.StatusForbidden, "An error has occurred.")
			return
		}
		if req.IsForwarded && isValidUUID(req.ForwardedFromUserID) {
			_, allowFwd, _, _ := readPeerPrivacyFlags(ctx, tx, req.ForwardedFromUserID)
			if !allowFwd && req.ForwardedFromUserID != accountID {
				middleware.WriteSanitizedError(w, http.StatusForbidden, "An error has occurred.")
				return
			}
		}

		var ttlSec int64
		err = tx.QueryRow(ctx, `
			SELECT disappearing_ttl_sec
			FROM telefam_conversations
			WHERE conversation_id = $1::uuid AND (user_a = $2::uuid OR user_b = $2::uuid)
		`, req.ConversationID, accountID).Scan(&ttlSec)
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusForbidden, "An error has occurred.")
			return
		}

		var expiresAt *time.Time
		if ttlSec > 0 {
			t := time.Now().UTC().Add(time.Duration(ttlSec) * time.Second)
			expiresAt = &t
		}
		var replyPtr *string
		if isValidUUID(req.ReplyToMessageID) {
			replyPtr = &req.ReplyToMessageID
		}
		var fwdPtr *string
		if isValidUUID(req.ForwardedFromUserID) {
			fwdPtr = &req.ForwardedFromUserID
		} else if req.IsForwarded {
			fwdPtr = &accountID
		}

		var seqID int64
		var createdAt time.Time
		err = tx.QueryRow(ctx, `
			INSERT INTO telefam_messages (
				message_id, conversation_id, sender_id, recipient_id, sender_device_fp,
				msg_type, e2ee_protocol, ciphertext_blob, reply_to_message_id,
				forwarded_from_user_id, media_url, media_duration_ms, status, expires_at
			)
			VALUES ($1::uuid, $2::uuid, $3::uuid, $4::uuid, $5, $6, $7, $8, $9::uuid, $10::uuid, $11, $12, 'sent', $13)
			ON CONFLICT (message_id) DO UPDATE SET message_id = EXCLUDED.message_id
			RETURNING seq_id, created_at
		`, req.MessageID, req.ConversationID, accountID, req.RecipientID, deviceFP,
			req.MsgType, req.E2EEProtocol, ctBytes, replyPtr, fwdPtr,
			strings.TrimSpace(req.MediaURL), req.MediaDurationMs, expiresAt,
		).Scan(&seqID, &createdAt)
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
			return
		}

		_, _ = tx.Exec(ctx, `
			UPDATE telefam_conversations
			SET last_message_id = $2::uuid, last_message_seq = $3, last_message_at = $4
			WHERE conversation_id = $1::uuid
		`, req.ConversationID, req.MessageID, seqID, createdAt)

		_, _ = tx.Exec(ctx, `
			INSERT INTO telefam_conversation_settings (conversation_id, account_id, unread_count, updated_at)
			VALUES ($1::uuid, $2::uuid, 1, NOW())
			ON CONFLICT (conversation_id, account_id) DO UPDATE SET
				unread_count = telefam_conversation_settings.unread_count + 1,
				updated_at = NOW()
		`, req.ConversationID, req.RecipientID)

		if tx.Commit(ctx) != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}

		var expMs int64
		if expiresAt != nil {
			expMs = expiresAt.UnixMilli()
		}
		dto = ChatMessageDTO{
			MessageID:        req.MessageID,
			ConversationID:   req.ConversationID,
			SeqID:            seqID,
			SenderID:         accountID,
			RecipientID:      req.RecipientID,
			MsgType:          req.MsgType,
			E2EEProtocol:     req.E2EEProtocol,
			CiphertextB64:    req.CiphertextB64,
			ReplyToMessageID: req.ReplyToMessageID,
			IsForwarded:      fwdPtr != nil,
			MediaURL:         req.MediaURL,
			MediaDurationMs:  req.MediaDurationMs,
			Status:           "sent",
			ExpiresAtMs:      expMs,
			CreatedAtMs:      createdAt.UnixMilli(),
		}
	}

	if h.Hub != nil {
		h.Hub.SendToAccount(req.RecipientID, map[string]any{
			"type":    "message.new",
			"message": dto,
		})
		if h.Hub.IsOnline(req.RecipientID) {
			dto.Status = "delivered"
			if h.DB != nil {
				dCtx, dCancel := context.WithTimeout(context.Background(), 2*time.Second)
				dTx, dErr := h.DB.BeginTx(dCtx, pgx.TxOptions{})
				if dErr == nil {
					_, _ = dTx.Exec(dCtx, "SET LOCAL ROLE telefam_auth_worker")
					_, _ = dTx.Exec(dCtx, `
						UPDATE telefam_messages
						SET status = CASE WHEN status = 'seen' THEN 'seen' ELSE 'delivered' END
						WHERE message_id = $1::uuid
					`, req.MessageID)
					_ = dTx.Commit(dCtx)
				}
				dCancel()
			}
			h.Hub.SendToAccount(accountID, map[string]any{
				"type":            "message.status",
				"conversation_id": req.ConversationID,
				"message_id":      req.MessageID,
				"status":          "delivered",
			})
		} else if h.FCM != nil {
			h.FCM.DispatchDataPush(context.Background(), req.RecipientID, map[string]string{
				"telefam_event":   "message_new",
				"conversation_id": req.ConversationID,
				"message_id":      req.MessageID,
				"sender_id":       accountID,
				"msg_type":        req.MsgType,
			})
		}
	}

	writeJSON(w, http.StatusOK, map[string]any{
		"status":  "ok",
		"message": dto,
	})
}

func (h *ChatHandler) UpdateReceipt(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	accountID, _, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}
	var req ReceiptRequest
	if err := decodeStrictJSON(r, &req); err != nil || !isValidUUID(req.ConversationID) || !isValidUUID(req.MessageID) {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}
	if req.Status != "delivered" && req.Status != "seen" {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	var senderID string
	var notifySeen = req.Status == "delivered"
	if h.DB != nil {
		ctx, cancel := context.WithTimeout(r.Context(), 4*time.Second)
		defer cancel()
		tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{})
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
		defer tx.Rollback(ctx)
		_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_auth_worker")

		var allowReadReceipt bool = true
		_ = tx.QueryRow(ctx, `SELECT read_receipt FROM telefam_privacy_settings WHERE account_id = $1::uuid`, accountID).Scan(&allowReadReceipt)

		effectiveStatus := req.Status
		if req.Status == "seen" {
			if allowReadReceipt {
				notifySeen = true
			} else {
				effectiveStatus = "delivered"
				notifySeen = false
			}
			_, _ = tx.Exec(ctx, `
				UPDATE telefam_conversation_settings SET unread_count = 0, updated_at = NOW()
				WHERE conversation_id = $1::uuid AND account_id = $2::uuid
			`, req.ConversationID, accountID)
		}

		_ = tx.QueryRow(ctx, `
			UPDATE telefam_messages
			SET status = CASE WHEN status = 'seen' THEN 'seen' ELSE $3 END
			WHERE message_id = $1::uuid AND recipient_id = $2::uuid
			RETURNING sender_id::text
		`, req.MessageID, accountID, effectiveStatus).Scan(&senderID)

		_ = tx.Commit(ctx)
	}

	if h.Hub != nil && isValidUUID(senderID) && notifySeen {
		h.Hub.SendToAccount(senderID, map[string]any{
			"type":            "message.status",
			"conversation_id": req.ConversationID,
			"message_id":      req.MessageID,
			"status":          req.Status,
		})
	}
	writeJSON(w, http.StatusOK, map[string]any{"status": "ok"})
}

func (h *ChatHandler) ConsumeViewOnce(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	accountID, _, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}
	var req ConsumeViewOnceRequest
	if err := decodeStrictJSON(r, &req); err != nil || !isValidUUID(req.MessageID) {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	var convID, senderID string
	if h.DB != nil {
		ctx, cancel := context.WithTimeout(r.Context(), 4*time.Second)
		defer cancel()
		tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{})
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
		defer tx.Rollback(ctx)
		_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_auth_worker")

		// Only the receiver can consume & permanently wipe the view-once audio trace
		err = tx.QueryRow(ctx, `
			UPDATE telefam_messages
			SET view_once_consumed = TRUE, ciphertext_blob = '\x', media_url = ''
			WHERE message_id = $1::uuid AND recipient_id = $2::uuid AND msg_type = 'voice_once'
			RETURNING conversation_id::text, sender_id::text
		`, req.MessageID, accountID).Scan(&convID, &senderID)
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusNotFound, "An error has occurred.")
			return
		}
		_ = tx.Commit(ctx)
	}

	if h.Hub != nil && isValidUUID(senderID) {
		h.Hub.SendToAccount(senderID, map[string]any{
			"type":            "voice_once.consumed",
			"conversation_id": convID,
			"message_id":      req.MessageID,
		})
	}
	writeJSON(w, http.StatusOK, map[string]any{"status": "ok"})
}

func (h *ChatHandler) SetDisappearing(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	accountID, deviceFP, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}
	var req DisappearingRequest
	if err := decodeStrictJSON(r, &req); err != nil || !isValidUUID(req.ConversationID) ||
		req.TTLSeconds < 0 || req.TTLSeconds > 31_536_000 {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}
	ctx, cancel := context.WithTimeout(r.Context(), 4*time.Second)
	defer cancel()
	if h.Guard != nil {
		ipFP, _ := h.Engine.HashIPFingerprint(middleware.ExtractClientIP(r), r.UserAgent())
		allowed, riskBlocked := h.Guard.CheckAndScore(ctx, accountID, deviceFP, ipFP, "disappearing")
		if !allowed || riskBlocked {
			middleware.WriteSanitizedError(w, http.StatusTooManyRequests, "Too many requests. Please wait before trying again.")
			return
		}
	}

	var peerID string
	if h.DB != nil {
		tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{})
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
		defer tx.Rollback(ctx)
		_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_api_role")
		_, _ = tx.Exec(ctx, "SELECT set_config('app.current_account_id', $1, true)", accountID)

		err = tx.QueryRow(ctx, `
			UPDATE telefam_conversations
			SET disappearing_ttl_sec = $2
			WHERE conversation_id = $1::uuid AND (user_a = $3::uuid OR user_b = $3::uuid)
			RETURNING CASE WHEN user_a = $3::uuid THEN user_b::text ELSE user_a::text END
		`, req.ConversationID, req.TTLSeconds, accountID).Scan(&peerID)
		if err != nil || tx.Commit(ctx) != nil {
			middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
			return
		}
	}

	if h.Hub != nil && isValidUUID(peerID) {
		h.Hub.SendToAccount(peerID, map[string]any{
			"type":            "conversation.disappearing",
			"conversation_id": req.ConversationID,
			"ttl_seconds":     req.TTLSeconds,
		})
	}
	writeJSON(w, http.StatusOK, map[string]any{"status": "ok", "ttl_seconds": req.TTLSeconds})
}

func (h *ChatHandler) MuteConversation(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	accountID, deviceFP, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}
	var req MuteConversationRequest
	if err := decodeStrictJSON(r, &req); err != nil || !isValidUUID(req.ConversationID) {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}
	ctx, cancel := context.WithTimeout(r.Context(), 4*time.Second)
	defer cancel()
	if h.Guard != nil {
		ipFP, _ := h.Engine.HashIPFingerprint(middleware.ExtractClientIP(r), r.UserAgent())
		allowed, riskBlocked := h.Guard.CheckAndScore(ctx, accountID, deviceFP, ipFP, "mute")
		if !allowed || riskBlocked {
			middleware.WriteSanitizedError(w, http.StatusTooManyRequests, "Too many requests. Please wait before trying again.")
			return
		}
	}

	if h.DB != nil {
		tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{})
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
		defer tx.Rollback(ctx)
		_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_api_role")
		_, _ = tx.Exec(ctx, "SELECT set_config('app.current_account_id', $1, true)", accountID)

		var mutedUntil *time.Time
		if req.MutedUntilMs > 0 {
			t := time.UnixMilli(req.MutedUntilMs).UTC()
			mutedUntil = &t
		}
		_, err = tx.Exec(ctx, `
			INSERT INTO telefam_conversation_settings (conversation_id, account_id, muted_until, updated_at)
			VALUES ($1::uuid, $2::uuid, $3, NOW())
			ON CONFLICT (conversation_id, account_id) DO UPDATE SET
				muted_until = EXCLUDED.muted_until,
				updated_at = NOW()
		`, req.ConversationID, accountID, mutedUntil)
		if err != nil || tx.Commit(ctx) != nil {
			middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
			return
		}
	}
	writeJSON(w, http.StatusOK, map[string]any{"status": "ok", "muted_until_ms": req.MutedUntilMs})
}

func (h *ChatHandler) GetSharedMedia(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	accountID, _, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}
	convID := strings.TrimSpace(r.URL.Query().Get("conversation_id"))
	kind := strings.ToLower(strings.TrimSpace(r.URL.Query().Get("kind")))
	if !isValidUUID(convID) || (kind != "media" && kind != "links" && kind != "docs") {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	items := make([]ChatMessageDTO, 0)
	if h.DB != nil {
		ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
		defer cancel()
		tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{AccessMode: pgx.ReadOnly})
		if err == nil {
			defer tx.Rollback(ctx)
			_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_api_role")
			_, _ = tx.Exec(ctx, "SELECT set_config('app.current_account_id', $1, true)", accountID)

			types := []string{"sticker", "gif", "clip"}
			if kind == "links" {
				types = []string{"text"}
			} else if kind == "docs" {
				types = []string{"voice"}
			}

			rows, qerr := tx.Query(ctx, `
				SELECT m.message_id::text, m.conversation_id::text, m.seq_id,
				       m.sender_id::text, m.recipient_id::text, m.msg_type, m.e2ee_protocol,
				       m.ciphertext_blob, m.media_url, m.media_duration_ms, m.status,
				       EXTRACT(EPOCH FROM m.created_at)::bigint * 1000
				FROM telefam_messages m
				JOIN telefam_conversations c ON c.conversation_id = m.conversation_id
				WHERE m.conversation_id = $1::uuid
				  AND m.msg_type = ANY($2)
				  AND (m.expires_at IS NULL OR m.expires_at > NOW())
				  AND ((c.user_a = $3::uuid AND m.deleted_for_a = FALSE) OR (c.user_b = $3::uuid AND m.deleted_for_b = FALSE))
				ORDER BY m.seq_id DESC
				LIMIT 50
			`, convID, types, accountID)
			if qerr == nil {
				for rows.Next() {
					var m ChatMessageDTO
					var ct []byte
					if rows.Scan(
						&m.MessageID, &m.ConversationID, &m.SeqID,
						&m.SenderID, &m.RecipientID, &m.MsgType, &m.E2EEProtocol,
						&ct, &m.MediaURL, &m.MediaDurationMs, &m.Status, &m.CreatedAtMs,
					) == nil {
						m.CiphertextB64 = base64.StdEncoding.EncodeToString(ct)
						items = append(items, m)
					}
				}
				rows.Close()
			}
		}
	}
	writeJSON(w, http.StatusOK, map[string]any{"status": "ok", "items": items})
}

func (h *ChatHandler) ReactToMessage(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	accountID, deviceFP, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}
	var req ReactMessageRequest
	if err := decodeStrictJSON(r, &req); err != nil || !isValidUUID(req.ConversationID) || !isValidUUID(req.MessageID) {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}
	req.ReactionKey = strings.ToLower(strings.TrimSpace(req.ReactionKey))
	if req.ReactionKey != "" && !isValidReactionKey(req.ReactionKey) {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	ctx, cancel := context.WithTimeout(r.Context(), 4*time.Second)
	defer cancel()
	if h.Guard != nil {
		ipFP, _ := h.Engine.HashIPFingerprint(middleware.ExtractClientIP(r), r.UserAgent())
		allowed, riskBlocked := h.Guard.CheckAndScore(ctx, accountID, deviceFP, ipFP, "chat_react")
		if !allowed || riskBlocked {
			middleware.WriteSanitizedError(w, http.StatusTooManyRequests, "Too many requests. Please wait before trying again.")
			return
		}
	}

	reactions := make([]MessageReactionDTO, 0)
	var peerID string
	if h.DB != nil {
		tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{})
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
		defer tx.Rollback(ctx)
		_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_auth_worker")

		err = tx.QueryRow(ctx, `
			SELECT CASE WHEN c.user_a = $2::uuid THEN c.user_b::text ELSE c.user_a::text END
			FROM telefam_messages m
			JOIN telefam_conversations c ON c.conversation_id = m.conversation_id
			WHERE m.message_id = $1::uuid AND m.conversation_id = $3::uuid
			  AND (c.user_a = $2::uuid OR c.user_b = $2::uuid)
		`, req.MessageID, accountID, req.ConversationID).Scan(&peerID)
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusNotFound, "An error has occurred.")
			return
		}

		if req.ReactionKey == "" {
			_, _ = tx.Exec(ctx, `
				DELETE FROM telefam_message_reactions
				WHERE message_id = $1::uuid AND account_id = $2::uuid
			`, req.MessageID, accountID)
		} else {
			_, err = tx.Exec(ctx, `
				INSERT INTO telefam_message_reactions (message_id, conversation_id, account_id, reaction_key, updated_at)
				VALUES ($1::uuid, $2::uuid, $3::uuid, $4, NOW())
				ON CONFLICT (message_id, account_id) DO UPDATE SET
					reaction_key = EXCLUDED.reaction_key,
					updated_at = NOW()
			`, req.MessageID, req.ConversationID, accountID, req.ReactionKey)
			if err != nil {
				middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
				return
			}
		}

		rows, qErr := tx.Query(ctx, `
			SELECT account_id::text, reaction_key, EXTRACT(EPOCH FROM updated_at)::bigint * 1000
			FROM telefam_message_reactions
			WHERE message_id = $1::uuid
			ORDER BY updated_at ASC
		`, req.MessageID)
		if qErr == nil {
			for rows.Next() {
				var rItem MessageReactionDTO
				if rows.Scan(&rItem.UserID, &rItem.ReactionKey, &rItem.UpdatedAtMs) == nil {
					reactions = append(reactions, rItem)
				}
			}
			rows.Close()
		}
		if tx.Commit(ctx) != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
	}

	if h.Hub != nil {
		ev := map[string]any{
			"type":            "message.reaction",
			"conversation_id": req.ConversationID,
			"message_id":      req.MessageID,
			"reactions":       reactions,
		}
		if isValidUUID(peerID) {
			h.Hub.SendToAccount(peerID, ev)
		}
		h.Hub.SendToAccount(accountID, ev)
	}

	writeJSON(w, http.StatusOK, map[string]any{
		"status":    "ok",
		"reactions": reactions,
	})
}

func (h *ChatHandler) EditMessage(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	accountID, deviceFP, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}
	var req EditMessageRequest
	if err := decodeStrictJSON(r, &req); err != nil || !isValidUUID(req.ConversationID) || !isValidUUID(req.MessageID) || !isValidE2EEProtocol(req.E2EEProtocol) {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}
	ctBytes, err := base64.StdEncoding.DecodeString(req.CiphertextB64)
	if err != nil || len(ctBytes) == 0 || len(ctBytes) > 512*1024 {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	ctx, cancel := context.WithTimeout(r.Context(), 4*time.Second)
	defer cancel()
	if h.Guard != nil {
		ipFP, _ := h.Engine.HashIPFingerprint(middleware.ExtractClientIP(r), r.UserAgent())
		allowed, riskBlocked := h.Guard.CheckAndScore(ctx, accountID, deviceFP, ipFP, "chat_edit")
		if !allowed || riskBlocked {
			middleware.WriteSanitizedError(w, http.StatusTooManyRequests, "Too many requests. Please wait before trying again.")
			return
		}
	}

	var recipientID string
	var editedAtMs int64
	if h.DB != nil {
		tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{})
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
		defer tx.Rollback(ctx)
		_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_auth_worker")

		var editedAt time.Time
		err = tx.QueryRow(ctx, `
			UPDATE telefam_messages
			SET ciphertext_blob = $3, e2ee_protocol = $4, edited_at = NOW()
			WHERE message_id = $1::uuid AND conversation_id = $2::uuid
			  AND sender_id = $5::uuid AND msg_type = 'text'
			RETURNING recipient_id::text, edited_at
		`, req.MessageID, req.ConversationID, ctBytes, req.E2EEProtocol, accountID).Scan(&recipientID, &editedAt)
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusNotFound, "An error has occurred.")
			return
		}
		editedAtMs = editedAt.UnixMilli()
		if tx.Commit(ctx) != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
	}

	if h.Hub != nil {
		ev := map[string]any{
			"type":            "message.edited",
			"conversation_id": req.ConversationID,
			"message_id":      req.MessageID,
			"sender_id":       accountID,
			"e2ee_protocol":   req.E2EEProtocol,
			"ciphertext_b64":  req.CiphertextB64,
			"edited_at_ms":    editedAtMs,
		}
		if isValidUUID(recipientID) {
			h.Hub.SendToAccount(recipientID, ev)
		}
		h.Hub.SendToAccount(accountID, ev)
	}

	writeJSON(w, http.StatusOK, map[string]any{
		"status":       "ok",
		"edited_at_ms": editedAtMs,
	})
}

func (h *ChatHandler) PinMessage(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	accountID, deviceFP, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}
	var req PinMessageRequest
	if err := decodeStrictJSON(r, &req); err != nil || !isValidUUID(req.ConversationID) {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}
	req.MessageID = strings.TrimSpace(req.MessageID)
	if req.MessageID != "" && !isValidUUID(req.MessageID) {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	ctx, cancel := context.WithTimeout(r.Context(), 4*time.Second)
	defer cancel()
	if h.Guard != nil {
		ipFP, _ := h.Engine.HashIPFingerprint(middleware.ExtractClientIP(r), r.UserAgent())
		allowed, riskBlocked := h.Guard.CheckAndScore(ctx, accountID, deviceFP, ipFP, "chat_pin")
		if !allowed || riskBlocked {
			middleware.WriteSanitizedError(w, http.StatusTooManyRequests, "Too many requests. Please wait before trying again.")
			return
		}
	}

	var peerID string
	if h.DB != nil {
		tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{})
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
		defer tx.Rollback(ctx)
		_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_auth_worker")

		if req.MessageID != "" {
			var exists bool
			_ = tx.QueryRow(ctx, `
				SELECT EXISTS (
					SELECT 1 FROM telefam_messages
					WHERE message_id = $1::uuid AND conversation_id = $2::uuid
				)
			`, req.MessageID, req.ConversationID).Scan(&exists)
			if !exists {
				middleware.WriteSanitizedError(w, http.StatusNotFound, "An error has occurred.")
				return
			}
			err = tx.QueryRow(ctx, `
				UPDATE telefam_conversations
				SET pinned_message_id = $2::uuid
				WHERE conversation_id = $1::uuid AND (user_a = $3::uuid OR user_b = $3::uuid)
				RETURNING CASE WHEN user_a = $3::uuid THEN user_b::text ELSE user_a::text END
			`, req.ConversationID, req.MessageID, accountID).Scan(&peerID)
		} else {
			err = tx.QueryRow(ctx, `
				UPDATE telefam_conversations
				SET pinned_message_id = NULL
				WHERE conversation_id = $1::uuid AND (user_a = $2::uuid OR user_b = $2::uuid)
				RETURNING CASE WHEN user_a = $2::uuid THEN user_b::text ELSE user_a::text END
			`, req.ConversationID, accountID).Scan(&peerID)
		}
		if err != nil || tx.Commit(ctx) != nil {
			middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
			return
		}
	}

	if h.Hub != nil {
		ev := map[string]any{
			"type":              "conversation.pinned",
			"conversation_id":   req.ConversationID,
			"pinned_message_id": req.MessageID,
		}
		if isValidUUID(peerID) {
			h.Hub.SendToAccount(peerID, ev)
		}
		h.Hub.SendToAccount(accountID, ev)
	}

	writeJSON(w, http.StatusOK, map[string]any{
		"status":            "ok",
		"pinned_message_id": req.MessageID,
	})
}

func (h *ChatHandler) DeleteMessage(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	accountID, deviceFP, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}
	var req DeleteMessageRequest
	if err := decodeStrictJSON(r, &req); err != nil || !isValidUUID(req.ConversationID) || !isValidUUID(req.MessageID) {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}
	req.Scope = strings.ToLower(strings.TrimSpace(req.Scope))
	if req.Scope != "me" && req.Scope != "everyone" {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
	defer cancel()
	if h.Guard != nil {
		ipFP, _ := h.Engine.HashIPFingerprint(middleware.ExtractClientIP(r), r.UserAgent())
		allowed, riskBlocked := h.Guard.CheckAndScore(ctx, accountID, deviceFP, ipFP, "chat_delete")
		if !allowed || riskBlocked {
			middleware.WriteSanitizedError(w, http.StatusTooManyRequests, "Too many requests. Please wait before trying again.")
			return
		}
	}

	var peerID string
	if h.DB != nil {
		tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{})
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
		defer tx.Rollback(ctx)
		_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_auth_worker")

		var userA, userB, senderID string
		err = tx.QueryRow(ctx, `
			SELECT c.user_a::text, c.user_b::text, m.sender_id::text
			FROM telefam_messages m
			JOIN telefam_conversations c ON c.conversation_id = m.conversation_id
			WHERE m.message_id = $1::uuid AND m.conversation_id = $2::uuid
			  AND (c.user_a = $3::uuid OR c.user_b = $3::uuid)
		`, req.MessageID, req.ConversationID, accountID).Scan(&userA, &userB, &senderID)
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusNotFound, "An error has occurred.")
			return
		}
		if userA == accountID {
			peerID = userB
		} else {
			peerID = userA
		}

		if req.Scope == "me" {
			if accountID == userA {
				_, _ = tx.Exec(ctx, `UPDATE telefam_messages SET deleted_for_a = TRUE WHERE message_id = $1::uuid`, req.MessageID)
			} else {
				_, _ = tx.Exec(ctx, `UPDATE telefam_messages SET deleted_for_b = TRUE WHERE message_id = $1::uuid`, req.MessageID)
			}
			_ = tx.Commit(ctx)
			writeJSON(w, http.StatusOK, map[string]any{"status": "ok", "scope": "me"})
			return
		}

		if senderID != accountID {
			middleware.WriteSanitizedError(w, http.StatusForbidden, "An error has occurred.")
			return
		}

		// Delete completely without leaving any deleted watermark
		_, _ = tx.Exec(ctx, `DELETE FROM telefam_messages WHERE message_id = $1::uuid AND sender_id = $2::uuid`, req.MessageID, accountID)
		_, _ = tx.Exec(ctx, `
			UPDATE telefam_conversations
			SET pinned_message_id = CASE WHEN pinned_message_id = $2::uuid THEN NULL ELSE pinned_message_id END
			WHERE conversation_id = $1::uuid
		`, req.ConversationID, req.MessageID)

		var prevID string
		var prevSeq int64
		var prevAt time.Time
		errPrev := tx.QueryRow(ctx, `
			SELECT message_id::text, seq_id, created_at
			FROM telefam_messages
			WHERE conversation_id = $1::uuid
			ORDER BY seq_id DESC
			LIMIT 1
		`, req.ConversationID).Scan(&prevID, &prevSeq, &prevAt)
		if errPrev == nil {
			_, _ = tx.Exec(ctx, `
				UPDATE telefam_conversations
				SET last_message_id = $2::uuid, last_message_seq = $3, last_message_at = $4
				WHERE conversation_id = $1::uuid
			`, req.ConversationID, prevID, prevSeq, prevAt)
		} else {
			_, _ = tx.Exec(ctx, `
				UPDATE telefam_conversations
				SET last_message_id = NULL, last_message_seq = 0
				WHERE conversation_id = $1::uuid
			`, req.ConversationID)
		}

		if tx.Commit(ctx) != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
	}

	if h.Hub != nil {
		ev := map[string]any{
			"type":            "message.deleted",
			"conversation_id": req.ConversationID,
			"message_id":      req.MessageID,
			"scope":           "everyone",
		}
		if isValidUUID(peerID) {
			h.Hub.SendToAccount(peerID, ev)
		}
		h.Hub.SendToAccount(accountID, ev)
	}
	if h.FCM != nil && isValidUUID(peerID) {
		h.FCM.DispatchDataPush(context.Background(), peerID, map[string]string{
			"telefam_event":   "message_unsent",
			"conversation_id": req.ConversationID,
			"message_id":      req.MessageID,
		})
	}

	writeJSON(w, http.StatusOK, map[string]any{"status": "ok", "scope": "everyone"})
}

func (h *ChatHandler) GetPeerPrivacy(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	accountID, _, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}
	peerID := strings.TrimSpace(r.URL.Query().Get("user_id"))
	if !isValidUUID(peerID) {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	allowCopy, allowFwd, allowShot, allowSave := true, true, true, true
	if h.DB != nil {
		ctx, cancel := context.WithTimeout(r.Context(), 3*time.Second)
		defer cancel()
		tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{AccessMode: pgx.ReadOnly})
		if err == nil {
			defer tx.Rollback(ctx)
			_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_auth_worker")
			if blockedEitherWay(ctx, tx, accountID, peerID) {
				middleware.WriteSanitizedError(w, http.StatusForbidden, "An error has occurred.")
				return
			}
			allowCopy, allowFwd, allowShot, allowSave = readPeerPrivacyFlags(ctx, tx, peerID)
		}
	}

	writeJSON(w, http.StatusOK, map[string]any{
		"status":           "ok",
		"user_id":          peerID,
		"allow_copy":       allowCopy,
		"allow_forward":    allowFwd,
		"allow_screenshot": allowShot,
		"allow_save_media": allowSave,
	})
}

func readPeerPrivacyFlags(ctx context.Context, tx pgx.Tx, peerID string) (bool, bool, bool, bool) {
	allowCopy, allowFwd, allowShot, allowSave := true, true, true, true
	var copyOpt, fwdOpt, shotOpt, saveOpt string
	err := tx.QueryRow(ctx, `
		SELECT copy_message, forward_message, who_can_screenshot, save_media
		FROM telefam_privacy_settings
		WHERE account_id = $1::uuid
	`, peerID).Scan(&copyOpt, &fwdOpt, &shotOpt, &saveOpt)
	if err == nil {
		allowCopy = copyOpt != "no_one"
		allowFwd = fwdOpt != "no_one"
		allowShot = shotOpt != "no_one"
		allowSave = saveOpt != "no_one"
	}
	return allowCopy, allowFwd, allowShot, allowSave
}

func isValidReactionKey(key string) bool {
	if len(key) == 0 || len(key) > 32 {
		return false
	}
	for i := 0; i < len(key); i++ {
		c := key[i]
		if !((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_') {
			return false
		}
	}
	return true
}

func blockedEitherWay(ctx context.Context, tx pgx.Tx, a, b string) bool {
	var exists bool
	_ = tx.QueryRow(ctx, `
		SELECT EXISTS (
			SELECT 1 FROM telefam_user_blocks
			WHERE (blocker_id = $1::uuid AND blocked_id = $2::uuid)
			   OR (blocker_id = $2::uuid AND blocked_id = $1::uuid)
		)
	`, a, b).Scan(&exists)
	return exists
}

func canSendMessageByPrivacy(ctx context.Context, tx pgx.Tx, senderID, recipientID string) bool {
	var allowNonContacts bool = true
	_ = tx.QueryRow(ctx, `
		SELECT message_request FROM telefam_privacy_settings WHERE account_id = $1::uuid
	`, recipientID).Scan(&allowNonContacts)
	if allowNonContacts {
		return true
	}
	var isContact bool
	_ = tx.QueryRow(ctx, `
		SELECT EXISTS (
			SELECT 1 FROM telefam_follows
			WHERE (follower_id = $1::uuid AND followee_id = $2::uuid)
			   OR (follower_id = $2::uuid AND followee_id = $1::uuid)
		)
	`, senderID, recipientID).Scan(&isContact)
	return isContact
}

func isValidMsgType(v string) bool {
	switch v {
	case "text", "sticker", "gif", "clip", "voice", "voice_once", "system":
		return true
	default:
		return false
	}
}

func isValidE2EEProtocol(v string) bool {
	return v == "signal_prekey" || v == "signal_whisper" || v == "sealed_envelope"
}
