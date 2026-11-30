package handler

import (
	"context"
	"net/http"
	"strings"
	"time"

	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgxpool"
	"telefam.company/backend/internal/cgo"
	"telefam.company/backend/internal/middleware"
)

type PreferencesHandler struct {
	Engine *cgo.Engine
	DB     *pgxpool.Pool
	Guard  *RateGuard
	Hub    *WSHub
}

type PrivacySettingsDTO struct {
	Status           string `json:"status,omitempty"`
	WhoCanScreenshot string `json:"who_can_screenshot"`
	OnlineIndicators string `json:"online_indicators"`
	TypingIndicators string `json:"typing_indicators"`
	ReadReceipt      bool   `json:"read_receipt"`
	ForwardMessage   string `json:"forward_message"`
	CopyMessage      string `json:"copy_message"`
	SaveMedia        string `json:"save_media"`
	MessageRequest   bool   `json:"message_request"`
	AllowCalls       string `json:"allow_calls"`
}

type ChatThemeDTO struct {
	Status    string `json:"status,omitempty"`
	ThemeID   string `json:"theme_id"`
	ColorMode string `json:"color_mode"`
}

func defaultPrivacySettings() PrivacySettingsDTO {
	return PrivacySettingsDTO{
		Status:           "ok",
		WhoCanScreenshot: "anyone",
		OnlineIndicators: "anyone",
		TypingIndicators: "anyone",
		ReadReceipt:      true,
		ForwardMessage:   "anyone",
		CopyMessage:      "anyone",
		SaveMedia:        "anyone",
		MessageRequest:   true,
		AllowCalls:       "anyone",
	}
}

func isValidPrivacyScope(v string) bool {
	return v == "anyone" || v == "no_one"
}

func isValidChatThemeID(v string) bool {
	switch v {
	case "classic_home", "spring_meadow", "winter_frost", "ocean_reef",
		"scholar_chalk", "dusk_blossom", "velvet_neon", "festive_hearth", "retro_arcade":
		return true
	default:
		return false
	}
}

func isValidColorMode(v string) bool {
	return v == "system" || v == "light" || v == "dark"
}

func (h *PreferencesHandler) PrivacySettings(w http.ResponseWriter, r *http.Request) {
	switch r.Method {
	case http.MethodGet:
		h.getPrivacySettings(w, r)
	case http.MethodPost:
		h.updatePrivacySettings(w, r)
	default:
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
	}
}

func (h *PreferencesHandler) ChatTheme(w http.ResponseWriter, r *http.Request) {
	switch r.Method {
	case http.MethodGet:
		h.getChatTheme(w, r)
	case http.MethodPost:
		h.updateChatTheme(w, r)
	default:
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
	}
}

func (h *PreferencesHandler) getPrivacySettings(w http.ResponseWriter, r *http.Request) {
	accountID, _, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}

	resp := defaultPrivacySettings()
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

		var screenshot, online, typing, forward, copyMsg, saveMedia, calls string
		var readReceipt, msgRequest bool
		err = tx.QueryRow(ctx, `
			SELECT who_can_screenshot, online_indicators, typing_indicators,
			       read_receipt, forward_message, copy_message, save_media,
			       message_request, allow_calls
			FROM telefam_privacy_settings
			WHERE account_id = $1::uuid
		`, accountID).Scan(
			&screenshot, &online, &typing,
			&readReceipt, &forward, &copyMsg, &saveMedia,
			&msgRequest, &calls,
		)
		if err == nil {
			resp.WhoCanScreenshot = screenshot
			resp.OnlineIndicators = online
			resp.TypingIndicators = typing
			resp.ReadReceipt = readReceipt
			resp.ForwardMessage = forward
			resp.CopyMessage = copyMsg
			resp.SaveMedia = saveMedia
			resp.MessageRequest = msgRequest
			resp.AllowCalls = calls
		} else if err != pgx.ErrNoRows {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
	}

	writeJSON(w, http.StatusOK, resp)
}

