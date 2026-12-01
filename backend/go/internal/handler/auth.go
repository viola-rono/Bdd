package handler

import (
	"context"
	"crypto/rand"
	"crypto/subtle"
	"encoding/base64"
	"encoding/hex"
	"encoding/json"
	"fmt"
	"net/http"
	"net/mail"
	"strconv"
	"strings"
	"time"

	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgxpool"
	"google.golang.org/api/idtoken"
	"telefam.company/backend/internal/cgo"
	"telefam.company/backend/internal/middleware"
)

type AuthHandler struct {
	Engine         *cgo.Engine
	DB             *pgxpool.Pool
	GoogleClientID string
	PublicBaseURL  string
}

type HardwarePayload struct {
	DeviceName   string `json:"device_name"`
	Model        string `json:"model"`
	Manufacturer string `json:"manufacturer"`
	Hardware     string `json:"hardware"`
	Board        string `json:"board"`
	ImeiDigest   string `json:"imei_digest"`
	AndroidID    string `json:"android_id"`
}

type SendOtpRequest struct {
	Email             string          `json:"email"`
	ClientFingerprint string          `json:"client_fingerprint"`
	Hardware          HardwarePayload `json:"hardware"`
}

type SendOtpResponse struct {
	Status          string `json:"status"`
	CooldownSeconds int32  `json:"cooldown_seconds"`
	Stage           int32  `json:"stage"`
}

type VerifyOtpRequest struct {
	Email             string          `json:"email"`
	Otp               string          `json:"otp"`
	ClientFingerprint string          `json:"client_fingerprint"`
	Hardware          HardwarePayload `json:"hardware"`
}

type GoogleAuthRequest struct {
	IDToken           string          `json:"id_token"`
	ClientFingerprint string          `json:"client_fingerprint"`
	Hardware          HardwarePayload `json:"hardware"`
}

type RefreshTokenRequest struct {
	RefreshToken string `json:"refresh_token"`
}

type AuthSessionResponse struct {
	Status            string `json:"status"`
	AccessToken       string `json:"access_token"`
	RefreshToken      string `json:"refresh_token"`
	ExpiresInSec      int64  `json:"expires_in_sec"`
	ProfileCompleted  bool   `json:"profile_completed"`
	DeviceFingerprint string `json:"device_fingerprint"`
}

type LinkVerifyResponse struct {
	Status            string `json:"status"`
	ProfileCompleted  bool   `json:"profile_completed"`
	AccessToken       string `json:"access_token,omitempty"`
	RefreshToken      string `json:"refresh_token,omitempty"`
	ExpiresInSec      int64  `json:"expires_in_sec,omitempty"`
	DeviceFingerprint string `json:"device_fingerprint,omitempty"`
}

func decodeStrictJSON(r *http.Request, dst any) error {
	dec := json.NewDecoder(r.Body)
	dec.DisallowUnknownFields()
	return dec.Decode(dst)
}

