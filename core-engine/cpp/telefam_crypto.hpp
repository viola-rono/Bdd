#ifndef TELEFAM_CRYPTO_HPP
#define TELEFAM_CRYPTO_HPP

#include <array>
#include <cstddef>
#include <cstdint>
#include <string>
#include <vector>

namespace telefam::core {

void secure_zero(void* ptr, size_t len) noexcept;
bool constant_time_equal(const uint8_t* a, const uint8_t* b, size_t len) noexcept;
bool constant_time_equal_hex(const std::string& a, const std::string& b) noexcept;

bool random_bytes(uint8_t* out, size_t len) noexcept;
std::string generate_6_digit_otp();
std::string generate_url_token_hex32();

std::array<uint8_t, 32> sha256(const uint8_t* data, size_t len) noexcept;
std::array<uint8_t, 32> hmac_sha256(
    const uint8_t* key, size_t key_len,
    const uint8_t* data, size_t data_len) noexcept;
std::array<uint8_t, 32> hkdf_sha256_32(
    const uint8_t* ikm, size_t ikm_len,
    const uint8_t* salt, size_t salt_len,
    const uint8_t* info, size_t info_len) noexcept;

std::string to_hex(const uint8_t* data, size_t len);

// AES-256-GCM AEAD: output format = [12-byte IV][ciphertext][16-byte tag]
bool aes256_gcm_seal(
    const std::array<uint8_t, 32>& key,
    const uint8_t* plaintext, size_t plaintext_len,
    const uint8_t* aad, size_t aad_len,
    std::vector<uint8_t>& out_sealed) noexcept;

bool aes256_gcm_open(
    const std::array<uint8_t, 32>& key,
    const uint8_t* sealed, size_t sealed_len,
    const uint8_t* aad, size_t aad_len,
    std::vector<uint8_t>& out_plaintext) noexcept;

}  // namespace telefam::core

#endif
