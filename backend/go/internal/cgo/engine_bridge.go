package cgo

/*
#cgo CFLAGS: -I../../../../core-engine/include
#cgo LDFLAGS: -L../../../../core-engine/build -ltelefam_engine -Wl,-rpath,$ORIGIN
#include "telefam_c_api.h"
#include <stdlib.h>
*/
import "C"
import (
	"errors"
	"time"
	"unsafe"
)

type Engine struct {
	ptr *C.TelefamEngine
}

type CooldownResult struct {
	Allowed         bool
	RetryAfterSec   int64
	NextCooldownSec int32
	Stage           int32
}

type OtpChallenge struct {
	Code       string
	LinkToken  string
	OtpDigest  string
	LinkDigest string
}

func NewEngine(masterKey []byte) (*Engine, error) {
	if len(masterKey) < 16 {
		return nil, errors.New("invalid key length")
	}
	ptr := C.telefam_engine_create((*C.uint8_t)(unsafe.Pointer(&masterKey[0])), C.size_t(len(masterKey)))
	if ptr == nil {
		return nil, errors.New("engine init failed")
	}
	return &Engine{ptr: ptr}, nil
}

func (e *Engine) Close() {
	if e != nil && e.ptr != nil {
		C.telefam_engine_destroy(e.ptr)
		e.ptr = nil
	}
}

func (e *Engine) HashDeviceFingerprint(deviceName, model, manufacturer, hardware, board, imei, androidID string) (string, error) {
	cName := C.CString(deviceName)
	cModel := C.CString(model)
	cMfg := C.CString(manufacturer)
	cHw := C.CString(hardware)
	cBoard := C.CString(board)
	cImei := C.CString(imei)
	cAid := C.CString(androidID)
	defer func() {
		C.free(unsafe.Pointer(cName))
		C.free(unsafe.Pointer(cModel))
		C.free(unsafe.Pointer(cMfg))
		C.free(unsafe.Pointer(cHw))
		C.free(unsafe.Pointer(cBoard))
		C.free(unsafe.Pointer(cImei))
		C.free(unsafe.Pointer(cAid))
	}()

	var out [65]C.char
	st := C.telefam_hash_device_fingerprint(e.ptr, cName, cModel, cMfg, cHw, cBoard, cImei, cAid, &out[0], 65)
	if st != C.TELEFAM_OK {
		return "", errors.New(C.GoString(C.telefam_sanitize_error(st)))
	}
	return C.GoString(&out[0]), nil
}

func (e *Engine) HashIPFingerprint(remoteIP, userAgent string) (string, error) {
	cIP := C.CString(remoteIP)
	cUA := C.CString(userAgent)
	defer func() {
		C.free(unsafe.Pointer(cIP))
		C.free(unsafe.Pointer(cUA))
	}()

	var out [65]C.char
	st := C.telefam_hash_ip_fingerprint(e.ptr, cIP, cUA, &out[0], 65)
	if st != C.TELEFAM_OK {
		return "", errors.New(C.GoString(C.telefam_sanitize_error(st)))
	}
	return C.GoString(&out[0]), nil
}

func (e *Engine) CheckAndAdvanceCooldown(accountKey, deviceFp, ipFp string) CooldownResult {
	cAcc := C.CString(accountKey)
	cDev := C.CString(deviceFp)
	cIP := C.CString(ipFp)
	defer func() {
		C.free(unsafe.Pointer(cAcc))
		C.free(unsafe.Pointer(cDev))
		C.free(unsafe.Pointer(cIP))
	}()

	var retryAfter C.int64_t
	var nextCooldown C.int32_t
	var stage C.int32_t
	st := C.telefam_check_and_advance_cooldown(
		e.ptr, cAcc, cDev, cIP, C.int64_t(time.Now().Unix()),
		&retryAfter, &nextCooldown, &stage,
	)
	return CooldownResult{
		Allowed:         st == C.TELEFAM_OK,
		RetryAfterSec:   int64(retryAfter),
		NextCooldownSec: int32(nextCooldown),
		Stage:           int32(stage),
	}
}