func isValidHex64(s string) bool {
	if len(s) != 64 {
		return false
	}
	for i := 0; i < len(s); i++ {
		c := s[i]
		if !((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F')) {
			return false
		}
	}
	return true
}

func isSixDigits(s string) bool {
	if len(s) != 6 {
		return false
	}
	for i := 0; i < 6; i++ {
		if s[i] < '0' || s[i] > '9' {
			return false
		}
	}
	return true
}

func AuthenticateBearer(r *http.Request, engine *cgo.Engine, db *pgxpool.Pool) (string, string, bool) {
	if engine == nil {
		return "", "", false
	}
	authz := strings.TrimSpace(r.Header.Get("Authorization"))
	if !strings.HasPrefix(authz, "Bearer ") {
		return "", "", false
	}
	rawToken := strings.TrimSpace(strings.TrimPrefix(authz, "Bearer "))
	if len(rawToken) < 32 {
		return "", "", false
	}
	deviceFP := strings.ToLower(strings.TrimSpace(r.Header.Get("X-Telefam-Device-FP")))
	if !isValidHex64(deviceFP) {
		return "", "", false
	}

	sealed, err := base64.RawURLEncoding.DecodeString(rawToken)
	if err != nil || len(sealed) < 28 {
		return "", "", false
	}
	plain, err := engine.OpenAtRest(sealed, []byte("access_token:v1"))
	if err != nil {
		return "", "", false
	}
	parts := strings.Split(string(plain), "|")
	if len(parts) != 3 {
		return "", "", false
	}
	accountID := parts[0]
	boundDeviceFP := strings.ToLower(parts[1])
	expUnix, err := strconv.ParseInt(parts[2], 10, 64)
	if err != nil || !isValidUUID(accountID) || !isValidHex64(boundDeviceFP) {
		return "", "", false
	}
	if subtle.ConstantTimeCompare([]byte(boundDeviceFP), []byte(deviceFP)) != 1 {
		return "", "", false
	}
	if time.Now().Unix() > expUnix {
		return "", "", false
	}

	if db != nil {
		ctx, cancel := context.WithTimeout(r.Context(), 3*time.Second)
		defer cancel()
		tx, err := db.BeginTx(ctx, pgx.TxOptions{AccessMode: pgx.ReadOnly})
		if err != nil {
			return "", "", false
		}
		defer tx.Rollback(ctx)
		if _, err := tx.Exec(ctx, "SET LOCAL ROLE telefam_auth_worker"); err != nil {
			return "", "", false
		}
		var active bool
		err = tx.QueryRow(ctx, `
			SELECT EXISTS (
				SELECT 1 FROM telefam_sessions
				WHERE access_token_digest = encode(digest($1, 'sha256'), 'hex')
				  AND account_id = $2::uuid
				  AND device_fingerprint = $3
				  AND revoked = FALSE
				  AND expires_at > NOW()
			)
		`, rawToken, accountID, deviceFP).Scan(&active)
		if err != nil || !active {
			return "", "", false
		}
	}

	return accountID, deviceFP, true
}

func (h *AuthHandler) computeFingerprints(r *http.Request, hw HardwarePayload) (string, string, error) {
	devFp, err := h.Engine.HashDeviceFingerprint(
		hw.DeviceName, hw.Model, hw.Manufacturer, hw.Hardware, hw.Board, hw.ImeiDigest, hw.AndroidID,
	)
	if err != nil {
		return "", "", err
	}
	ipFp, err := h.Engine.HashIPFingerprint(middleware.ExtractClientIP(r), r.UserAgent())
	if err != nil {
		return "", "", err
	}
	return devFp, ipFp, nil
}

func (h *AuthHandler) issueSessionTokens(
	ctx context.Context,
	tx pgx.Tx,
	accountID, devFp, ipFp string,
) (string, string, error) {
	expUnix := time.Now().Add(15 * time.Minute).Unix()
	tokenPayload := fmt.Sprintf("%s|%s|%d", accountID, strings.ToLower(devFp), expUnix)
	sealedAccess, err := h.Engine.SealAtRest([]byte(tokenPayload), []byte("access_token:v1"))
	if err != nil {
		return "", "", err
	}
	accessToken := base64.RawURLEncoding.EncodeToString(sealedAccess)

	refreshRaw := make([]byte, 48)
	if _, err := rand.Read(refreshRaw); err != nil {
		return "", "", err
	}
	refreshToken := hex.EncodeToString(refreshRaw)

	encBlob, err := h.Engine.SealAtRest([]byte(accountID+"|"+devFp), []byte("session:v1"))
	if err != nil {
		return "", "", err
	}

	_, err = tx.Exec(ctx, `
		INSERT INTO telefam_sessions (
			account_id, device_fingerprint, ip_fingerprint,
			access_token_digest, refresh_token_digest, encrypted_session_blob, expires_at
		)
		VALUES (
			$1::uuid, $2, $3,
			encode(digest($4, 'sha256'), 'hex'),
			encode(digest($5, 'sha256'), 'hex'),
			$6, NOW() + INTERVAL '30 days'
		)
	`, accountID, strings.ToLower(devFp), ipFp, accessToken, refreshToken, encBlob)
	if err != nil {
		return "", "", err
	}
	return accessToken, refreshToken, nil
}

func (h *AuthHandler) SendOTP(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	var req SendOtpRequest
	if err := decodeStrictJSON(r, &req); err != nil {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	addr, err := mail.ParseAddress(strings.TrimSpace(req.Email))
	if err != nil || addr.Address == "" {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "Please enter a valid email address.")
		return
	}
	normEmail := strings.ToLower(strings.TrimSpace(addr.Address))

	devFp, ipFp, err := h.computeFingerprints(r, req.Hardware)
	if err != nil {
		middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
		return
	}

	cooldown := h.Engine.CheckAndAdvanceCooldown(normEmail, devFp, ipFp)
	if !cooldown.Allowed {
		middleware.WriteSanitizedError(w, http.StatusTooManyRequests, "Too many requests. Please wait before trying again.")
		return
	}

	challenge, err := h.Engine.GenerateOtpChallenge(normEmail, devFp, ipFp)
	if err != nil {
		middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
		return
	}

	ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
	defer cancel()

	if err := h.persistOtpChallenge(ctx, normEmail, devFp, ipFp, req.Hardware, challenge); err != nil {
		middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
		return
	}

	writeJSON(w, http.StatusOK, SendOtpResponse{
		Status:          "sent",
		CooldownSeconds: cooldown.NextCooldownSec,
		Stage:           cooldown.Stage,
	})
}

func (h *AuthHandler) VerifyOTP(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	var req VerifyOtpRequest
	if err := decodeStrictJSON(r, &req); err != nil {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	addr, err := mail.ParseAddress(strings.TrimSpace(req.Email))
	otp := strings.TrimSpace(req.Otp)
	if err != nil || addr.Address == "" || !isSixDigits(otp) {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}
	normEmail := strings.ToLower(strings.TrimSpace(addr.Address))

	devFp, ipFp, err := h.computeFingerprints(r, req.Hardware)
	if err != nil {
		middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
		return
	}

	ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
	defer cancel()

	session, ok := h.verifyAndIssueSession(ctx, normEmail, otp, devFp, ipFp)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}
	writeJSON(w, http.StatusOK, session)
}

func (h *AuthHandler) VerifyLink(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	token := strings.ToLower(strings.TrimSpace(r.URL.Query().Get("token")))
	addr, err := mail.ParseAddress(strings.TrimSpace(r.URL.Query().Get("email")))
	if !isValidHex64(token) || err != nil || addr.Address == "" {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}
	normEmail := strings.ToLower(strings.TrimSpace(addr.Address))

	if h.DB == nil {
		middleware.WriteSanitizedError(w, http.StatusServiceUnavailable, "An error has occurred. Please try again.")
		return
	}

	linkDigest, err := h.Engine.ComputeLinkDigest(normEmail, token)
	if err != nil || !isValidHex64(linkDigest) {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}

	ipFp, err := h.Engine.HashIPFingerprint(middleware.ExtractClientIP(r), r.UserAgent())
	if err != nil {
		middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
		return
	}

	ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
	defer cancel()

	tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{})
	if err != nil {
		middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
		return
	}
	defer tx.Rollback(ctx)

	if _, err := tx.Exec(ctx, "SET LOCAL ROLE telefam_auth_worker"); err != nil {
		middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
		return
	}
	if _, err := tx.Exec(ctx, "SELECT set_config('app.current_link_digest', $1, true)", linkDigest); err != nil {
		middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
		return
	}

	var challengeID, accountID, boundDevFp string
	var profileCompleted bool
	err = tx.QueryRow(ctx, `
		SELECT c.challenge_id::text, c.account_id::text, c.device_fingerprint, a.profile_completed
		FROM telefam_otp_challenges c
		JOIN telefam_accounts a ON a.account_id = c.account_id
		WHERE c.link_digest_hex = $1
		  AND a.email_blind_index = encode(digest($2, 'sha256'), 'hex')
		  AND c.consumed = FALSE
		  AND c.expires_at > NOW()
		LIMIT 1
	`, linkDigest, normEmail).Scan(&challengeID, &accountID, &boundDevFp, &profileCompleted)
	if err != nil {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}

	if _, err := tx.Exec(ctx, `UPDATE telefam_otp_challenges SET consumed = TRUE WHERE challenge_id = $1::uuid`, challengeID); err != nil {
		middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
		return
	}
	if _, err := tx.Exec(ctx, `UPDATE telefam_accounts SET email_verified = TRUE, updated_at = NOW() WHERE account_id = $1::uuid`, accountID); err != nil {
		middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
		return
	}

	resp := LinkVerifyResponse{
		Status:           "verified",
		ProfileCompleted: profileCompleted,
	}

	callerDevFp := strings.ToLower(strings.TrimSpace(r.Header.Get("X-Telefam-Device-FP")))
	if isValidHex64(callerDevFp) && subtle.ConstantTimeCompare([]byte(callerDevFp), []byte(strings.ToLower(boundDevFp))) == 1 {
		access, refresh, tokErr := h.issueSessionTokens(ctx, tx, accountID, callerDevFp, ipFp)
		if tokErr != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
		resp.AccessToken = access
		resp.RefreshToken = refresh
		resp.DeviceFingerprint = callerDevFp
		resp.ExpiresInSec = 900
	}

	if err := tx.Commit(ctx); err != nil {
		middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
		return
	}
	writeJSON(w, http.StatusOK, resp)
}

