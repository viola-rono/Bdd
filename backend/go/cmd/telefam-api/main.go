package main

import (
	"context"
	"crypto/rand"
	"crypto/tls"
	"encoding/hex"
	"log"
	"net/http"
	"os"
	"os/signal"
	"syscall"
	"time"

	"github.com/jackc/pgx/v5/pgxpool"
	"telefam.company/backend/internal/cgo"
	"telefam.company/backend/internal/handler"
	"telefam.company/backend/internal/middleware"
)

func main() {
	masterKeyHex := os.Getenv("TELEFAM_MASTER_KEY_HEX")
	var masterKey []byte
	if masterKeyHex != "" {
		var err error
		masterKey, err = hex.DecodeString(masterKeyHex)
		if err != nil || len(masterKey) < 32 {
			log.Fatal("invalid master key configuration")
		}
	} else {
		masterKey = make([]byte, 32)
		if _, err := rand.Read(masterKey); err != nil {
			log.Fatal("failed to initialize ephemeral master key")
		}
	}

	engine, err := cgo.NewEngine(masterKey)
	if err != nil {
		log.Fatal("failed to start core engine")
	}
	defer engine.Close()

	var pool *pgxpool.Pool
	if dsn := os.Getenv("TELEFAM_DATABASE_URL"); dsn != "" {
		pool, err = pgxpool.New(context.Background(), dsn)
		if err != nil {
			log.Fatal("database connection failed")
		}
		defer pool.Close()
	}

	rateGuard := handler.NewRateGuard(engine, pool)

	authHandler := &handler.AuthHandler{
		Engine:         engine,
		DB:             pool,
		GoogleClientID: os.Getenv("GOOGLE_WEB_CLIENT_ID"),
		PublicBaseURL:  os.Getenv("TELEFAM_PUBLIC_URL"),
	}
	profileHandler := &handler.ProfileHandler{
		Engine: engine,
		DB:     pool,
		Guard:  rateGuard,
	}
	contactsHandler := &handler.ContactsHandler{
		Engine: engine,
		DB:     pool,
		Guard:  rateGuard,
	}
	usersHandler := &handler.UsersHandler{
		Engine: engine,
		DB:     pool,
		Guard:  rateGuard,
	}
	wsHub := handler.NewWSHub(engine, pool, rateGuard)
	preferencesHandler := &handler.PreferencesHandler{
		Engine: engine,
		DB:     pool,
		Guard:  rateGuard,
		Hub:    wsHub,
	}
	fcmHandler := &handler.FCMHandler{
		Engine: engine,
		DB:     pool,
		Guard:  rateGuard,
		Hub:    wsHub,
	}
	chatHandler := &handler.ChatHandler{
		Engine: engine,
		DB:     pool,
		Guard:  rateGuard,
		Hub:    wsHub,
		FCM:    fcmHandler,
	}

	mux := http.NewServeMux()
	mux.HandleFunc("/v1/auth/otp/send", authHandler.SendOTP)
	mux.HandleFunc("/v1/auth/otp/verify", authHandler.VerifyOTP)
	mux.HandleFunc("/v1/auth/link/verify", authHandler.VerifyLink)
	mux.HandleFunc("/v1/auth/google", authHandler.VerifyGoogle)
	mux.HandleFunc("/v1/auth/refresh", authHandler.RefreshSession)
	mux.HandleFunc("/v1/auth/logout", authHandler.Logout)
	mux.HandleFunc("/v1/profile/setup", profileHandler.SetupProfile)
	mux.HandleFunc("/v1/profile/me", profileHandler.GetProfile)
	mux.HandleFunc("/v1/profile/edit", profileHandler.EditProfile)
	mux.HandleFunc("/v1/profile/avatar", profileHandler.UploadAvatar)
	mux.HandleFunc("/v1/profile/backgrounds", profileHandler.SaveBackgrounds)
	mux.HandleFunc("/v1/media/upload", profileHandler.UploadMedia)
	mux.HandleFunc("/v1/contacts/discover", contactsHandler.Discover)
	mux.HandleFunc("/v1/contacts/sync", contactsHandler.SyncContacts)
	mux.HandleFunc("/v1/contacts/follow", contactsHandler.Follow)
	mux.HandleFunc("/v1/contacts/unfollow", contactsHandler.Unfollow)
	mux.HandleFunc("/v1/users/profile", usersHandler.GetOtherUserProfile)
	mux.HandleFunc("/v1/users/follows", usersHandler.GetUserFollows)
	mux.HandleFunc("/v1/users/nickname", usersHandler.SetNickname)
	mux.HandleFunc("/v1/users/block", usersHandler.BlockUser)
	mux.HandleFunc("/v1/users/report", usersHandler.ReportUser)
	mux.HandleFunc("/v1/privacy/settings", preferencesHandler.PrivacySettings)
	mux.HandleFunc("/v1/chats/theme", preferencesHandler.ChatTheme)
	mux.HandleFunc("/v1/e2ee/keys/publish", chatHandler.PublishKeys)
	mux.HandleFunc("/v1/e2ee/keys/bundle", chatHandler.GetKeyBundle)
	mux.HandleFunc("/v1/e2ee/keys/prekey-count", chatHandler.PreKeyCount)
	mux.HandleFunc("/v1/chats/conversations", chatHandler.ListConversations)
	mux.HandleFunc("/v1/chats/open", chatHandler.OpenConversation)
	mux.HandleFunc("/v1/chats/messages", chatHandler.GetMessagesPaged)
	mux.HandleFunc("/v1/chats/send", chatHandler.SendMessage)
	mux.HandleFunc("/v1/chats/react", chatHandler.ReactToMessage)
	mux.HandleFunc("/v1/chats/edit", chatHandler.EditMessage)
	mux.HandleFunc("/v1/chats/pin", chatHandler.PinMessage)
	mux.HandleFunc("/v1/chats/delete", chatHandler.DeleteMessage)
	mux.HandleFunc("/v1/chats/peer-privacy", chatHandler.GetPeerPrivacy)
	mux.HandleFunc("/v1/chats/receipt", chatHandler.UpdateReceipt)
	mux.HandleFunc("/v1/chats/voice-once/consume", chatHandler.ConsumeViewOnce)
	mux.HandleFunc("/v1/chats/disappearing", chatHandler.SetDisappearing)
	mux.HandleFunc("/v1/chats/mute", chatHandler.MuteConversation)
	mux.HandleFunc("/v1/chats/shared", chatHandler.GetSharedMedia)
	mux.HandleFunc("/v1/chats/ws", wsHub.HandleWS)
	mux.HandleFunc("/v1/push/register", fcmHandler.RegisterToken)
	mux.HandleFunc("/healthz", func(w http.ResponseWriter, _ *http.Request) {
		w.WriteHeader(http.StatusOK)
		_, _ = w.Write([]byte(`{"status":"ok"}`))
	})

	addr := os.Getenv("TELEFAM_LISTEN_ADDR")
	if addr == "" {
		if port := os.Getenv("PORT"); port != "" {
			addr = ":" + port
		} else {
			addr = ":8080"
		}
	}

	srv := &http.Server{
		Addr:              addr,
		Handler:           middleware.SecurityHeadersAndCompression(mux),
		ReadHeaderTimeout: 5 * time.Second,
		ReadTimeout:       10 * time.Second,
		WriteTimeout:      10 * time.Second,
		IdleTimeout:       60 * time.Second,
		TLSConfig: &tls.Config{
			MinVersion: tls.VersionTLS13,
		},
	}

	go func() {
		cert := os.Getenv("TELEFAM_TLS_CERT")
		key := os.Getenv("TELEFAM_TLS_KEY")
		if cert != "" && key != "" {
			if err := srv.ListenAndServeTLS(cert, key); err != nil && err != http.ErrServerClosed {
				log.Fatal("server error")
			}
		} else {
			if err := srv.ListenAndServe(); err != nil && err != http.ErrServerClosed {
				log.Fatal("server error")
			}
		}
	}()

	stop := make(chan os.Signal, 1)
	signal.Notify(stop, syscall.SIGINT, syscall.SIGTERM)
	<-stop

	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()
	_ = srv.Shutdown(ctx)
}
