package handler

import (
	"context"
	"encoding/base64"
	"net/http"
	"regexp"
	"strings"
	"time"

	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgxpool"
	"telefam.company/backend/internal/cgo"
	"telefam.company/backend/internal/middleware"
)

type UsersHandler struct {
	Engine *cgo.Engine
	DB     *pgxpool.Pool
	Guard  *RateGuard
}

type OtherUserProfileResponse struct {
	Status                 string   `json:"status"`
	UserID                 string   `json:"user_id"`
	FullName               string   `json:"full_name"`
	Username               string   `json:"username"`
	Bio                    string   `json:"bio"`
	Country                string   `json:"country"`
	FollowersCount         int      `json:"followers_count"`
	FollowingCount         int      `json:"following_count"`
	SubscribersCount       int      `json:"subscribers_count"`
	RelationshipState      string   `json:"relationship_state"`
	AvatarBase64           string   `json:"avatar_base64"`
	BackgroundImagesBase64 []string `json:"background_images_base64"`
	PrivateNickname        string   `json:"private_nickname"`
	IsBlocked              bool     `json:"is_blocked"`
}

type SetNicknameRequest struct {
	TargetUserID string `json:"target_user_id"`
	Nickname     string `json:"nickname"`
}

type BlockUserRequest struct {
	TargetUserID string `json:"target_user_id"`
	Block        bool   `json:"block"`
}

type ReportUserRequest struct {
	TargetUserID string `json:"target_user_id"`
	ReasonCode   string `json:"reason_code"`
	Details      string `json:"details"`
}

var uuidRegex = regexp.MustCompile(`^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$`)

func isValidUUID(v string) bool {
	return uuidRegex.MatchString(strings.TrimSpace(v))
}

func (h *UsersHandler) openDecompressedMedia(sealed []byte, aad string) string {
	plain := openCompressedMedia(h.Engine, sealed, aad)
	if len(plain) == 0 {
		return ""
	}
	return base64.StdEncoding.EncodeToString(plain)
}