func (e *Engine) GenerateOtpChallenge(email, deviceFp, ipFp string) (OtpChallenge, error) {
	cEmail := C.CString(email)
	cDev := C.CString(deviceFp)
	cIP := C.CString(ipFp)
	defer func() {
		C.free(unsafe.Pointer(cEmail))
		C.free(unsafe.Pointer(cDev))
		C.free(unsafe.Pointer(cIP))
	}()

	var otp [7]C.char
	var link [65]C.char
	var otpDig [65]C.char
	var linkDig [65]C.char

	st := C.telefam_generate_otp_challenge(
		e.ptr, cEmail, cDev, cIP, C.int64_t(time.Now().Unix()),
		&otp[0], &link[0], &otpDig[0], &linkDig[0],
	)
	if st != C.TELEFAM_OK {
		return OtpChallenge{}, errors.New(C.GoString(C.telefam_sanitize_error(st)))
	}
	return OtpChallenge{
		Code:       C.GoString(&otp[0]),
		LinkToken:  C.GoString(&link[0]),
		OtpDigest:  C.GoString(&otpDig[0]),
		LinkDigest: C.GoString(&linkDig[0]),
	}, nil
}

func (e *Engine) VerifyOtpDigest(email, otpInput, expectedDigest, deviceFp, boundDeviceFp string, expiresAtUnix int64) bool {
	cEmail := C.CString(email)
	cOtp := C.CString(otpInput)
	cExp := C.CString(expectedDigest)
	cDev := C.CString(deviceFp)
	cBound := C.CString(boundDeviceFp)
	defer func() {
		C.free(unsafe.Pointer(cEmail))
		C.free(unsafe.Pointer(cOtp))
		C.free(unsafe.Pointer(cExp))
		C.free(unsafe.Pointer(cDev))
		C.free(unsafe.Pointer(cBound))
	}()

	st := C.telefam_verify_otp_digest(
		e.ptr, cEmail, cOtp, cExp, cDev, cBound,
		C.int64_t(time.Now().Unix()), C.int64_t(expiresAtUnix),
	)
	return st == C.TELEFAM_OK
}

func (e *Engine) ComputeLinkDigest(email, linkToken string) (string, error) {
	cEmail := C.CString(email)
	cToken := C.CString(linkToken)
	defer func() {
		C.free(unsafe.Pointer(cEmail))
		C.free(unsafe.Pointer(cToken))
	}()

	var out [65]C.char
	st := C.telefam_compute_link_digest(e.ptr, cEmail, cToken, &out[0], 65)
	if st != C.TELEFAM_OK {
		return "", errors.New(C.GoString(C.telefam_sanitize_error(st)))
	}
	return C.GoString(&out[0]), nil
}

func (e *Engine) SealAtRest(plaintext, aad []byte) ([]byte, error) {
	if len(plaintext) == 0 {
		return nil, errors.New("empty plaintext")
	}
	out := make([]byte, len(plaintext)+32)
	var outLen C.size_t
	var aadPtr *C.uint8_t
	if len(aad) > 0 {
		aadPtr = (*C.uint8_t)(unsafe.Pointer(&aad[0]))
	}
	st := C.telefam_seal_at_rest(
		e.ptr,
		(*C.uint8_t)(unsafe.Pointer(&plaintext[0])), C.size_t(len(plaintext)),
		aadPtr, C.size_t(len(aad)),
		(*C.uint8_t)(unsafe.Pointer(&out[0])), C.size_t(len(out)),
		&outLen,
	)
	if st != C.TELEFAM_OK {
		return nil, errors.New(C.GoString(C.telefam_sanitize_error(st)))
	}
	return out[:int(outLen)], nil
}

func (e *Engine) OpenAtRest(sealed, aad []byte) ([]byte, error) {
	if len(sealed) == 0 {
		return nil, errors.New("empty ciphertext")
	}
	out := make([]byte, len(sealed))
	var outLen C.size_t
	var aadPtr *C.uint8_t
	if len(aad) > 0 {
		aadPtr = (*C.uint8_t)(unsafe.Pointer(&aad[0]))
	}
	st := C.telefam_open_at_rest(
		e.ptr,
		(*C.uint8_t)(unsafe.Pointer(&sealed[0])), C.size_t(len(sealed)),
		aadPtr, C.size_t(len(aad)),
		(*C.uint8_t)(unsafe.Pointer(&out[0])), C.size_t(len(out)),
		&outLen,
	)
	if st != C.TELEFAM_OK {
		return nil, errors.New(C.GoString(C.telefam_sanitize_error(st)))
	}
	return out[:int(outLen)], nil
}

func (e *Engine) ValidateAge13Plus(birthYear, birthMonth, birthDay int32) bool {
	now := time.Now().UTC()
	st := C.telefam_validate_age_13_plus(
		C.int32_t(birthYear),
		C.int32_t(birthMonth),
		C.int32_t(birthDay),
		C.int32_t(now.Year()),
		C.int32_t(now.Month()),
		C.int32_t(now.Day()),
	)
	return st == C.TELEFAM_OK
}

