package handler

import (
	"bytes"
	"compress/zlib"
	"context"
	"encoding/base64"
	"image"
	"image/jpeg"
	_ "image/png"
	"io"
	"net/http"
	"regexp"
	"strconv"
	"strings"
	"time"

	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgxpool"
	"telefam.company/backend/internal/cgo"
	"telefam.company/backend/internal/middleware"
)

type ProfileHandler struct {
	Engine *cgo.Engine
	DB     *pgxpool.Pool
	Guard  *RateGuard
}

type ProfileSetupRequest struct {
	FullName       string `json:"full_name"`
	Username       string `json:"username"`
	CountryCode    string `json:"country_code"`
	PhoneNumber    string `json:"phone_number"`
	Gender         string `json:"gender"`
	DateOfBirth    string `json:"date_of_birth"`
	Location       string `json:"location"`
	Bio            string `json:"bio"`
	AvatarUploadID string `json:"avatar_upload_id,omitempty"`
}

type AvatarUploadResponse struct {
	UploadID    string `json:"upload_id"`
	Fingerprint string `json:"fingerprint"`
	MimeType    string `json:"mime_type"`
	ByteSize    int    `json:"byte_size"`
}

var (
	usernamePattern = regexp.MustCompile(`^[a-z0-9_.]{3,30}$`)
	phonePattern    = regexp.MustCompile(`^\+[1-9][0-9]{6,14}$`)
	dobPattern      = regexp.MustCompile(`^([0-9]{4})-([0-9]{2})-([0-9]{2})$`)
)

func (h *ProfileHandler) SetupProfile(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost && r.Method != http.MethodPut {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	accountID, deviceFP, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}

	var req ProfileSetupRequest
	if err := decodeStrictJSON(r, &req); err != nil {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	fullName := strings.TrimSpace(req.FullName)
	username := strings.ToLower(strings.TrimSpace(req.Username))
	phoneE164 := strings.TrimSpace(req.CountryCode) + strings.TrimSpace(req.PhoneNumber)
	gender := strings.TrimSpace(req.Gender)
	dob := strings.TrimSpace(req.DateOfBirth)
	location := strings.TrimSpace(req.Location)
	bio := strings.TrimSpace(req.Bio)
	avatarUploadID := strings.TrimSpace(req.AvatarUploadID)

	if len(fullName) < 2 || len(fullName) > 80 ||
		!usernamePattern.MatchString(username) ||
		!phonePattern.MatchString(phoneE164) ||
		len(gender) == 0 ||
		len(location) == 0 || len(location) > 100 ||
		len(bio) > 150 ||
		(avatarUploadID != "" && !isValidUUID(avatarUploadID)) {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please check your details.")
		return
	}

	m := dobPattern.FindStringSubmatch(dob)
	if m == nil {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please check your details.")
		return
	}
	by, _ := strconv.Atoi(m[1])
	bm, _ := strconv.Atoi(m[2])
	bd, _ := strconv.Atoi(m[3])
	if !h.Engine.ValidateAge13Plus(int32(by), int32(bm), int32(bd)) {
		middleware.WriteSanitizedError(w, http.StatusForbidden, "You must be at least 13 years old.")
		return
	}

	ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
	defer cancel()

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

		if avatarUploadID != "" {
			var owned bool
			_ = tx.QueryRow(ctx, `
				SELECT EXISTS (
					SELECT 1 FROM telefam_media_uploads
					WHERE upload_id = $1::uuid AND account_id = $2::uuid AND media_kind = 'avatar'
				)
			`, avatarUploadID, accountID).Scan(&owned)
			if !owned {
				middleware.WriteSanitizedError(w, http.StatusForbidden, "An error has occurred. Please try again.")
				return
			}
		}

		encName, err1 := h.Engine.SealAtRest([]byte(fullName), []byte("profile:name:v1"))
		encUser, err2 := h.Engine.SealAtRest([]byte(username), []byte("profile:user:v1"))
		encPhone, err3 := h.Engine.SealAtRest([]byte(phoneE164), []byte("profile:phone:v1"))
		encGender, err4 := h.Engine.SealAtRest([]byte(gender), []byte("profile:gender:v1"))
		encDob, err5 := h.Engine.SealAtRest([]byte(dob), []byte("profile:dob:v1"))
		encLoc, err6 := h.Engine.SealAtRest([]byte(location), []byte("profile:loc:v1"))
		encBio, err7 := h.Engine.SealAtRest([]byte(bio), []byte("profile:bio:v1"))
		if err1 != nil || err2 != nil || err3 != nil || err4 != nil || err5 != nil || err6 != nil || err7 != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}

		_, err = tx.Exec(ctx, `
			INSERT INTO telefam_profiles (
				account_id, username_blind_index, encrypted_full_name, encrypted_username,
				encrypted_phone, encrypted_gender, encrypted_dob, encrypted_location, encrypted_bio,
				avatar_upload_id
			) VALUES (
				$1::uuid, encode(digest($2, 'sha256'), 'hex'), $3, $4, $5, $6, $7, $8, $9, NULLIF($10, '')::uuid
			)
			ON CONFLICT (account_id) DO UPDATE SET
				username_blind_index = EXCLUDED.username_blind_index,
				encrypted_full_name = EXCLUDED.encrypted_full_name,
				encrypted_username = EXCLUDED.encrypted_username,
				encrypted_phone = EXCLUDED.encrypted_phone,
				encrypted_gender = EXCLUDED.encrypted_gender,
				encrypted_dob = EXCLUDED.encrypted_dob,
				encrypted_location = EXCLUDED.encrypted_location,
				encrypted_bio = EXCLUDED.encrypted_bio,
				avatar_upload_id = COALESCE(EXCLUDED.avatar_upload_id, telefam_profiles.avatar_upload_id),
				updated_at = NOW()
		`, accountID, username, encName, encUser, encPhone, encGender, encDob, encLoc, encBio, avatarUploadID)
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusConflict, "An error has occurred. Please try again.")
			return
		}

		_, err = tx.Exec(ctx, `UPDATE telefam_accounts SET profile_completed = TRUE, updated_at = NOW() WHERE account_id = $1::uuid`, accountID)
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
		if err := tx.Commit(ctx); err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
	}

	writeJSON(w, http.StatusOK, map[string]any{
		"status":            "completed",
		"profile_completed": true,
	})
}

