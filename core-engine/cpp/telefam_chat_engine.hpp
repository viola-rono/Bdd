#ifndef TELEFAM_CHAT_ENGINE_HPP
#define TELEFAM_CHAT_ENGINE_HPP

#include <cstddef>
#include <cstdint>
#include <string>
#include <vector>

namespace telefam::core {

// Compresses payload with "TFZ1" lossless LZ77 framing.
// Output format: [4-byte magic "TFZ1"][4-byte little-endian orig len][1-byte flags (0=raw, 1=lz77)][stream...]
bool compress_payload(const uint8_t* input, size_t input_len, std::vector<uint8_t>& out);

// Decompresses "TFZ1" payload with strict upper bound max_out_len to prevent zip bombs.
bool decompress_payload(const uint8_t* input, size_t input_len, size_t max_out_len, std::vector<uint8_t>& out);

// Canonical deterministic 1:1 conversation pair digest (HMAC-SHA256(key, min(a,b) + "|" + max(a,b))).
std::string canonical_pair_hmac(
    const uint8_t* key, size_t key_len,
    const std::string& account_a,
    const std::string& account_b
);

// Evaluates anti-spam/automation chat risk score [0..100] at C++ speed.
int32_t evaluate_chat_risk(
    int32_t msgs_last_10s,
    int32_t msgs_last_60s,
    int32_t distinct_peers_5m,
    int64_t min_interval_ms
) noexcept;

}  // namespace telefam::core

#endif
