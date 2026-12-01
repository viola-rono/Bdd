package handler

import (
	"bytes"
	"encoding/base64"
	"image"
	"image/jpeg"
	"testing"
)

func TestEncodeAvatarThumbnailBoundsOutput(t *testing.T) {
	source := image.NewRGBA(image.Rect(0, 0, 640, 320))
	var input bytes.Buffer
	if err := jpeg.Encode(&input, source, &jpeg.Options{Quality: 90}); err != nil {
		t.Fatalf("encode fixture: %v", err)
	}

	encoded := encodeAvatarThumbnail(input.Bytes())
	if encoded == "" {
		t.Fatal("expected a thumbnail")
	}
	thumbnailBytes, err := base64.StdEncoding.DecodeString(encoded)
	if err != nil {
		t.Fatalf("decode base64 thumbnail: %v", err)
	}
	config, _, err := image.DecodeConfig(bytes.NewReader(thumbnailBytes))
	if err != nil {
		t.Fatalf("decode thumbnail config: %v", err)
	}
	if config.Width > 128 || config.Height > 128 {
		t.Fatalf("thumbnail exceeds 128px bounds: %dx%d", config.Width, config.Height)
	}
	if config.Width != 128 || config.Height != 64 {
		t.Fatalf("unexpected thumbnail dimensions: %dx%d", config.Width, config.Height)
	}
}

func TestEncodeAvatarThumbnailRejectsInvalidAndOversizedInput(t *testing.T) {
	if got := encodeAvatarThumbnail([]byte("not an image")); got != "" {
		t.Fatal("expected invalid image data to be rejected")
	}
	if got := encodeAvatarThumbnail(make([]byte, maxStoredMediaBytes+1)); got != "" {
		t.Fatal("expected oversized image data to be rejected")
	}
}