type SaveBackgroundsRequest struct {
	UploadIDs []string `json:"upload_ids"`
}

func (h *ProfileHandler) GetProfile(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	accountID, _, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}

	ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
	defer cancel()

	var fullName, username, location, bio, gender, dob, phone string
	var followersCount, followingCount int
	bgUploadIDs := make([]string, 0, 5)
	backgroundImagesBase64 := make([]string, 0, 5)
	var avatarBase64, avatarUploadID string

	if h.DB != nil {
		tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{AccessMode: pgx.ReadOnly})
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
		defer tx.Rollback(ctx)
		_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_api_role")
		_, _ = tx.Exec(ctx, "SELECT set_config('app.current_account_id', $1, true)", accountID)

		var encName, encUser, encPhone, encGender, encDob, encLoc, encBio []byte
		err = tx.QueryRow(ctx, `
				SELECT encrypted_full_name, encrypted_username, encrypted_phone,
				       encrypted_gender, encrypted_dob, encrypted_location, encrypted_bio,
				       COALESCE(avatar_upload_id::text, '')
				FROM telefam_profiles
				WHERE account_id = $1::uuid
			`, accountID).Scan(&encName, &encUser, &encPhone, &encGender, &encDob, &encLoc, &encBio, &avatarUploadID)
		if err == nil {
			if b, e := h.Engine.OpenAtRest(encName, []byte("profile:name:v1")); e == nil {
				fullName = string(b)
			}
			if b, e := h.Engine.OpenAtRest(encUser, []byte("profile:user:v1")); e == nil {
				username = string(b)
			}
			if b, e := h.Engine.OpenAtRest(encPhone, []byte("profile:phone:v1")); e == nil {
				phone = string(b)
			}
			if b, e := h.Engine.OpenAtRest(encGender, []byte("profile:gender:v1")); e == nil {
				gender = string(b)
			}
			if b, e := h.Engine.OpenAtRest(encDob, []byte("profile:dob:v1")); e == nil {
				dob = string(b)
			}
			if b, e := h.Engine.OpenAtRest(encLoc, []byte("profile:loc:v1")); e == nil {
				location = string(b)
			}
			if b, e := h.Engine.OpenAtRest(encBio, []byte("profile:bio:v1")); e == nil {
				bio = string(b)
			}
		}

		_ = tx.QueryRow(ctx, `SELECT COUNT(*) FROM telefam_follows WHERE followee_id = $1::uuid`, accountID).Scan(&followersCount)
		_ = tx.QueryRow(ctx, `SELECT COUNT(*) FROM telefam_follows WHERE follower_id = $1::uuid`, accountID).Scan(&followingCount)

		if avatarUploadID != "" {
			var fp string
			var sealed []byte
			if tx.QueryRow(ctx, `
					SELECT upload_fingerprint, compressed_encrypted
					FROM telefam_media_uploads
					WHERE upload_id = $1::uuid AND account_id = $2::uuid AND media_kind = 'avatar'
				`, avatarUploadID, accountID).Scan(&fp, &sealed) == nil {
				if raw := openCompressedMedia(h.Engine, sealed, "avatar:v1:"+fp); len(raw) > 0 {
					avatarBase64 = base64.StdEncoding.EncodeToString(raw)
				}
			}
		}

		rows, qErr := tx.Query(ctx, `
				SELECT b.upload_id::text, m.upload_fingerprint, m.compressed_encrypted
				FROM telefam_profile_backgrounds b
				JOIN telefam_media_uploads m ON m.upload_id = b.upload_id
				WHERE b.account_id = $1::uuid AND m.account_id = $1::uuid AND m.media_kind = 'background'
				ORDER BY b.slot_index ASC
				LIMIT 5
			`, accountID)
		if qErr == nil {
			defer rows.Close()
			for rows.Next() {
				var id, fp string
				var sealed []byte
				if rows.Scan(&id, &fp, &sealed) == nil {
					bgUploadIDs = append(bgUploadIDs, id)
					if raw := openCompressedMedia(h.Engine, sealed, "background:v1:"+fp); len(raw) > 0 {
						backgroundImagesBase64 = append(backgroundImagesBase64, base64.StdEncoding.EncodeToString(raw))
					}
				}
			}
		}
	}

	writeJSON(w, http.StatusOK, map[string]any{
		"status":                   "ok",
		"user_id":                  accountID,
		"full_name":                fullName,
		"username":                 username,
		"phone_number":             phone,
		"gender":                   gender,
		"date_of_birth":            dob,
		"location":                 location,
		"bio":                      bio,
		"followers_count":          followersCount,
		"following_count":          followingCount,
		"background_upload_ids":    bgUploadIDs,
		"avatar_base64":            avatarBase64,
		"background_images_base64": backgroundImagesBase64,
	})
}