func (h *UsersHandler) GetOtherUserProfile(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	viewerID, _, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}
	targetID := strings.TrimSpace(r.URL.Query().Get("user_id"))
	if !isValidUUID(targetID) {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
	defer cancel()

	resp := OtherUserProfileResponse{
		Status:                 "ok",
		UserID:                 targetID,
		RelationshipState:      "NONE",
		BackgroundImagesBase64: make([]string, 0, 5),
	}

	if h.DB != nil {
		tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{AccessMode: pgx.ReadOnly})
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
		defer tx.Rollback(ctx)
		_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_auth_worker")

		// Check if target blocked viewer
		var targetBlockedViewer bool
		_ = tx.QueryRow(ctx, `
			SELECT EXISTS (
				SELECT 1 FROM telefam_user_blocks
				WHERE blocker_id = $1::uuid AND blocked_id = $2::uuid
			)
		`, targetID, viewerID).Scan(&targetBlockedViewer)
		if targetBlockedViewer {
			middleware.WriteSanitizedError(w, http.StatusNotFound, "An error has occurred. Please try again.")
			return
		}

		// Check if viewer blocked target
		_ = tx.QueryRow(ctx, `
			SELECT EXISTS (
				SELECT 1 FROM telefam_user_blocks
				WHERE blocker_id = $1::uuid AND blocked_id = $2::uuid
			)
		`, viewerID, targetID).Scan(&resp.IsBlocked)

		var encName, encUser, encLoc, encBio []byte
		var avatarUploadID string
		err = tx.QueryRow(ctx, `
			SELECT encrypted_full_name, encrypted_username, encrypted_location,
			       encrypted_bio, COALESCE(avatar_upload_id::text, '')
			FROM telefam_profiles
			WHERE account_id = $1::uuid
		`, targetID).Scan(&encName, &encUser, &encLoc, &encBio, &avatarUploadID)
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusNotFound, "An error has occurred. Please try again.")
			return
		}

		if b, e := h.Engine.OpenAtRest(encName, []byte("profile:name:v1")); e == nil {
			resp.FullName = string(b)
		}
		if b, e := h.Engine.OpenAtRest(encUser, []byte("profile:user:v1")); e == nil {
			resp.Username = string(b)
		}
		if b, e := h.Engine.OpenAtRest(encLoc, []byte("profile:loc:v1")); e == nil {
			resp.Country = string(b)
		}
		if b, e := h.Engine.OpenAtRest(encBio, []byte("profile:bio:v1")); e == nil {
			resp.Bio = string(b)
		}

		// Private nickname set by viewer only
		var encNick []byte
		if tx.QueryRow(ctx, `
			SELECT encrypted_nickname
			FROM telefam_user_nicknames
			WHERE owner_account_id = $1::uuid AND target_account_id = $2::uuid
		`, viewerID, targetID).Scan(&encNick) == nil {
			if b, e := h.Engine.OpenAtRest(encNick, []byte("nickname:v1:"+viewerID+":"+targetID)); e == nil {
				resp.PrivateNickname = string(b)
			}
		}

		_ = tx.QueryRow(ctx, `SELECT COUNT(*) FROM telefam_follows WHERE followee_id = $1::uuid`, targetID).Scan(&resp.FollowersCount)
		_ = tx.QueryRow(ctx, `SELECT COUNT(*) FROM telefam_follows WHERE follower_id = $1::uuid`, targetID).Scan(&resp.FollowingCount)

		var iFollowTarget, targetFollowsMe bool
		_ = tx.QueryRow(ctx, `
			SELECT
				EXISTS(SELECT 1 FROM telefam_follows WHERE follower_id = $1::uuid AND followee_id = $2::uuid),
				EXISTS(SELECT 1 FROM telefam_follows WHERE follower_id = $2::uuid AND followee_id = $1::uuid)
		`, viewerID, targetID).Scan(&iFollowTarget, &targetFollowsMe)

		switch {
		case iFollowTarget && targetFollowsMe:
			resp.RelationshipState = "FRIENDS"
		case iFollowTarget:
			resp.RelationshipState = "FOLLOWING"
		case targetFollowsMe:
			resp.RelationshipState = "FOLLOW_BACK"
		default:
			resp.RelationshipState = "NONE"
		}

		if avatarUploadID != "" {
			var fp string
			var sealed []byte
			if tx.QueryRow(ctx, `
				SELECT upload_fingerprint, compressed_encrypted
				FROM telefam_media_uploads
				WHERE upload_id = $1::uuid AND account_id = $2::uuid
			`, avatarUploadID, targetID).Scan(&fp, &sealed) == nil {
				resp.AvatarBase64 = h.openDecompressedMedia(sealed, "avatar:v1:"+fp)
			}
		}

		rows, qErr := tx.Query(ctx, `
			SELECT m.upload_fingerprint, m.compressed_encrypted
			FROM telefam_profile_backgrounds b
			JOIN telefam_media_uploads m ON m.upload_id = b.upload_id
			WHERE b.account_id = $1::uuid
			ORDER BY b.slot_index ASC
			LIMIT 5
		`, targetID)
		if qErr == nil {
			defer rows.Close()
			for rows.Next() {
				var fp string
				var sealed []byte
				if rows.Scan(&fp, &sealed) == nil {
					if b64 := h.openDecompressedMedia(sealed, "background:v1:"+fp); b64 != "" {
						resp.BackgroundImagesBase64 = append(resp.BackgroundImagesBase64, b64)
					}
				}
			}
		}
	}

	writeJSON(w, http.StatusOK, resp)
}