func (h *AuthHandler) VerifyGoogle(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	var req GoogleAuthRequest
	if err := decodeStrictJSON(r, &req); err != nil || strings.TrimSpace(req.IDToken) == "" {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
	defer cancel()

	payload, err := idtoken.Validate(ctx, req.IDToken, h.GoogleClientID)
	if err != nil {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}

	email, _ := payload.Claims["email"].(string)
	verified, _ := payload.Claims["email_verified"].(bool)
	if email == "" || !verified {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}

	devFp, ipFp, err := h.computeFingerprints(r, req.Hardware)
	if err != nil {
		middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
		return
	}

	session, err := h.issueOidcSession(ctx, strings.ToLower(email), payload.Subject, devFp, ipFp, req.Hardware)
	if err != nil {
		middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
		return
	}
	writeJSON(w, http.StatusOK, session)
}

func (h *AuthHandler) RefreshSession(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	devFp := strings.ToLower(strings.TrimSpace(r.Header.Get("X-Telefam-Device-FP")))
	if !isValidHex64(devFp) {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}

	var req RefreshTokenRequest
	if err := decodeStrictJSON(r, &req); err != nil || len(strings.TrimSpace(req.RefreshToken)) < 64 {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}
	refresh := strings.TrimSpace(req.RefreshToken)

	if h.DB == nil {
		middleware.WriteSanitizedError(w, http.StatusServiceUnavailable, "An error has occurred. Please try again.")
		return
	}

	ipFp, err := h.Engine.HashIPFingerprint(middleware.ExtractClientIP(r), r.UserAgent())
	if err != nil {
		middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
		return
	}

	ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
	defer cancel()

	tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{})
	if err != nil {
		middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
		return
	}
	defer tx.Rollback(ctx)
	if _, err := tx.Exec(ctx, "SET LOCAL ROLE telefam_auth_worker"); err != nil {
		middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
		return
	}

	var sessionID, accountID string
	var profileCompleted bool
	err = tx.QueryRow(ctx, `
		SELECT s.session_id::text, s.account_id::text, a.profile_completed
		FROM telefam_sessions s
		JOIN telefam_accounts a ON a.account_id = s.account_id
		WHERE s.refresh_token_digest = encode(digest($1, 'sha256'), 'hex')
		  AND s.device_fingerprint = $2
		  AND s.revoked = FALSE
		  AND s.expires_at > NOW()
		LIMIT 1
	`, refresh, devFp).Scan(&sessionID, &accountID, &profileCompleted)
	if err != nil {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}

	if _, err := tx.Exec(ctx, `UPDATE telefam_sessions SET revoked = TRUE WHERE session_id = $1::uuid`, sessionID); err != nil {
		middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
		return
	}

	newAccess, newRefresh, err := h.issueSessionTokens(ctx, tx, accountID, devFp, ipFp)
	if err != nil {
		middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
		return
	}
	if err := tx.Commit(ctx); err != nil {
		middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
		return
	}

	writeJSON(w, http.StatusOK, AuthSessionResponse{
		Status:            "authenticated",
		AccessToken:       newAccess,
		RefreshToken:      newRefresh,
		ExpiresInSec:      900,
		ProfileCompleted:  profileCompleted,
		DeviceFingerprint: devFp,
	})
}

