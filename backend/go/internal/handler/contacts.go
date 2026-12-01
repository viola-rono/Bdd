package handler

import (
	"context"
	"net/http"
	"sort"
	"strings"
	"time"

	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgxpool"
	"telefam.company/backend/internal/cgo"
	"telefam.company/backend/internal/middleware"
)

type ContactsHandler struct {
	Engine *cgo.Engine
	DB     *pgxpool.Pool
	Guard  *RateGuard
}

type ContactUserDto struct {
	UserID            string `json:"user_id"`
	DisplayName       string `json:"display_name"`
	Username          string `json:"username"`
	Country           string `json:"country"`
	RelationshipState string `json:"relationship_state"` // NONE, FOLLOWING, FOLLOW_BACK, FRIENDS
	SuggestionScore   int    `json:"suggestion_score"`
	AvatarBase64      string `json:"avatar_base64"`
}

type SyncContactsRequest struct {
	ContactHashes []string `json:"contact_hashes"`
	Location      string   `json:"location"`
}

type FollowActionRequest struct {
	TargetUserID string `json:"target_user_id"`
}

type FollowActionResponse struct {
	Status            string `json:"status"`
	TargetUserID      string `json:"target_user_id"`
	RelationshipState string `json:"relationship_state"`
}

func (h *ContactsHandler) SyncContacts(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	accountID, deviceFP, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}

	var req SyncContactsRequest
	if err := decodeStrictJSON(r, &req); err != nil ||
		len(req.ContactHashes) > 1000 ||
		len(strings.TrimSpace(req.Location)) > 100 {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	ipFP, _ := h.Engine.HashIPFingerprint(middleware.ExtractClientIP(r), r.UserAgent())
	ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
	defer cancel()

	if h.Guard != nil {
		allowed, riskBlocked := h.Guard.CheckAndScore(ctx, accountID, deviceFP, ipFP, "sync")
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

		for _, hash := range req.ContactHashes {
			clean := strings.ToLower(strings.TrimSpace(hash))
			if !isValidHex64(clean) {
				continue
			}
			_, _ = tx.Exec(ctx, `
				INSERT INTO telefam_contact_hashes (account_id, contact_hash)
				VALUES ($1::uuid, $2)
				ON CONFLICT (account_id, contact_hash) DO NOTHING
			`, accountID, clean)
		}
		if err := tx.Commit(ctx); err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
	}

	writeJSON(w, http.StatusOK, map[string]any{"status": "synced", "count": len(req.ContactHashes)})
}

func (h *ContactsHandler) Discover(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	accountID, _, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}

	tab := strings.ToLower(strings.TrimSpace(r.URL.Query().Get("tab")))
	query := strings.ToLower(strings.TrimSpace(r.URL.Query().Get("q")))

	ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
	defer cancel()

	users := make([]ContactUserDto, 0)
	if h.DB != nil {
		tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{AccessMode: pgx.ReadOnly})
		if err == nil {
			defer tx.Rollback(ctx)
			_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_auth_worker")

			var myEncLoc []byte
			_ = tx.QueryRow(ctx, `SELECT encrypted_location FROM telefam_profiles WHERE account_id = $1::uuid`, accountID).Scan(&myEncLoc)
			myLocation := ""
			if len(myEncLoc) > 0 {
				if plainLoc, decErr := h.Engine.OpenAtRest(myEncLoc, []byte("profile:loc:v1")); decErr == nil {
					myLocation = strings.ToLower(strings.TrimSpace(string(plainLoc)))
				}
			}

			rows, qErr := tx.Query(ctx, `
				WITH my_following AS (
					SELECT followee_id FROM telefam_follows WHERE follower_id = $1::uuid
				),
				my_followers AS (
					SELECT follower_id FROM telefam_follows WHERE followee_id = $1::uuid
				),
				my_hashes AS (
					SELECT contact_hash FROM telefam_contact_hashes WHERE account_id = $1::uuid
				),
				contact_matches AS (
					SELECT p.account_id AS candidate_id, 50 AS match_score
					FROM telefam_profiles p
					JOIN telefam_accounts a ON a.account_id = p.account_id
					JOIN my_hashes mh ON mh.contact_hash = a.email_blind_index
					WHERE p.account_id <> $1::uuid
				),
				fof AS (
					SELECT f2.followee_id AS candidate_id, COUNT(*) * 10 AS mutual_links
					FROM my_following f1
					JOIN telefam_follows f2 ON f2.follower_id = f1.followee_id
					WHERE f2.followee_id <> $1::uuid
					GROUP BY f2.followee_id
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
					END AS rel_state,
					COALESCE(fof.mutual_links, 0) + COALESCE(cm.match_score, 0) AS base_score
				FROM telefam_accounts a
				JOIN telefam_profiles p ON p.account_id = a.account_id
				LEFT JOIN telefam_media_uploads av
					ON av.upload_id = p.avatar_upload_id AND av.account_id = a.account_id AND av.media_kind = 'avatar'
				LEFT JOIN my_following mf ON mf.followee_id = a.account_id
				LEFT JOIN my_followers mr ON mr.follower_id = a.account_id
				LEFT JOIN fof ON fof.candidate_id = a.account_id
				LEFT JOIN contact_matches cm ON cm.candidate_id = a.account_id
				WHERE a.account_id <> $1::uuid AND a.profile_completed = TRUE
				  AND NOT EXISTS (
					SELECT 1 FROM telefam_user_blocks b
					WHERE (b.blocker_id = $1::uuid AND b.blocked_id = a.account_id)
					   OR (b.blocker_id = a.account_id AND b.blocked_id = $1::uuid)
				  )
				LIMIT 200
			`, accountID)
			if qErr == nil {
				defer rows.Close()
				for rows.Next() {
					var uid, avatarFingerprint, rel string
					var avatarSealed []byte
					var encName, encUser, encLoc []byte
					var score int
					if rows.Scan(&uid, &encName, &encUser, &encLoc, &avatarFingerprint, &avatarSealed, &rel, &score) != nil {
						continue
					}
					nameBytes, errN := h.Engine.OpenAtRest(encName, []byte("profile:name:v1"))
					userBytes, errU := h.Engine.OpenAtRest(encUser, []byte("profile:user:v1"))
					locBytes, errL := h.Engine.OpenAtRest(encLoc, []byte("profile:loc:v1"))
					if errN != nil || errU != nil {
						continue
					}
					displayName := string(nameBytes)
					username := string(userBytes)
					country := ""
					if errL == nil {
						country = string(locBytes)
					}
					if myLocation != "" && strings.ToLower(strings.TrimSpace(country)) == myLocation {
						score += 20
					}
					switch tab {
					case "suggestions":
						if rel != "NONE" && rel != "FOLLOW_BACK" {
							continue
						}
					case "followers":
						if rel != "FOLLOW_BACK" && rel != "FRIENDS" {
							continue
						}
					case "following":
						if rel != "FOLLOWING" && rel != "FRIENDS" {
							continue
						}
					}
					if query != "" {
						if !strings.Contains(strings.ToLower(displayName), query) &&
							!strings.Contains(strings.ToLower(username), query) &&
							!strings.Contains(strings.ToLower(country), query) {
							continue
						}
					}
					avatarBase64 := sealedAvatarThumbnailBase64(h.Engine, avatarSealed, avatarFingerprint)
					users = append(users, ContactUserDto{
						UserID:            uid,
						DisplayName:       displayName,
						Username:          username,
						Country:           country,
						RelationshipState: rel,
						SuggestionScore:   score,
						AvatarBase64:      avatarBase64,
					})
				}
			}
		}
	}

	if tab == "suggestions" {
		sort.Slice(users, func(i, j int) bool {
			return users[i].SuggestionScore > users[j].SuggestionScore
		})
	}

	writeJSON(w, http.StatusOK, map[string]any{"users": users})
}