func (h *UsersHandler) GetUserFollows(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	viewerID, _, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}
	targetID := strings.TrimSpace(r.URL.Query().Get("user_id"))
	kind := strings.ToLower(strings.TrimSpace(r.URL.Query().Get("kind")))
	if !isValidUUID(targetID) || (kind != "followers" && kind != "following") {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
	defer cancel()

	users := make([]ContactUserDto, 0)
	if h.DB != nil {
		tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{AccessMode: pgx.ReadOnly})
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
		defer tx.Rollback(ctx)
		_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_auth_worker")

		var targetBlockedViewer bool
		_ = tx.QueryRow(ctx, `
			SELECT EXISTS (
				SELECT 1 FROM telefam_user_blocks
				WHERE blocker_id = $1::uuid AND blocked_id = $2::uuid
			)
		`, targetID, viewerID).Scan(&targetBlockedViewer)
		if targetBlockedViewer {
			middleware.WriteSanitizedError(w, http.StatusNotFound, "An error has occurred. Please try again.")
			return
		}

		joinCondition := "f.follower_id = a.account_id AND f.followee_id = $2::uuid"
		if kind == "following" {
			joinCondition = "f.followee_id = a.account_id AND f.follower_id = $2::uuid"
		}

		rows, qErr := tx.Query(ctx, `
			WITH my_following AS (
				SELECT followee_id FROM telefam_follows WHERE follower_id = $1::uuid
			),
			my_followers AS (
				SELECT follower_id FROM telefam_follows WHERE followee_id = $1::uuid
			)
				SELECT
					a.account_id::text,
					p.encrypted_full_name,
					p.encrypted_username,
					p.encrypted_location,
					COALESCE(av.upload_fingerprint, ''),
					av.compressed_encrypted,
					CASE
					WHEN mf.followee_id IS NOT NULL AND mr.follower_id IS NOT NULL THEN 'FRIENDS'
					WHEN mf.followee_id IS NOT NULL THEN 'FOLLOWING'
					WHEN mr.follower_id IS NOT NULL THEN 'FOLLOW_BACK'
					ELSE 'NONE'
				END AS rel_state
				FROM telefam_follows f
				JOIN telefam_accounts a ON `+joinCondition+`
				JOIN telefam_profiles p ON p.account_id = a.account_id
				LEFT JOIN telefam_media_uploads av
					ON av.upload_id = p.avatar_upload_id AND av.account_id = a.account_id AND av.media_kind = 'avatar'
				LEFT JOIN my_following mf ON mf.followee_id = a.account_id
			LEFT JOIN my_followers mr ON mr.follower_id = a.account_id
			WHERE a.account_id <> $1::uuid AND a.profile_completed = TRUE
			  AND NOT EXISTS (
				SELECT 1 FROM telefam_user_blocks b
				WHERE (b.blocker_id = $1::uuid AND b.blocked_id = a.account_id)
				   OR (b.blocker_id = a.account_id AND b.blocked_id = $1::uuid)
			  )
			LIMIT 200
		`, viewerID, targetID)
		if qErr == nil {
			defer rows.Close()
			for rows.Next() {
				var uid, avatarFingerprint, rel string
				var avatarSealed []byte
				var encName, encUser, encLoc []byte
				if rows.Scan(&uid, &encName, &encUser, &encLoc, &avatarFingerprint, &avatarSealed, &rel) != nil {
					continue
				}
				nameBytes, errN := h.Engine.OpenAtRest(encName, []byte("profile:name:v1"))
				userBytes, errU := h.Engine.OpenAtRest(encUser, []byte("profile:user:v1"))
				locBytes, errL := h.Engine.OpenAtRest(encLoc, []byte("profile:loc:v1"))
				if errN != nil || errU != nil {
					continue
				}
				country := ""
				if errL == nil {
					country = string(locBytes)
				}
				avatarBase64 := sealedAvatarThumbnailBase64(h.Engine, avatarSealed, avatarFingerprint)
				users = append(users, ContactUserDto{
					UserID:            uid,
					DisplayName:       string(nameBytes),
					Username:          string(userBytes),
					Country:           country,
					RelationshipState: rel,
					AvatarBase64:      avatarBase64,
				})
			}
		}
	}

	writeJSON(w, http.StatusOK, map[string]any{"users": users})
}

func (h *UsersHandler) SetNickname(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	ownerID, deviceFP, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}
	var req SetNicknameRequest
	if err := decodeStrictJSON(r, &req); err != nil {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}
	targetID := strings.TrimSpace(req.TargetUserID)
	nick := strings.TrimSpace(req.Nickname)
	if !isValidUUID(targetID) || targetID == ownerID || len(nick) > 40 {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
	defer cancel()

	if h.Guard != nil {
		ipFP, _ := h.Engine.HashIPFingerprint(middleware.ExtractClientIP(r), r.UserAgent())
		allowed, riskBlocked := h.Guard.CheckAndScore(ctx, ownerID, deviceFP, ipFP, "nickname")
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
		_, _ = tx.Exec(ctx, "SELECT set_config('app.current_account_id', $1, true)", ownerID)

		if nick == "" {
			_, err = tx.Exec(ctx, `
				DELETE FROM telefam_user_nicknames
				WHERE owner_account_id = $1::uuid AND target_account_id = $2::uuid
			`, ownerID, targetID)
		} else {
			sealed, sealErr := h.Engine.SealAtRest([]byte(nick), []byte("nickname:v1:"+ownerID+":"+targetID))
			if sealErr != nil {
				middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
				return
			}
			_, err = tx.Exec(ctx, `
				INSERT INTO telefam_user_nicknames (owner_account_id, target_account_id, encrypted_nickname)
				VALUES ($1::uuid, $2::uuid, $3)
				ON CONFLICT (owner_account_id, target_account_id) DO UPDATE SET
					encrypted_nickname = EXCLUDED.encrypted_nickname,
					updated_at = NOW()
			`, ownerID, targetID, sealed)
		}
		if err != nil || tx.Commit(ctx) != nil {
			middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
			return
		}
	}

	writeJSON(w, http.StatusOK, map[string]any{
		"status":   "ok",
		"nickname": nick,
	})
}