func (h *ProfileHandler) EditProfile(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost && r.Method != http.MethodPut {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	h.SetupProfile(w, r)
}

func (h *ProfileHandler) SaveBackgrounds(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}
	accountID, _, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}
	var req SaveBackgroundsRequest
	if err := decodeStrictJSON(r, &req); err != nil || len(req.UploadIDs) > 5 {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	cleanIDs := make([]string, 0, len(req.UploadIDs))
	for _, id := range req.UploadIDs {
		cleanID := strings.TrimSpace(id)
		if !isValidUUID(cleanID) {
			middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
			return
		}
		cleanIDs = append(cleanIDs, cleanID)
	}

	ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
	defer cancel()

	if h.DB != nil {
		tx, err := h.DB.BeginTx(ctx, pgx.TxOptions{})
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
		defer tx.Rollback(ctx)
		_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_api_role")
		_, _ = tx.Exec(ctx, "SELECT set_config('app.current_account_id', $1, true)", accountID)

		for _, cleanID := range cleanIDs {
			var owned bool
			_ = tx.QueryRow(ctx, `
				SELECT EXISTS (
					SELECT 1 FROM telefam_media_uploads
					WHERE upload_id = $1::uuid AND account_id = $2::uuid AND media_kind = 'background'
				)
			`, cleanID, accountID).Scan(&owned)
			if !owned {
				middleware.WriteSanitizedError(w, http.StatusForbidden, "An error has occurred. Please try again.")
				return
			}
		}

		_, err = tx.Exec(ctx, `DELETE FROM telefam_profile_backgrounds WHERE account_id = $1::uuid`, accountID)
		if err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}

		for idx, cleanID := range cleanIDs {
			_, err = tx.Exec(ctx, `
				INSERT INTO telefam_profile_backgrounds (account_id, slot_index, upload_id)
				VALUES ($1::uuid, $2, $3::uuid)
			`, accountID, idx, cleanID)
			if err != nil {
				middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
				return
			}
		}

		if err := tx.Commit(ctx); err != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
	}

	writeJSON(w, http.StatusOK, map[string]any{
		"status": "saved",
		"count":  len(cleanIDs),
	})
}

