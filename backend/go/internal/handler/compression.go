package handler

import (
	"bytes"
	"compress/zlib"
	"fmt"
	"io"
)

const maxDecompressedMediaBytes = 2 * 1024 * 1024

func decompressZlibBytes(compressed []byte) ([]byte, error) {
	zr, err := zlib.NewReader(bytes.NewReader(compressed))
	if err != nil {
		return nil, err
	}
	defer zr.Close()

	plain, err := io.ReadAll(io.LimitReader(zr, maxDecompressedMediaBytes+1))
	if err != nil {
		return nil, err
	}
	if len(plain) > maxDecompressedMediaBytes {
		return nil, fmt.Errorf("decompressed media exceeds %d bytes", maxDecompressedMediaBytes)
	}
	return plain, nil
}