func (h *UsersHandler) BlockUser(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	blockerID, deviceFP, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}
	var req BlockUserRequest
	if err := decodeStrictJSON(r, &req); err != nil {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}
	targetID := strings.TrimSpace(req.TargetUserID)
	if !isValidUUID(targetID) || targetID == blockerID {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
	defer cancel()

	if h.Guard != nil {
		ipFP, _ := h.Engine.HashIPFingerprint(middleware.ExtractClientIP(r), r.UserAgent())
		allowed, riskBlocked := h.Guard.CheckAndScore(ctx, blockerID, deviceFP, ipFP, "block")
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
		_, _ = tx.Exec(ctx, "SELECT set_config('app.current_account_id', $1, true)", blockerID)

		if req.Block {
			_, err = tx.Exec(ctx, `
				INSERT INTO telefam_user_blocks (blocker_id, blocked_id)
				VALUES ($1::uuid, $2::uuid)
				ON CONFLICT (blocker_id, blocked_id) DO NOTHING
			`, blockerID, targetID)
			if err == nil {
				_, _ = tx.Exec(ctx, `
					DELETE FROM telefam_follows
					WHERE (follower_id = $1::uuid AND followee_id = $2::uuid)
					   OR (follower_id = $2::uuid AND followee_id = $1::uuid)
				`, blockerID, targetID)
			}
		} else {
			_, err = tx.Exec(ctx, `
				DELETE FROM telefam_user_blocks
				WHERE blocker_id = $1::uuid AND blocked_id = $2::uuid
			`, blockerID, targetID)
		}
		if err != nil || tx.Commit(ctx) != nil {
			middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
			return
		}
	}

	writeJSON(w, http.StatusOK, map[string]any{
		"status":  "ok",
		"blocked": req.Block,
	})
}

func (h *UsersHandler) ReportUser(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	reporterID, deviceFP, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}
	var req ReportUserRequest
	if err := decodeStrictJSON(r, &req); err != nil {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}
	targetID := strings.TrimSpace(req.TargetUserID)
	reason := strings.ToLower(strings.TrimSpace(req.ReasonCode))
	details := strings.TrimSpace(req.Details)

	validReason := reason == "spam" || reason == "harassment" || reason == "impersonation" ||
		reason == "inappropriate" || reason == "other"
	if !isValidUUID(targetID) || targetID == reporterID || !validReason || len(details) > 300 {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
	defer cancel()

	if h.Guard != nil {
		ipFP, _ := h.Engine.HashIPFingerprint(middleware.ExtractClientIP(r), r.UserAgent())
		allowed, riskBlocked := h.Guard.CheckAndScore(ctx, reporterID, deviceFP, ipFP, "report")
		if !allowed || riskBlocked {
			middleware.WriteSanitizedError(w, http.StatusTooManyRequests, "Too many requests. Please wait before trying again.")
			return
		}
	}

	sealed, sealErr := h.Engine.SealAtRest([]byte(details), []byte("report:v1:"+reporterID+":"+targetID))
	if sealErr != nil {
		middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
		return
	}

	if h.DB != nil {
		tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{})
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
		defer tx.Rollback(ctx)
		_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_api_role")
		_, _ = tx.Exec(ctx, "SELECT set_config('app.current_account_id', $1, true)", reporterID)

		_, err = tx.Exec(ctx, `
			INSERT INTO telefam_user_reports (reporter_id, target_account_id, reason_code, encrypted_details)
			VALUES ($1::uuid, $2::uuid, $3, $4)
		`, reporterID, targetID, reason, sealed)
		if err != nil || tx.Commit(ctx) != nil {
			middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
			return
		}
	}

	writeJSON(w, http.StatusOK, map[string]any{
		"status": "submitted",
	})
}
