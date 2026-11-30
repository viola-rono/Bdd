package handler

import (
	"bytes"
	"context"
	"encoding/json"
	"net/http"
	"os"
	"strings"
	"time"

	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgxpool"
	"google.golang.org/api/option"
	htransport "google.golang.org/api/transport/http"
	"telefam.company/backend/internal/cgo"
	"telefam.company/backend/internal/middleware"
)

type FCMHandler struct {
	Engine *cgo.Engine
	DB     *pgxpool.Pool
	Guard  *RateGuard
	Hub    *WSHub
}

type RegisterFcmRequest struct {
	Token string `json:"token"`
}

type FcmStatusResponse struct {
	Status         string `json:"status"`
	SecurityLocked bool   `json:"security_locked"`
}

func (h *FCMHandler) RegisterToken(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	accountID, deviceFP, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}
	var req RegisterFcmRequest
	if err := decodeStrictJSON(r, &req); err != nil {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}
	token := strings.TrimSpace(req.Token)
	if len(token) < 20 || len(token) > 512 {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
	defer cancel()

	if h.Guard != nil {
		ipFP, _ := h.Engine.HashIPFingerprint(middleware.ExtractClientIP(r), r.UserAgent())
		allowed, riskBlocked := h.Guard.CheckAndScore(ctx, accountID, deviceFP, ipFP, "fcm")
		if !allowed || riskBlocked {
			middleware.WriteSanitizedError(w, http.StatusTooManyRequests, "Too many requests. Please wait before trying again.")
			return
		}
	}

	sealed, err := h.Engine.SealAtRest([]byte(token), []byte("fcm:"+accountID+":"+deviceFP))
	if err != nil {
		middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
		return
	}
	tokenHash, _ := h.Engine.ComputeLinkDigest("fcm:"+accountID, token)

	locked := false
	if h.DB != nil {
		tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{})
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
		defer tx.Rollback(ctx)
		_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_api_role")
		_, _ = tx.Exec(ctx, "SELECT set_config('app.current_account_id', $1, true)", accountID)
		_, _ = tx.Exec(ctx, "SELECT set_config('app.current_device_fp', $1, true)", deviceFP)

		_, err = tx.Exec(ctx, `
			INSERT INTO telefam_fcm_tokens (account_id, device_fingerprint, encrypted_fcm_token, token_hash, updated_at)
			VALUES ($1::uuid, $2, $3, $4, NOW())
			ON CONFLICT (account_id, device_fingerprint) DO UPDATE SET
				encrypted_fcm_token = EXCLUDED.encrypted_fcm_token,
				token_hash = EXCLUDED.token_hash,
				updated_at = NOW()
		`, accountID, deviceFP, sealed, tokenHash)
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
			return
		}
		_ = tx.QueryRow(ctx, `
			SELECT security_locked AND (locked_until IS NULL OR locked_until > NOW())
			FROM telefam_fcm_tokens
			WHERE account_id = $1::uuid AND device_fingerprint = $2
		`, accountID, deviceFP).Scan(&locked)
		if tx.Commit(ctx) != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
	}

	writeJSON(w, http.StatusOK, FcmStatusResponse{
		Status:         "ok",
		SecurityLocked: locked,
	})
}

func (h *FCMHandler) TriggerSecurityLockout(ctx context.Context, accountID, deviceFP, reason string, duration time.Duration) {
	if h.DB == nil || h.Engine == nil || !isValidUUID(accountID) {
		return
	}
	tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{})
	if err != nil {
		return
	}
	defer tx.Rollback(ctx)
	_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_auth_worker")
	lockedUntil := time.Now().UTC().Add(duration)
	_, _ = tx.Exec(ctx, `
		UPDATE telefam_fcm_tokens
		SET security_locked = TRUE, lock_reason = $3, locked_until = $4, updated_at = NOW()
		WHERE account_id = $1::uuid AND ($2 = '' OR device_fingerprint = $2)
	`, accountID, deviceFP, reason, lockedUntil)
	_, _ = tx.Exec(ctx, `
		UPDATE telefam_sessions SET revoked = TRUE
		WHERE account_id = $1::uuid AND ($2 = '' OR device_fingerprint = $2)
	`, accountID, deviceFP)
	_ = tx.Commit(ctx)

	if h.Hub != nil {
		h.Hub.SendToAccount(accountID, map[string]any{
			"type":   "security.lockout",
			"reason": "security_lockout",
		})
	}
	h.DispatchDataPush(ctx, accountID, map[string]string{
		"telefam_event": "security_lockout",
		"lock_until":    lockedUntil.Format(time.RFC3339),
	})
}

func (h *FCMHandler) DispatchDataPush(ctx context.Context, recipientAccountID string, data map[string]string) {
	if h.DB == nil || h.Engine == nil {
		return
	}
	projectID := strings.TrimSpace(os.Getenv("TELEFAM_FCM_PROJECT_ID"))
	credsJSON := strings.TrimSpace(os.Getenv("TELEFAM_FCM_SERVICE_ACCOUNT_JSON"))
	if projectID == "" || credsJSON == "" {
		return
	}

	tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{AccessMode: pgx.ReadOnly})
	if err != nil {
		return
	}
	defer tx.Rollback(ctx)
	_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_auth_worker")

	rows, err := tx.Query(ctx, `
		SELECT device_fingerprint, encrypted_fcm_token
		FROM telefam_fcm_tokens
		WHERE account_id = $1::uuid
	`, recipientAccountID)
	if err != nil {
		return
	}
	var tokens []string
	for rows.Next() {
		var devFP string
		var sealed []byte
		if rows.Scan(&devFP, &sealed) == nil {
			plain, err := h.Engine.OpenAtRest(sealed, []byte("fcm:"+recipientAccountID+":"+devFP))
			if err == nil && len(plain) > 0 {
				tokens = append(tokens, string(plain))
				cgo.SecureZero(plain)
			}
		}
	}
	rows.Close()

	if len(tokens) == 0 {
		return
	}

	httpClient, _, err := htransport.NewClient(
		ctx,
		option.WithCredentialsJSON([]byte(credsJSON)),
		option.WithScopes("https://www.googleapis.com/auth/firebase.messaging"),
	)
	if err != nil {
		return
	}

	endpoint := "https://fcm.googleapis.com/v1/projects/" + projectID + "/messages:send"
	for _, tok := range tokens {
		body := map[string]any{
			"message": map[string]any{
				"token": tok,
				"data":  data,
				"android": map[string]any{
					"priority": "high",
				},
			},
		}
		raw, _ := json.Marshal(body)
		req, err := http.NewRequestWithContext(ctx, http.MethodPost, endpoint, bytes.NewReader(raw))
		if err != nil {
			continue
		}
		req.Header.Set("Content-Type", "application/json")
		resp, err := httpClient.Do(req)
		if err == nil {
			_ = resp.Body.Close()
		}
	}
}