func (h *ProfileHandler) UploadAvatar(w http.ResponseWriter, r *http.Request) {
	h.handleMediaUpload(w, r, "avatar")
}

func (h *ProfileHandler) UploadMedia(w http.ResponseWriter, r *http.Request) {
	kind := strings.ToLower(strings.TrimSpace(r.URL.Query().Get("kind")))
	if kind != "avatar" && kind != "background" && kind != "post" {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}
	h.handleMediaUpload(w, r, kind)
}

// Reusable isolated media upload sanitizer for avatars, profile backgrounds, and future posts.
func (h *ProfileHandler) handleMediaUpload(w http.ResponseWriter, r *http.Request, mediaKind string) {
	if r.Method != http.MethodPost {
		middleware.WriteSanitizedError(w, http.StatusMethodNotAllowed, "An error has occurred.")
		return
	}

	// Isolated upload timeout (5 seconds max)
	ctx, cancel := context.WithTimeout(r.Context(), 5*time.Second)
	defer cancel()

	accountID, deviceFP, ok := AuthenticateBearer(r, h.Engine, h.DB)
	if !ok {
		middleware.WriteSanitizedError(w, http.StatusUnauthorized, "An error has occurred. Please try again.")
		return
	}

	if h.Guard != nil {
		ipFP, _ := h.Engine.HashIPFingerprint(middleware.ExtractClientIP(r), r.UserAgent())
		allowed, riskBlocked := h.Guard.CheckAndScore(ctx, accountID, deviceFP, ipFP, "media")
		if !allowed || riskBlocked {
			middleware.WriteSanitizedError(w, http.StatusTooManyRequests, "Too many requests. Please wait before trying again.")
			return
		}
	}

	const maxUploadBytes = 2 * 1024 * 1024
	limited := io.LimitReader(r.Body, maxUploadBytes+1)
	raw, err := io.ReadAll(limited)
	if err != nil || len(raw) == 0 || len(raw) > maxUploadBytes {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	// Verify real MIME type from content bytes (not headers)
	mimeType := http.DetectContentType(raw)
	if mimeType != "image/jpeg" && mimeType != "image/png" {
		middleware.WriteSanitizedError(w, http.StatusUnsupportedMediaType, "An error has occurred. Please try again.")
		return
	}

	// Guard against image decompression bombs before full decode
	cfg, _, err := image.DecodeConfig(bytes.NewReader(raw))
	if err != nil || cfg.Width <= 0 || cfg.Height <= 0 || cfg.Width > 4096 || cfg.Height > 4096 {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	// Isolated decode + clean re-encode (strips EXIF, comments, and embedded payloads)
	decoded, _, err := image.Decode(bytes.NewReader(raw))
	if err != nil {
		middleware.WriteSanitizedError(w, http.StatusBadRequest, "An error has occurred. Please try again.")
		return
	}

	var reencoded bytes.Buffer
	if err := jpeg.Encode(&reencoded, decoded, &jpeg.Options{Quality: 85}); err != nil {
		middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
		return
	}
	cleanBytes := reencoded.Bytes()

	fingerprint, err := h.Engine.FingerprintUpload(cleanBytes, "image/jpeg")
	if err != nil {
		middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
		return
	}

	// Compress + encrypt at rest using C++ AES-256-GCM
	var compressed bytes.Buffer
	zw, _ := zlib.NewWriterLevel(&compressed, zlib.BestCompression)
	_, _ = zw.Write(cleanBytes)
	_ = zw.Close()

	sealed, err := h.Engine.SealAtRest(compressed.Bytes(), []byte(mediaKind+":v1:"+fingerprint))
	if err != nil {
		middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
		return
	}

	uploadID := fingerprint[:32]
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
			INSERT INTO telefam_media_uploads (account_id, media_kind, upload_fingerprint, mime_type, byte_size, compressed_encrypted)
			VALUES ($1::uuid, $2, $3, 'image/jpeg', $4, $5)
			RETURNING upload_id::text
		`, accountID, mediaKind, fingerprint, len(cleanBytes), sealed).Scan(&uploadID)
		if err != nil || tx.Commit(ctx) != nil {
			middleware.WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			return
		}
	}

	writeJSON(w, http.StatusOK, AvatarUploadResponse{
		UploadID:    uploadID,
		Fingerprint: fingerprint,
		MimeType:    "image/jpeg",
		ByteSize:    len(cleanBytes),
	})
}
