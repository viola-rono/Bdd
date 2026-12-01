package handler

import (
	"bytes"
	"compress/zlib"
	"encoding/base64"
	"image"
	"image/color"
	"image/jpeg"
	_ "image/png"
	"io"

	"telefam.company/backend/internal/cgo"
)

const maxStoredMediaBytes = 2 * 1024 * 1024

func openCompressedMedia(engine *cgo.Engine, sealed []byte, aad string) []byte {
	if engine == nil || len(sealed) == 0 {
		return nil
	}
	compressed, err := engine.OpenAtRest(sealed, []byte(aad))
	if err != nil || len(compressed) == 0 {
		return nil
	}
	reader, err := zlib.NewReader(bytes.NewReader(compressed))
	if err != nil {
		return nil
	}
	defer reader.Close()
	plain, err := io.ReadAll(io.LimitReader(reader, maxStoredMediaBytes+1))
	if err != nil || len(plain) == 0 || len(plain) > maxStoredMediaBytes {
		return nil
	}
	return plain
}

func encodeAvatarThumbnail(raw []byte) string {
	if len(raw) == 0 || len(raw) > maxStoredMediaBytes {
		return ""
	}
	source, _, err := image.Decode(bytes.NewReader(raw))
	if err != nil {
		return ""
	}
	bounds := source.Bounds()
	width, height := bounds.Dx(), bounds.Dy()
	if width <= 0 || height <= 0 || width > 4096 || height > 4096 {
		return ""
	}
	const maxDimension = 128
	scale := float64(maxDimension) / float64(max(width, height))
	if scale > 1 {
		scale = 1
	}
	outWidth := int(float64(width) * scale)
	outHeight := int(float64(height) * scale)
	if outWidth < 1 {
		outWidth = 1
	}
	if outHeight < 1 {
		outHeight = 1
	}
	thumbnail := image.NewRGBA(image.Rect(0, 0, outWidth, outHeight))
	for y := 0; y < outHeight; y++ {
		sourceY := bounds.Min.Y + y*height/outHeight
		for x := 0; x < outWidth; x++ {
			sourceX := bounds.Min.X + x*width/outWidth
			thumbnail.Set(x, y, color.NRGBAModel.Convert(source.At(sourceX, sourceY)))
		}
	}
	var encoded bytes.Buffer
	if err := jpeg.Encode(&encoded, thumbnail, &jpeg.Options{Quality: 65}); err != nil {
		return ""
	}
	return base64.StdEncoding.EncodeToString(encoded.Bytes())
}

func sealedAvatarThumbnailBase64(engine *cgo.Engine, sealed []byte, fingerprint string) string {
	if fingerprint == "" {
		return ""
	}
	raw := openCompressedMedia(engine, sealed, "avatar:v1:"+fingerprint)
	return encodeAvatarThumbnail(raw)
}