func (e *Engine) FingerprintUpload(imageBytes []byte, mimeType string) (string, error) {
	if len(imageBytes) == 0 {
		return "", errors.New("An error has occurred.")
	}
	cMime := C.CString(mimeType)
	defer C.free(unsafe.Pointer(cMime))

	var out [65]C.char
	st := C.telefam_fingerprint_upload(
		e.ptr,
		(*C.uint8_t)(unsafe.Pointer(&imageBytes[0])),
		C.size_t(len(imageBytes)),
		cMime,
		&out[0],
		65,
	)
	if st != C.TELEFAM_OK {
		return "", errors.New(C.GoString(C.telefam_sanitize_error(st)))
	}
	return C.GoString(&out[0]), nil
}

func (e *Engine) HashContactIdentifier(rawContact string) (string, error) {
	cRaw := C.CString(rawContact)
	defer C.free(unsafe.Pointer(cRaw))

	var out [65]C.char
	st := C.telefam_hash_contact_identifier(cRaw, &out[0], 65)
	if st != C.TELEFAM_OK {
		return "", errors.New(C.GoString(C.telefam_sanitize_error(st)))
	}
	return C.GoString(&out[0]), nil
}

func (e *Engine) EvaluateFollowRisk(actionsLast60s, actionsLastHour int32, minIntervalMs int64, ratioPct int32) int32 {
	return int32(C.telefam_evaluate_follow_risk(
		C.int32_t(actionsLast60s),
		C.int32_t(actionsLastHour),
		C.int64_t(minIntervalMs),
		C.int32_t(ratioPct),
	))
}

func (e *Engine) CompressPayload(input []byte) ([]byte, error) {
	if len(input) == 0 {
		out := make([]byte, 9)
		var outLen C.size_t
		st := C.telefam_compress_payload(nil, 0, (*C.uint8_t)(unsafe.Pointer(&out[0])), C.size_t(len(out)), &outLen)
		if st != C.TELEFAM_OK {
			return nil, errors.New(C.GoString(C.telefam_sanitize_error(st)))
		}
		return out[:int(outLen)], nil
	}
	out := make([]byte, len(input)+64)
	var outLen C.size_t
	st := C.telefam_compress_payload(
		(*C.uint8_t)(unsafe.Pointer(&input[0])),
		C.size_t(len(input)),
		(*C.uint8_t)(unsafe.Pointer(&out[0])),
		C.size_t(len(out)),
		&outLen,
	)
	if st != C.TELEFAM_OK {
		return nil, errors.New(C.GoString(C.telefam_sanitize_error(st)))
	}
	return out[:int(outLen)], nil
}

func (e *Engine) DecompressPayload(input []byte, maxOut int) ([]byte, error) {
	if len(input) == 0 || maxOut <= 0 {
		return nil, errors.New("invalid payload")
	}
	out := make([]byte, maxOut)
	var outLen C.size_t
	st := C.telefam_decompress_payload(
		(*C.uint8_t)(unsafe.Pointer(&input[0])),
		C.size_t(len(input)),
		C.size_t(maxOut),
		(*C.uint8_t)(unsafe.Pointer(&out[0])),
		C.size_t(len(out)),
		&outLen,
	)
	if st != C.TELEFAM_OK {
		return nil, errors.New(C.GoString(C.telefam_sanitize_error(st)))
	}
	return out[:int(outLen)], nil
}

func (e *Engine) CanonicalPairHMAC(accountA, accountB string) (string, error) {
	cA := C.CString(accountA)
	cB := C.CString(accountB)
	defer func() {
		C.free(unsafe.Pointer(cA))
		C.free(unsafe.Pointer(cB))
	}()
	var out [65]C.char
	st := C.telefam_canonical_pair_hmac(e.ptr, cA, cB, &out[0], 65)
	if st != C.TELEFAM_OK {
		return "", errors.New(C.GoString(C.telefam_sanitize_error(st)))
	}
	return C.GoString(&out[0]), nil
}

func (e *Engine) EvaluateChatRisk(msgs10s, msgs60s, distinctPeers5m int32, minIntervalMs int64) int32 {
	return int32(C.telefam_evaluate_chat_risk(
		C.int32_t(msgs10s),
		C.int32_t(msgs60s),
		C.int32_t(distinctPeers5m),
		C.int64_t(minIntervalMs),
	))
}

func SecureZero(buf []byte) {
	if len(buf) > 0 {
		C.telefam_secure_zero_bytes(unsafe.Pointer(&buf[0]), C.size_t(len(buf)))
	}
}
