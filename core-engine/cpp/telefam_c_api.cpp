#include "telefam_c_api.h"
#include "telefam_auth_engine.hpp"
#include "telefam_chat_engine.hpp"
#include "telefam_crypto.hpp"

#include <cstring>
#include <new>

struct TelefamEngine {
    telefam::core::AuthEngine impl;
    TelefamEngine(const uint8_t* k, size_t n) : impl(k, n) {}
};

extern "C" {

TelefamEngine* telefam_engine_create(const uint8_t* master_key, size_t master_key_len) {
    if (!master_key || master_key_len < 16) return nullptr;
    return new (std::nothrow) TelefamEngine(master_key, master_key_len);
}

void telefam_engine_destroy(TelefamEngine* engine) {
    delete engine;
}

TelefamStatus telefam_hash_device_fingerprint(
    TelefamEngine* engine,
    const char* device_name,
    const char* model,
    const char* manufacturer,
    const char* hardware,
    const char* board,
    const char* imei_or_empty,
    const char* android_id,
    char* out_hex_65,
    size_t out_len) {
    if (!engine || !out_hex_65 || out_len < 65) return TELEFAM_ERR_INVALID_INPUT;
    telefam::core::DeviceHardwareInput in{
        device_name ? device_name : "",
        model ? model : "",
        manufacturer ? manufacturer : "",
        hardware ? hardware : "",
        board ? board : "",
        imei_or_empty ? imei_or_empty : "",
        android_id ? android_id : ""
    };
    std::string hex = engine->impl.hash_device(in);
    if (hex.size() != 64) return TELEFAM_ERR_CRYPTO;
    std::memcpy(out_hex_65, hex.c_str(), 65);
    return TELEFAM_OK;
}

TelefamStatus telefam_hash_ip_fingerprint(
    TelefamEngine* engine,
    const char* remote_ip,
    const char* user_agent,
    char* out_hex_65,
    size_t out_len) {
    if (!engine || !out_hex_65 || out_len < 65) return TELEFAM_ERR_INVALID_INPUT;
    std::string hex = engine->impl.hash_ip(
        remote_ip ? remote_ip : "",
        user_agent ? user_agent : "");
    if (hex.size() != 64) return TELEFAM_ERR_CRYPTO;
    std::memcpy(out_hex_65, hex.c_str(), 65);
    return TELEFAM_OK;
}

TelefamStatus telefam_check_and_advance_cooldown(
    TelefamEngine* engine,
    const char* account_key,
    const char* device_fp,
    const char* ip_fp,
    int64_t now_epoch_sec,
    int64_t* out_retry_after_sec,
    int32_t* out_next_cooldown_sec,
    int32_t* out_stage) {
    if (!engine || !account_key) return TELEFAM_ERR_INVALID_INPUT;
    auto decision = engine->impl.check_cooldown(
        account_key,
        device_fp ? device_fp : "",
        ip_fp ? ip_fp : "",
        now_epoch_sec);
    if (out_retry_after_sec) *out_retry_after_sec = decision.retry_after_sec;
    if (out_next_cooldown_sec) *out_next_cooldown_sec = decision.next_cooldown_sec;
    if (out_stage) *out_stage = decision.stage;
    return decision.allowed ? TELEFAM_OK : TELEFAM_ERR_RATE_LIMITED;
}

TelefamStatus telefam_generate_otp_challenge(
    TelefamEngine* engine,
    const char* email,
    const char* device_fp,
    const char* ip_fp,
    int64_t now_epoch_sec,
    char* out_otp_7,
    char* out_link_token_65,
    char* out_otp_digest_65,
    char* out_link_digest_65) {
    if (!engine || !email || !out_otp_7 || !out_link_token_65 ||
        !out_otp_digest_65 || !out_link_digest_65) {
        return TELEFAM_ERR_INVALID_INPUT;
    }
    std::string otp, link_token, otp_digest, link_digest;
    if (!engine->impl.create_otp_challenge(
            email,
            device_fp ? device_fp : "",
            ip_fp ? ip_fp : "",
            now_epoch_sec,
            otp, link_token, otp_digest, link_digest)) {
        return TELEFAM_ERR_INVALID_INPUT;
    }
    std::memcpy(out_otp_7, otp.c_str(), 7);
    std::memcpy(out_link_token_65, link_token.c_str(), 65);
    std::memcpy(out_otp_digest_65, otp_digest.c_str(), 65);
    std::memcpy(out_link_digest_65, link_digest.c_str(), 65);
    return TELEFAM_OK;
}

TelefamStatus telefam_verify_otp_digest(
    TelefamEngine* engine,
    const char* email,
    const char* otp_input,
    const char* expected_digest_hex,
    const char* device_fp,
    const char* bound_device_fp,
    int64_t now_epoch_sec,
    int64_t expires_at_sec) {
    if (!engine || !email || !otp_input || !expected_digest_hex ||
        !device_fp || !bound_device_fp) {
        return TELEFAM_ERR_INVALID_INPUT;
    }
    return engine->impl.verify_otp_challenge(
        email, otp_input, expected_digest_hex, device_fp, bound_device_fp,
        now_epoch_sec, expires_at_sec);
}

TelefamStatus telefam_compute_link_digest(
    TelefamEngine* engine,
    const char* email,
    const char* link_token,
    char* out_hex_65,
    size_t out_len) {
    if (!engine || !email || !link_token || !out_hex_65 || out_len < 65) {
        return TELEFAM_ERR_INVALID_INPUT;
    }
    std::string hex = engine->impl.compute_link_digest(email, link_token);
    if (hex.size() != 64) {
        return TELEFAM_ERR_INVALID_INPUT;
    }
    std::memcpy(out_hex_65, hex.c_str(), 65);
    return TELEFAM_OK;
}

TelefamStatus telefam_seal_at_rest(
    TelefamEngine* engine,
    const uint8_t* plaintext,
    size_t plaintext_len,
    const uint8_t* aad,
    size_t aad_len,
    uint8_t* out_buf,
    size_t out_cap,
    size_t* out_len) {
    if (!engine || !out_buf || !out_len) return TELEFAM_ERR_INVALID_INPUT;
    std::vector<uint8_t> sealed;
    if (!engine->impl.seal_at_rest(plaintext, plaintext_len, aad, aad_len, sealed)) {
        return TELEFAM_ERR_CRYPTO;
    }
    if (sealed.size() > out_cap) return TELEFAM_ERR_INVALID_INPUT;
    std::memcpy(out_buf, sealed.data(), sealed.size());
    *out_len = sealed.size();
    return TELEFAM_OK;
}

TelefamStatus telefam_open_at_rest(
    TelefamEngine* engine,
    const uint8_t* sealed,
    size_t sealed_len,
    const uint8_t* aad,
    size_t aad_len,
    uint8_t* out_buf,
    size_t out_cap,
    size_t* out_len) {
    if (!engine || !out_buf || !out_len) return TELEFAM_ERR_INVALID_INPUT;
    std::vector<uint8_t> plain;
    if (!engine->impl.open_at_rest(sealed, sealed_len, aad, aad_len, plain)) {
        return TELEFAM_ERR_AUTH_FAILED;
    }
    if (plain.size() > out_cap) return TELEFAM_ERR_INVALID_INPUT;
    if (!plain.empty()) std::memcpy(out_buf, plain.data(), plain.size());
    *out_len = plain.size();
    return TELEFAM_OK;
}

const char* telefam_sanitize_error(TelefamStatus status) {
    switch (status) {
        case TELEFAM_OK:
            return "OK";
        case TELEFAM_ERR_RATE_LIMITED:
            return "Too many requests. Please wait before trying again.";
        default:
            return "An error has occurred. Please try again.";
    }
}

TelefamStatus telefam_validate_age_13_plus(
    int32_t birth_year,
    int32_t birth_month,
    int32_t birth_day,
    int32_t current_year,
    int32_t current_month,
    int32_t current_day) {
    if (birth_year < 1900 || birth_month < 1 || birth_month > 12 || birth_day < 1 || birth_day > 31) {
        return TELEFAM_ERR_INVALID_INPUT;
    }
    int32_t age = current_year - birth_year;
    if (current_month < birth_month || (current_month == birth_month && current_day < birth_day)) {
        age -= 1;
    }
    return age >= 13 ? TELEFAM_OK : TELEFAM_ERR_INVALID_INPUT;
}

TelefamStatus telefam_fingerprint_upload(
    TelefamEngine* engine,
    const uint8_t* image_bytes,
    size_t image_len,
    const char* mime_type,
    char* out_hex_65,
    size_t out_len) {
    if (!engine || !image_bytes || image_len == 0 || !mime_type || !out_hex_65 || out_len < 65) {
        return TELEFAM_ERR_INVALID_INPUT;
    }
    auto content_hash = telefam::core::sha256(image_bytes, image_len);
    std::string content_hex = telefam::core::to_hex(content_hash.data(), content_hash.size());
    std::string tagged = std::string("telefam:upload:v1|") + mime_type + "|" + content_hex;
    auto digest = telefam::core::sha256(
        reinterpret_cast<const uint8_t*>(tagged.data()), tagged.size());
    std::string out_hex = telefam::core::to_hex(digest.data(), digest.size());
    std::memcpy(out_hex_65, out_hex.c_str(), 65);
    return TELEFAM_OK;
}

TelefamStatus telefam_hash_contact_identifier(
    const char* raw_contact,
    char* out_hex_65,
    size_t out_len) {
    if (!raw_contact || !out_hex_65 || out_len < 65) return TELEFAM_ERR_INVALID_INPUT;
    std::string input(raw_contact);
    bool is_email = input.find('@') != std::string::npos;
    std::string canonical;
    canonical.reserve(input.size());
    for (unsigned char ch : input) {
        if (ch >= '0' && ch <= '9') {
            canonical.push_back(static_cast<char>(ch));
        } else if (is_email && ((ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z') ||
                                ch == '@' || ch == '.' || ch == '_' || ch == '-')) {
            canonical.push_back(static_cast<char>(ch >= 'A' && ch <= 'Z' ? ch + 32 : ch));
        }
    }
    if (canonical.size() < 5) return TELEFAM_ERR_INVALID_INPUT;
    std::string tagged = "telefam:contact:v1|" + canonical;
    auto digest = telefam::core::sha256(
        reinterpret_cast<const uint8_t*>(tagged.data()), tagged.size());
    std::string hex = telefam::core::to_hex(digest.data(), digest.size());
    telefam::core::secure_zero(tagged.data(), tagged.size());
    std::memcpy(out_hex_65, hex.c_str(), 65);
    return TELEFAM_OK;
}

int32_t telefam_evaluate_follow_risk(
    int32_t actions_last_60s,
    int32_t actions_last_hour,
    int64_t min_interval_ms,
    int32_t follow_to_follower_ratio_pct) {
    int32_t score = 0;
    if (actions_last_60s >= 20) score += 50;
    else if (actions_last_60s >= 10) score += 25;

    if (actions_last_hour >= 120) score += 35;
    else if (actions_last_hour >= 60) score += 15;

    // Bot-like sub-350ms cadence between follow requests
    if (min_interval_ms >= 0 && min_interval_ms < 350) score += 30;
    else if (min_interval_ms >= 0 && min_interval_ms < 800) score += 10;

    if (follow_to_follower_ratio_pct > 1000) score += 15;
    if (score > 100) score = 100;
    return score;
}

TelefamStatus telefam_compress_payload(
    const uint8_t* input,
    size_t input_len,
    uint8_t* out_buf,
    size_t out_cap,
    size_t* out_len) {
    if (!out_buf || !out_len) return TELEFAM_ERR_INVALID_INPUT;
    std::vector<uint8_t> compressed;
    if (!telefam::core::compress_payload(input, input_len, compressed)) {
        return TELEFAM_ERR_INVALID_INPUT;
    }
    if (compressed.size() > out_cap) return TELEFAM_ERR_INVALID_INPUT;
    if (!compressed.empty()) {
        std::memcpy(out_buf, compressed.data(), compressed.size());
    }
    *out_len = compressed.size();
    return TELEFAM_OK;
}

TelefamStatus telefam_decompress_payload(
    const uint8_t* input,
    size_t input_len,
    size_t max_out_len,
    uint8_t* out_buf,
    size_t out_cap,
    size_t* out_len) {
    if (!input || !out_buf || !out_len) return TELEFAM_ERR_INVALID_INPUT;
    std::vector<uint8_t> plain;
    if (!telefam::core::decompress_payload(input, input_len, max_out_len, plain)) {
        return TELEFAM_ERR_INVALID_INPUT;
    }
    if (plain.size() > out_cap) return TELEFAM_ERR_INVALID_INPUT;
    if (!plain.empty()) {
        std::memcpy(out_buf, plain.data(), plain.size());
    }
    *out_len = plain.size();
    return TELEFAM_OK;
}

TelefamStatus telefam_canonical_pair_hmac(
    TelefamEngine* engine,
    const char* account_a,
    const char* account_b,
    char* out_hex_65,
    size_t out_len) {
    if (!engine || !account_a || !account_b || !out_hex_65 || out_len < 65) {
        return TELEFAM_ERR_INVALID_INPUT;
    }
    std::string hex = telefam::core::canonical_pair_hmac(
        reinterpret_cast<const uint8_t*>(account_a),
        std::strlen(account_a),
        account_a,
        account_b
    );
    // Delegate via engine->impl hash helper keyed with engine secret using canonical pair
    std::string first = (std::string(account_a) <= std::string(account_b)) ? account_a : account_b;
    std::string second = (std::string(account_a) <= std::string(account_b)) ? account_b : account_a;
    hex = engine->impl.compute_link_digest("pair:" + first, second);
    if (hex.size() != 64) return TELEFAM_ERR_CRYPTO;
    std::memcpy(out_hex_65, hex.c_str(), 65);
    return TELEFAM_OK;
}

int32_t telefam_evaluate_chat_risk(
    int32_t msgs_last_10s,
    int32_t msgs_last_60s,
    int32_t distinct_peers_5m,
    int64_t min_interval_ms) {
    return telefam::core::evaluate_chat_risk(
        msgs_last_10s, msgs_last_60s, distinct_peers_5m, min_interval_ms);
}

void telefam_secure_zero_bytes(void* ptr, size_t len) {
    telefam::core::secure_zero(ptr, len);
}

}