func (h *AuthHandler) Logout(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	accountID, devFp, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}
	rawToken := strings.TrimSpace(strings.TrimPrefix(strings.TrimSpace(r.Header.Get("Authorization")), "Bearer "))

	if h.DB != nil {
		ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
		defer cancel()
		tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{})
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
		defer tx.Rollback(ctx)
		_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_api_role")
		_, _ = tx.Exec(ctx, "SELECT set_config('app.current_account_id', $1, true)", accountID)
		_, _ = tx.Exec(ctx, "SELECT set_config('app.current_device_fp', $1, true)", devFp)

		_, err = tx.Exec(ctx, `
			UPDATE telefam_sessions
			SET revoked = TRUE
			WHERE access_token_digest = encode(digest($1, 'sha256'), 'hex')
			  AND account_id = $2::uuid
		`, rawToken, accountID)
		if err != nil || tx.Commit(ctx) != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
	}

	writeJSON(w, http.StatusOK, map[string]string{"status": "logged_out"})
}

func (h *AuthHandler) persistOtpChallenge(
	ctx context.Context,
	email, devFp, ipFp string,
	hw HardwarePayload,
	ch cgo.OtpChallenge,
) error {
	if h.DB == nil {
		return nil
	}
	tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{})
	if err != nil {
		return err
	}
	defer tx.Rollback(ctx)

	if _, err := tx.Exec(ctx, "SET LOCAL ROLE telefam_auth_worker"); err != nil {
		return err
	}
	if _, err := tx.Exec(ctx, "SELECT set_config('app.current_device_fp', $1, true)", devFp); err != nil {
		return err
	}

	encEmail, err := h.Engine.SealAtRest([]byte(email), []byte("email:v1"))
	if err != nil {
		return err
	}
	hwBytes, _ := json.Marshal(hw)
	encHw, err := h.Engine.SealAtRest(hwBytes, []byte("hw:v1"))
	if err != nil {
		return err
	}
	encImei, err := h.Engine.SealAtRest([]byte(hw.ImeiDigest), []byte("imei:v1"))
	if err != nil {
		return err
	}
	encIP, err := h.Engine.SealAtRest([]byte(ipFp), []byte("ip:v1"))
	if err != nil {
		return err
	}

	var accountID string
	err = tx.QueryRow(ctx, `
		INSERT INTO telefam_accounts (email_blind_index, encrypted_email)
		VALUES (encode(digest($1, 'sha256'), 'hex'), $2)
		ON CONFLICT (email_blind_index) DO UPDATE SET updated_at = NOW()
		RETURNING account_id::text
	`, email, encEmail).Scan(&accountID)
	if err != nil {
		return err
	}

	_, err = tx.Exec(ctx, `
		INSERT INTO telefam_devices (account_id, device_fingerprint, ip_fingerprint, encrypted_hw_profile, encrypted_imei_digest, encrypted_ip_meta)
		VALUES ($1::uuid, $2, $3, $4, $5, $6)
		ON CONFLICT (account_id, device_fingerprint) DO UPDATE
		SET ip_fingerprint = EXCLUDED.ip_fingerprint,
		    encrypted_hw_profile = EXCLUDED.encrypted_hw_profile,
		    encrypted_ip_meta = EXCLUDED.encrypted_ip_meta,
		    last_seen_at = NOW()
	`, accountID, devFp, ipFp, encHw, encImei, encIP)
	if err != nil {
		return err
	}

	_, err = tx.Exec(ctx, `
		INSERT INTO telefam_otp_challenges (account_id, device_fingerprint, ip_fingerprint, otp_digest_hex, link_digest_hex, expires_at)
		VALUES ($1::uuid, $2, $3, $4, $5, NOW() + INTERVAL '10 minutes')
	`, accountID, devFp, ipFp, ch.OtpDigest, ch.LinkDigest)
	if err != nil {
		return err
	}

	return tx.Commit(ctx)
}