func (h *ContactsHandler) Follow(w http.ResponseWriter, r *http.Request) {
	h.mutateFollow(w, r, true)
}

func (h *ContactsHandler) Unfollow(w http.ResponseWriter, r *http.Request) {
	h.mutateFollow(w, r, false)
}

func (h *ContactsHandler) mutateFollow(w http.ResponseWriter, r *http.Request, follow bool) {
	if r.Method != http.MethodPost {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	accountID, deviceFP, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}

	var req FollowActionRequest
	if err := decodeStrictJSON(r, &req); err != nil {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}
	targetID := strings.TrimSpace(req.TargetUserID)
	if !isValidUUID(targetID) || targetID == accountID {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	ipFP, _ := h.Engine.HashIPFingerprint(middleware.ExtractClientIP(r), r.UserAgent())
	ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
	defer cancel()

	action := "unfollow"
	if follow {
		action = "follow"
	}
	if h.Guard != nil {
		allowed, riskBlocked := h.Guard.CheckAndScore(ctx, accountID, deviceFP, ipFP, action)
		if !allowed || riskBlocked {
			middleware.WriteSanitizedError(w, http.StatusTooManyRequests, "Too many requests. Please wait before trying again.")
			return
		}
	}

	relState := "NONE"
	if h.DB != nil {
		tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{})
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
		defer tx.Rollback(ctx)
		_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_api_role")
		_, _ = tx.Exec(ctx, "SELECT set_config('app.current_account_id', $1, true)", accountID)

		if follow {
			_, err = tx.Exec(ctx, `
				INSERT INTO telefam_follows (follower_id, followee_id)
				VALUES ($1::uuid, $2::uuid)
				ON CONFLICT (follower_id, followee_id) DO NOTHING
			`, accountID, targetID)
		} else {
			_, err = tx.Exec(ctx, `
				DELETE FROM telefam_follows
				WHERE follower_id = $1::uuid AND followee_id = $2::uuid
			`, accountID, targetID)
		}
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
			return
		}

		var targetFollowsMe bool
		_ = tx.QueryRow(ctx, `
			SELECT EXISTS (
				SELECT 1 FROM telefam_follows
				WHERE follower_id = $1::uuid AND followee_id = $2::uuid
			)
		`, targetID, accountID).Scan(&targetFollowsMe)

		if follow {
			if targetFollowsMe {
				relState = "FRIENDS"
			} else {
				relState = "FOLLOWING"
			}
		} else if targetFollowsMe {
			relState = "FOLLOW_BACK"
		} else {
			relState = "NONE"
		}

		if err := tx.Commit(ctx); err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
	}

	writeJSON(w, http.StatusOK, FollowActionResponse{
		Status:            "ok",
		TargetUserID:      targetID,
		RelationshipState: relState,
	})
}
