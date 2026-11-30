package middleware

import (
	"compress/gzip"
	"encoding/json"
	"io"
	"net"
	"net/http"
	"os"
	"strings"
)

type SanitizedError struct {
	Error string `json:"error"`
}

func WriteSanitizedError(w http.ResponseWriter, status int, msg string) {
	if msg == "" {
		msg = "An error has occurred. Please try again."
	}
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.Header().Set("X-Content-Type-Options", "nosniff")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(SanitizedError{Error: msg})
}

func SecurityHeadersAndCompression(next http.Handler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		defer func() {
			if rec := recover(); rec != nil {
				WriteSanitizedError(w, http.StatusInternalServerError, "An error has occurred. Please try again.")
			}
		}()

		w.Header().Set("Strict-Transport-Security", "max-age=63072000; includeSubDomains; preload")
		w.Header().Set("X-Content-Type-Options", "nosniff")
		w.Header().Set("X-Frame-Options", "DENY")
		w.Header().Set("Referrer-Policy", "no-referrer")
		w.Header().Set("Cache-Control", "no-store")

		// Cap request body: 2.5 MiB for media, encrypted chat payloads, and Signal key bundles; 128 KiB for contact sync; 16 KiB for other JSON routes
		switch r.URL.Path {
		case "/v1/profile/avatar", "/v1/media/upload", "/v1/chats/send", "/v1/e2ee/keys/publish":
			r.Body = http.MaxBytesReader(w, r.Body, 2560*1024)
		case "/v1/contacts/sync":
			r.Body = http.MaxBytesReader(w, r.Body, 128*1024)
		case "/v1/chats/ws":
			// Do not wrap or gzip-compress WebSocket upgrade connections
			next.ServeHTTP(w, r)
			return
		default:
			r.Body = http.MaxBytesReader(w, r.Body, 16*1024)
		}

		if strings.EqualFold(r.Header.Get("Upgrade"), "websocket") {
			next.ServeHTTP(w, r)
			return
		}

		if strings.Contains(r.Header.Get("Accept-Encoding"), "gzip") {
			w.Header().Set("Content-Encoding", "gzip")
			gz := gzip.NewWriter(w)
			defer gz.Close()
			next.ServeHTTP(&gzipResponseWriter{ResponseWriter: w, Writer: gz}, r)
			return
		}
		next.ServeHTTP(w, r)
	})
}

func ExtractClientIP(r *http.Request) string {
	if os.Getenv("TELEFAM_TRUST_PROXY") == "true" {
		if xff := r.Header.Get("X-Forwarded-For"); xff != "" {
			parts := strings.Split(xff, ",")
			candidate := strings.TrimSpace(parts[0])
			if net.ParseIP(candidate) != nil {
				return candidate
			}
		}
	}
	host, _, err := net.SplitHostPort(r.RemoteAddr)
	if err == nil && net.ParseIP(host) != nil {
		return host
	}
	if ip := net.ParseIP(strings.TrimSpace(r.RemoteAddr)); ip != nil {
		return ip.String()
	}
	return r.RemoteAddr
}

type gzipResponseWriter struct {
	http.ResponseWriter
	Writer io.Writer
}

func (g *gzipResponseWriter) Write(b []byte) (int, error) {
	return g.Writer.Write(b)
}