func (h *AuthHandler) verifyAndIssueSession(ctx context.Context, email, otp, devFp, ipFp string) (AuthSessionResponse, bool) {
	if h.DB == nil {
		return AuthSessionResponse{}, false
	}
	tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{})
	if err != nil {
		return AuthSessionResponse{}, false
	}
	defer tx.Rollback(ctx)

	_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_auth_worker")
	_, _ = tx.Exec(ctx, "SELECT set_config('app.current_device_fp', $1, true)", devFp)

	var challengeID, accountID, digestHex, boundDevFp string
	var expiresAt time.Time
	var profileCompleted bool
	err = tx.QueryRow(ctx, `
		SELECT c.challenge_id::text, c.account_id::text, c.otp_digest_hex, c.device_fingerprint, c.expires_at, a.profile_completed
		FROM telefam_otp_challenges c
		JOIN telefam_accounts a ON a.account_id = c.account_id
		WHERE a.email_blind_index = encode(digest($1, 'sha256'), 'hex')
		  AND c.consumed = FALSE
		  AND c.failed_attempts < 5
		ORDER BY c.created_at DESC
		LIMIT 1
	`, email).Scan(&challengeID, &accountID, &digestHex, &boundDevFp, &expiresAt, &profileCompleted)
	if err != nil {
		return AuthSessionResponse{}, false
	}

	if !h.Engine.VerifyOtpDigest(email, otp, digestHex, devFp, boundDevFp, expiresAt.Unix()) {
		_, _ = tx.Exec(ctx, `UPDATE telefam_otp_challenges SET failed_attempts = failed_attempts + 1 WHERE challenge_id = $1::uuid`, challengeID)
		_ = tx.Commit(ctx)
		return AuthSessionResponse{}, false
	}

	_, _ = tx.Exec(ctx, `UPDATE telefam_otp_challenges SET consumed = TRUE WHERE challenge_id = $1::uuid`, challengeID)
	_, _ = tx.Exec(ctx, `UPDATE telefam_accounts SET email_verified = TRUE, updated_at = NOW() WHERE account_id = $1::uuid`, accountID)

	access, refresh, err := h.issueSessionTokens(ctx, tx, accountID, devFp, ipFp)
	if err != nil {
		return AuthSessionResponse{}, false
	}

	if err := tx.Commit(ctx); err != nil {
		return AuthSessionResponse{}, false
	}
	return AuthSessionResponse{
		Status:            "authenticated",
		AccessToken:       access,
		RefreshToken:      refresh,
		ExpiresInSec:      900,
		ProfileCompleted:  profileCompleted,
		DeviceFingerprint: devFp,
	}, true
}

