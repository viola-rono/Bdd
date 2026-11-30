#include "telefam_auth_engine.hpp"
#include "telefam_crypto.hpp"

#include <algorithm>
#include <cctype>

namespace telefam::core {

namespace {

bool is_valid_email(const std::string& email) {
    if (email.size() < 5 || email.size() > 254) return false;
    auto at = email.find('@');
    if (at == std::string::npos || at == 0 || at == email.size() - 1) return false;
    if (email.find('@', at + 1) != std::string::npos) return false;
    auto dot = email.find('.', at + 2);
    if (dot == std::string::npos || dot >= email.size() - 1) return false;
    for (unsigned char c : email) {
        if (c <= 0x20 || c >= 0x7f) return false;
    }
    return true;
}

std::string normalize_email(const std::string& email) {
    std::string out;
    out.reserve(email.size());
    for (unsigned char c : email) {
        if (!std::isspace(c)) out.push_back(static_cast<char>(std::tolower(c)));
    }
    return out;
}

}  // namespace

AuthEngine::AuthEngine(const uint8_t* master_key, size_t master_key_len) {
    static constexpr uint8_t kFpInfo[] = "telefam:hkdf:fingerprint:v1";
    static constexpr uint8_t kOtpInfo[] = "telefam:hkdf:otp:v1";
    static constexpr uint8_t kVaultInfo[] = "telefam:hkdf:vault:v1";
    fp_key_ = hkdf_sha256_32(master_key, master_key_len, nullptr, 0, kFpInfo, sizeof(kFpInfo) - 1);
    otp_key_ = hkdf_sha256_32(master_key, master_key_len, nullptr, 0, kOtpInfo, sizeof(kOtpInfo) - 1);
    vault_key_ = hkdf_sha256_32(master_key, master_key_len, nullptr, 0, kVaultInfo, sizeof(kVaultInfo) - 1);
}

AuthEngine::~AuthEngine() {
    secure_zero(fp_key_.data(), fp_key_.size());
    secure_zero(otp_key_.data(), otp_key_.size());
    secure_zero(vault_key_.data(), vault_key_.size());
}

std::string AuthEngine::hash_device(const DeviceHardwareInput& input) const {
    return compute_device_fingerprint(fp_key_, input);
}

std::string AuthEngine::hash_ip(const std::string& ip, const std::string& ua) const {
    return compute_ip_fingerprint(fp_key_, ip, ua);
}

CooldownDecision AuthEngine::check_cooldown(
    const std::string& account_key,
    const std::string& device_fp,
    const std::string& ip_fp,
    int64_t now_epoch_sec) {
    return limiter_.check_and_record(normalize_email(account_key), device_fp, ip_fp, now_epoch_sec);
}

bool AuthEngine::create_otp_challenge(
    const std::string& email,
    const std::string& device_fp,
    const std::string& ip_fp,
    int64_t now_epoch_sec,
    std::string& out_otp,
    std::string& out_link_token,
    std::string& out_otp_digest_hex,
    std::string& out_link_digest_hex) const {
    (void)now_epoch_sec;
    std::string norm = normalize_email(email);
    if (!is_valid_email(norm)) return false;

    out_otp = generate_6_digit_otp();
    out_link_token = generate_url_token_hex32();
    if (out_otp.size() != 6 || out_link_token.empty()) return false;

    (void)ip_fp;
    std::string otp_msg = norm + "|" + out_otp + "|" + device_fp;
    auto otp_mac = hmac_sha256(
        otp_key_.data(), otp_key_.size(),
        reinterpret_cast<const uint8_t*>(otp_msg.data()), otp_msg.size());
    out_otp_digest_hex = to_hex(otp_mac.data(), otp_mac.size());

    std::string link_msg = norm + "|" + out_link_token;
    auto link_mac = hmac_sha256(
        otp_key_.data(), otp_key_.size(),
        reinterpret_cast<const uint8_t*>(link_msg.data()), link_msg.size());
    out_link_digest_hex = to_hex(link_mac.data(), link_mac.size());

    secure_zero(otp_msg.data(), otp_msg.size());
    secure_zero(link_msg.data(), link_msg.size());
    secure_zero(otp_mac.data(), otp_mac.size());
    secure_zero(link_mac.data(), link_mac.size());
    return true;
}

TelefamStatus AuthEngine::verify_otp_challenge(
    const std::string& email,
    const std::string& otp_input,
    const std::string& expected_digest_hex,
    const std::string& device_fp,
    const std::string& bound_device_fp,
    int64_t now_epoch_sec,
    int64_t expires_at_sec) const {
    if (now_epoch_sec > expires_at_sec) {
        return TELEFAM_ERR_EXPIRED;
    }
    if (otp_input.size() != 6 ||
        !std::all_of(otp_input.begin(), otp_input.end(), [](unsigned char c) { return std::isdigit(c); })) {
        return TELEFAM_ERR_INVALID_INPUT;
    }
    if (!constant_time_equal_hex(device_fp, bound_device_fp)) {
        return TELEFAM_ERR_AUTH_FAILED;
    }
    std::string norm = normalize_email(email);
    std::string candidate_msg = norm + "|" + otp_input + "|" + device_fp;
    // Note: caller can bind IP or omit IP if mobile network switches between cell & Wi-Fi;
    // expected_digest_hex generated with same canonical binding verifies in constant time.
    auto mac = hmac_sha256(
        otp_key_.data(), otp_key_.size(),
        reinterpret_cast<const uint8_t*>(candidate_msg.data()), candidate_msg.size());
    std::string actual_hex = to_hex(mac.data(), mac.size());
    bool ok = constant_time_equal_hex(actual_hex, expected_digest_hex);
    secure_zero(candidate_msg.data(), candidate_msg.size());
    secure_zero(mac.data(), mac.size());
    return ok ? TELEFAM_OK : TELEFAM_ERR_AUTH_FAILED;
}

std::string AuthEngine::compute_link_digest(
    const std::string& email,
    const std::string& link_token) const {
    std::string norm = normalize_email(email);
    if (!is_valid_email(norm) || link_token.size() != 64) {
        return {};
    }
    std::string link_msg = norm + "|" + link_token;
    auto link_mac = hmac_sha256(
        otp_key_.data(), otp_key_.size(),
        reinterpret_cast<const uint8_t*>(link_msg.data()), link_msg.size());
    std::string hex = to_hex(link_mac.data(), link_mac.size());
    secure_zero(link_msg.data(), link_msg.size());
    secure_zero(link_mac.data(), link_mac.size());
    return hex;
}

bool AuthEngine::seal_at_rest(
    const uint8_t* plaintext, size_t len,
    const uint8_t* aad, size_t aad_len,
    std::vector<uint8_t>& out_sealed) const {
    return aes256_gcm_seal(vault_key_, plaintext, len, aad, aad_len, out_sealed);
}

bool AuthEngine::open_at_rest(
    const uint8_t* sealed, size_t len,
    const uint8_t* aad, size_t aad_len,
    std::vector<uint8_t>& out_plaintext) const {
    return aes256_gcm_open(vault_key_, sealed, len, aad, aad_len, out_plaintext);
}

}  // namespace telefam::core
