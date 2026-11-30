#ifndef TELEFAM_AUTH_ENGINE_HPP
#define TELEFAM_AUTH_ENGINE_HPP

#include "telefam_c_api.h"
#include "telefam_fingerprint.hpp"
#include "telefam_ratelimit.hpp"

#include <array>
#include <cstdint>
#include <string>
#include <vector>

namespace telefam::core {

class AuthEngine {
public:
    explicit AuthEngine(const uint8_t* master_key, size_t master_key_len);
    ~AuthEngine();

    std::string hash_device(const DeviceHardwareInput& input) const;
    std::string hash_ip(const std::string& ip, const std::string& ua) const;

    CooldownDecision check_cooldown(
        const std::string& account_key,
        const std::string& device_fp,
        const std::string& ip_fp,
        int64_t now_epoch_sec);

    bool create_otp_challenge(
        const std::string& email,
        const std::string& device_fp,
        const std::string& ip_fp,
        int64_t now_epoch_sec,
        std::string& out_otp,
        std::string& out_link_token,
        std::string& out_otp_digest_hex,
        std::string& out_link_digest_hex) const;

    TelefamStatus verify_otp_challenge(
        const std::string& email,
        const std::string& otp_input,
        const std::string& expected_digest_hex,
        const std::string& device_fp,
        const std::string& bound_device_fp,
        int64_t now_epoch_sec,
        int64_t expires_at_sec) const;

    std::string compute_link_digest(
        const std::string& email,
        const std::string& link_token) const;

    bool seal_at_rest(
        const uint8_t* plaintext, size_t len,
        const uint8_t* aad, size_t aad_len,
        std::vector<uint8_t>& out_sealed) const;

    bool open_at_rest(
        const uint8_t* sealed, size_t len,
        const uint8_t* aad, size_t aad_len,
        std::vector<uint8_t>& out_plaintext) const;

private:
    std::array<uint8_t, 32> fp_key_{};
    std::array<uint8_t, 32> otp_key_{};
    std::array<uint8_t, 32> vault_key_{};
    OtpRateLimiter limiter_;
};

}  // namespace telefam::core

#endif