func (h *AuthHandler) issueOidcSession(ctx context.Context, email, googleSub, devFp, ipFp string, hw HardwarePayload) (AuthSessionResponse, error) {
	tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{})
	if err != nil {
		return AuthSessionResponse{}, err
	}
	defer tx.Rollback(ctx)
	_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_auth_worker")

	encEmail, err := h.Engine.SealAtRest([]byte(email), []byte("email:v1"))
	if err != nil {
		return AuthSessionResponse{}, err
	}
	var accountID string
	var profileCompleted bool
	err = tx.QueryRow(ctx, `
		INSERT INTO telefam_accounts (email_blind_index, encrypted_email, google_sub_hash, email_verified)
		VALUES (encode(digest($1, 'sha256'), 'hex'), $2, encode(digest($3, 'sha256'), 'hex'), TRUE)
		ON CONFLICT (email_blind_index) DO UPDATE
		SET email_verified = TRUE, updated_at = NOW()
		RETURNING account_id::text, profile_completed
	`, email, encEmail, googleSub).Scan(&accountID, &profileCompleted)
	if err != nil {
		return AuthSessionResponse{}, err
	}

	hwBytes, _ := json.Marshal(hw)
	encHw, _ := h.Engine.SealAtRest(hwBytes, []byte("hw:v1"))
	encImei, _ := h.Engine.SealAtRest([]byte(hw.ImeiDigest), []byte("imei:v1"))
	encIP, _ := h.Engine.SealAtRest([]byte(ipFp), []byte("ip:v1"))

	_, _ = tx.Exec(ctx, `
		INSERT INTO telefam_devices (account_id, device_fingerprint, ip_fingerprint, encrypted_hw_profile, encrypted_imei_digest, encrypted_ip_meta, attestation_verified)
		VALUES ($1::uuid, $2, $3, $4, $5, $6, TRUE)
		ON CONFLICT (account_id, device_fingerprint) DO UPDATE
		SET ip_fingerprint = EXCLUDED.ip_fingerprint, last_seen_at = NOW()
	`, accountID, devFp, ipFp, encHw, encImei, encIP)

	access, refresh, err := h.issueSessionTokens(ctx, tx, accountID, devFp, ipFp)
	if err != nil {
		return AuthSessionResponse{}, err
	}
	if err := tx.Commit(ctx); err != nil {
		return AuthSessionResponse{}, err
	}
	return AuthSessionResponse{
		Status:            "authenticated",
		AccessToken:       access,
		RefreshToken:      refresh,
		ExpiresInSec:      900,
		ProfileCompleted:  profileCompleted,
		DeviceFingerprint: devFp,
	}, nil
}

func writeJSON(w http.ResponseWriter, status int, payload any) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(payload)
}
