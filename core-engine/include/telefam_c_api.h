#ifndef TELEFAM_C_API_H
#define TELEFAM_C_API_H

#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

#if defined(__GNUC__) || defined(__clang__)
#define TELEFAM_EXPORT __attribute__((visibility("default")))
#else
#define TELEFAM_EXPORT
#endif

typedef struct TelefamEngine TelefamEngine;

typedef enum TelefamStatus {
    TELEFAM_OK = 0,
    TELEFAM_ERR_GENERIC = 1,
    TELEFAM_ERR_RATE_LIMITED = 2,
    TELEFAM_ERR_INVALID_INPUT = 3,
    TELEFAM_ERR_AUTH_FAILED = 4,
    TELEFAM_ERR_EXPIRED = 5,
    TELEFAM_ERR_CRYPTO = 6
} TelefamStatus;

TELEFAM_EXPORT TelefamEngine* telefam_engine_create(const uint8_t* master_key, size_t master_key_len);
TELEFAM_EXPORT void telefam_engine_destroy(TelefamEngine* engine);

TELEFAM_EXPORT TelefamStatus telefam_hash_device_fingerprint(
    TelefamEngine* engine,
    const char* device_name,
    const char* model,
    const char* manufacturer,
    const char* hardware,
    const char* board,
    const char* imei_or_empty,
    const char* android_id,
    char* out_hex_65,
    size_t out_len
);

TELEFAM_EXPORT TelefamStatus telefam_hash_ip_fingerprint(
    TelefamEngine* engine,
    const char* remote_ip,
    const char* user_agent,
    char* out_hex_65,
    size_t out_len
);

TELEFAM_EXPORT TelefamStatus telefam_check_and_advance_cooldown(
    TelefamEngine* engine,
    const char* account_key,
    const char* device_fp,
    const char* ip_fp,
    int64_t now_epoch_sec,
    int64_t* out_retry_after_sec,
    int32_t* out_next_cooldown_sec,
    int32_t* out_stage
);

TELEFAM_EXPORT TelefamStatus telefam_generate_otp_challenge(
    TelefamEngine* engine,
    const char* email,
    const char* device_fp,
    const char* ip_fp,
    int64_t now_epoch_sec,
    char* out_otp_7,
    char* out_link_token_65,
    char* out_otp_digest_65,
    char* out_link_digest_65
);

TELEFAM_EXPORT TelefamStatus telefam_verify_otp_digest(
    TelefamEngine* engine,
    const char* email,
    const char* otp_input,
    const char* expected_digest_hex,
    const char* device_fp,
    const char* bound_device_fp,
    int64_t now_epoch_sec,
    int64_t expires_at_sec
);

TELEFAM_EXPORT TelefamStatus telefam_compute_link_digest(
    TelefamEngine* engine,
    const char* email,
    const char* link_token,
    char* out_hex_65,
    size_t out_len
);

TELEFAM_EXPORT TelefamStatus telefam_seal_at_rest(
    TelefamEngine* engine,
    const uint8_t* plaintext,
    size_t plaintext_len,
    const uint8_t* aad,
    size_t aad_len,
    uint8_t* out_buf,
    size_t out_cap,
    size_t* out_len
);

TELEFAM_EXPORT TelefamStatus telefam_open_at_rest(
    TelefamEngine* engine,
    const uint8_t* sealed,
    size_t sealed_len,
    const uint8_t* aad,
    size_t aad_len,
    uint8_t* out_buf,
    size_t out_cap,
    size_t* out_len
);

TELEFAM_EXPORT const char* telefam_sanitize_error(TelefamStatus status);

TELEFAM_EXPORT TelefamStatus telefam_validate_age_13_plus(
    int32_t birth_year,
    int32_t birth_month,
    int32_t birth_day,
    int32_t current_year,
    int32_t current_month,
    int32_t current_day
);

TELEFAM_EXPORT TelefamStatus telefam_fingerprint_upload(
    TelefamEngine* engine,
    const uint8_t* image_bytes,
    size_t image_len,
    const char* mime_type,
    char* out_hex_65,
    size_t out_len
);

TELEFAM_EXPORT TelefamStatus telefam_hash_contact_identifier(
    const char* raw_contact,
    char* out_hex_65,
    size_t out_len
);

TELEFAM_EXPORT int32_t telefam_evaluate_follow_risk(
    int32_t actions_last_60s,
    int32_t actions_last_hour,
    int64_t min_interval_ms,
    int32_t follow_to_follower_ratio_pct
);

TELEFAM_EXPORT TelefamStatus telefam_compress_payload(
    const uint8_t* input,
    size_t input_len,
    uint8_t* out_buf,
    size_t out_cap,
    size_t* out_len
);

TELEFAM_EXPORT TelefamStatus telefam_decompress_payload(
    const uint8_t* input,
    size_t input_len,
    size_t max_out_len,
    uint8_t* out_buf,
    size_t out_cap,
    size_t* out_len
);

TELEFAM_EXPORT TelefamStatus telefam_canonical_pair_hmac(
    TelefamEngine* engine,
    const char* account_a,
    const char* account_b,
    char* out_hex_65,
    size_t out_len
);

TELEFAM_EXPORT int32_t telefam_evaluate_chat_risk(
    int32_t msgs_last_10s,
    int32_t msgs_last_60s,
    int32_t distinct_peers_5m,
    int64_t min_interval_ms
);

TELEFAM_EXPORT void telefam_secure_zero_bytes(void* ptr, size_t len);

#ifdef __cplusplus
}
#endif

#endif