func (h *PreferencesHandler) updatePrivacySettings(w http.ResponseWriter, r *http.Request) {
	accountID, deviceFP, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}

	var req PrivacySettingsDTO
	if err := decodeStrictJSON(r, &req); err != nil {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	req.WhoCanScreenshot = strings.ToLower(strings.TrimSpace(req.WhoCanScreenshot))
	req.OnlineIndicators = strings.ToLower(strings.TrimSpace(req.OnlineIndicators))
	req.TypingIndicators = strings.ToLower(strings.TrimSpace(req.TypingIndicators))
	req.ForwardMessage = strings.ToLower(strings.TrimSpace(req.ForwardMessage))
	req.CopyMessage = strings.ToLower(strings.TrimSpace(req.CopyMessage))
	req.SaveMedia = strings.ToLower(strings.TrimSpace(req.SaveMedia))
	req.AllowCalls = strings.ToLower(strings.TrimSpace(req.AllowCalls))

	if !isValidPrivacyScope(req.WhoCanScreenshot) ||
		!isValidPrivacyScope(req.OnlineIndicators) ||
		!isValidPrivacyScope(req.TypingIndicators) ||
		!isValidPrivacyScope(req.ForwardMessage) ||
		!isValidPrivacyScope(req.CopyMessage) ||
		!isValidPrivacyScope(req.SaveMedia) ||
		!isValidPrivacyScope(req.AllowCalls) {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
	defer cancel()

	if h.Guard != nil {
		ipFP, _ := h.Engine.HashIPFingerprint(middleware.ExtractClientIP(r), r.UserAgent())
		allowed, riskBlocked := h.Guard.CheckAndScore(ctx, accountID, deviceFP, ipFP, "privacy")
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
			INSERT INTO telefam_privacy_settings (
				account_id, who_can_screenshot, online_indicators, typing_indicators,
				read_receipt, forward_message, copy_message, save_media,
				message_request, allow_calls, updated_at
			)
			VALUES ($1::uuid, $2, $3, $4, $5, $6, $7, $8, $9, $10, NOW())
			ON CONFLICT (account_id) DO UPDATE SET
				who_can_screenshot = EXCLUDED.who_can_screenshot,
				online_indicators = EXCLUDED.online_indicators,
				typing_indicators = EXCLUDED.typing_indicators,
				read_receipt = EXCLUDED.read_receipt,
				forward_message = EXCLUDED.forward_message,
				copy_message = EXCLUDED.copy_message,
				save_media = EXCLUDED.save_media,
				message_request = EXCLUDED.message_request,
				allow_calls = EXCLUDED.allow_calls,
				updated_at = NOW()
		`, accountID,
			req.WhoCanScreenshot, req.OnlineIndicators, req.TypingIndicators,
			req.ReadReceipt, req.ForwardMessage, req.CopyMessage, req.SaveMedia,
			req.MessageRequest, req.AllowCalls,
		)
		if err != nil || tx.Commit(ctx) != nil {
			middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
			return
		}
	}

	if h.Hub != nil {
		h.broadcastPrivacyUpdate(accountID, req)
	}

	req.Status = "ok"
	writeJSON(w, http.StatusOK, req)
}

func (h *PreferencesHandler) broadcastPrivacyUpdate(accountID string, req PrivacySettingsDTO) {
	if h.Hub == nil || h.DB == nil {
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

	allowOnline := req.OnlineIndicators != "no_one"
	for rows.Next() {
		var peerID string
		if rows.Scan(&peerID) == nil && isValidUUID(peerID) {
			h.Hub.SendToAccount(peerID, map[string]any{
				"type":             "privacy.updated",
				"peer_user_id":     accountID,
				"allow_copy":       req.CopyMessage != "no_one",
				"allow_forward":    req.ForwardMessage != "no_one",
				"allow_screenshot": req.WhoCanScreenshot != "no_one",
				"allow_save_media": req.SaveMedia != "no_one",
			})
			h.Hub.SendToAccount(peerID, map[string]any{
				"type":         "presence.update",
				"user_id":      accountID,
				"online":       allowOnline && h.Hub.IsOnline(accountID),
				"last_seen_ms": time.Now().UnixMilli(),
			})
		}
	}
}

func (h *PreferencesHandler) getChatTheme(w http.ResponseWriter, r *http.Request) {
	accountID, _, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}

	resp := ChatThemeDTO{
		Status:    "ok",
		ThemeID:   "classic_home",
		ColorMode: "system",
	}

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

		var themeID, colorMode string
		err = tx.QueryRow(ctx, `
			SELECT theme_id, color_mode
			FROM telefam_chat_themes
			WHERE account_id = $1::uuid
		`, accountID).Scan(&themeID, &colorMode)
		if err == nil {
			resp.ThemeID = themeID
			resp.ColorMode = colorMode
		} else if err != pgx.ErrNoRows {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
	}

	writeJSON(w, http.StatusOK, resp)
}

func (h *PreferencesHandler) updateChatTheme(w http.ResponseWriter, r *http.Request) {
	accountID, deviceFP, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}

	var req ChatThemeDTO
	if err := decodeStrictJSON(r, &req); err != nil {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	req.ThemeID = strings.ToLower(strings.TrimSpace(req.ThemeID))
	req.ColorMode = strings.ToLower(strings.TrimSpace(req.ColorMode))
	if req.ColorMode == "" {
		req.ColorMode = "system"
	}
	if !isValidChatThemeID(req.ThemeID) || !isValidColorMode(req.ColorMode) {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
	defer cancel()

	if h.Guard != nil {
		ipFP, _ := h.Engine.HashIPFingerprint(middleware.ExtractClientIP(r), r.UserAgent())
		allowed, riskBlocked := h.Guard.CheckAndScore(ctx, accountID, deviceFP, ipFP, "theme")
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
			INSERT INTO telefam_chat_themes (account_id, theme_id, color_mode, updated_at)
			VALUES ($1::uuid, $2, $3, NOW())
			ON CONFLICT (account_id) DO UPDATE SET
				theme_id = EXCLUDED.theme_id,
				color_mode = EXCLUDED.color_mode,
				updated_at = NOW()
		`, accountID, req.ThemeID, req.ColorMode)
		if err != nil || tx.Commit(ctx) != nil {
			middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
			return
		}
	}

	req.Status = "ok"
	writeJSON(w, http.StatusOK, req)
}
