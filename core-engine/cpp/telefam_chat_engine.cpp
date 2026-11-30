#include "telefam_chat_engine.hpp"
#include "telefam_crypto.hpp"

#include <algorithm>
#include <cstring>

namespace telefam::core {

namespace {

constexpr uint8_t kMagic0 = 'T';
constexpr uint8_t kMagic1 = 'F';
constexpr uint8_t kMagic2 = 'Z';
constexpr uint8_t kMagic3 = '1';
constexpr size_t kHeaderSize = 9;
constexpr size_t kMaxWindow = 4095;
constexpr size_t kMaxMatchLen = 18;
constexpr size_t kMinMatchLen = 3;

void write_u32_le(uint8_t* dst, uint32_t v) noexcept {
    dst[0] = static_cast<uint8_t>(v & 0xFF);
    dst[1] = static_cast<uint8_t>((v >> 8) & 0xFF);
    dst[2] = static_cast<uint8_t>((v >> 16) & 0xFF);
    dst[3] = static_cast<uint8_t>((v >> 24) & 0xFF);
}

uint32_t read_u32_le(const uint8_t* src) noexcept {
    return static_cast<uint32_t>(src[0]) |
           (static_cast<uint32_t>(src[1]) << 8) |
           (static_cast<uint32_t>(src[2]) << 16) |
           (static_cast<uint32_t>(src[3]) << 24);
}

}  // namespace

bool compress_payload(const uint8_t* input, size_t input_len, std::vector<uint8_t>& out) {
    if (input_len > 16u * 1024u * 1024u) return false;
    if (input_len > 0 && !input) return false;

    std::vector<uint8_t> compressed;
    compressed.reserve(input_len);

    size_t i = 0;
    while (i < input_len) {
        uint8_t flags = 0;
        size_t flag_pos = compressed.size();
        compressed.push_back(0);

        for (int bit = 0; bit < 8 && i < input_len; ++bit) {
            size_t best_len = 0;
            size_t best_dist = 0;

            if (i + kMinMatchLen <= input_len) {
                size_t win_start = (i > kMaxWindow) ? (i - kMaxWindow) : 0;
                size_t max_len = std::min(kMaxMatchLen, input_len - i);
                for (size_t j = i; j > win_start; --j) {
                    size_t pos = j - 1;
                    if (input[pos] != input[i]) continue;
                    size_t mlen = 1;
                    while (mlen < max_len && input[pos + mlen] == input[i + mlen]) {
                        ++mlen;
                    }
                    if (mlen >= kMinMatchLen && mlen > best_len) {
                        best_len = mlen;
                        best_dist = i - pos;
                        if (best_len == max_len) break;
                    }
                }
            }

            if (best_len >= kMinMatchLen && best_dist >= 1 && best_dist <= kMaxWindow) {
                flags |= static_cast<uint8_t>(1u << bit);
                uint16_t token = static_cast<uint16_t>(((best_dist & 0x0FFF) << 4) | ((best_len - kMinMatchLen) & 0x0F));
                compressed.push_back(static_cast<uint8_t>((token >> 8) & 0xFF));
                compressed.push_back(static_cast<uint8_t>(token & 0xFF));
                i += best_len;
            } else {
                compressed.push_back(input[i]);
                ++i;
            }
        }
        compressed[flag_pos] = flags;
    }

    const bool use_lz = compressed.size() < input_len;
    const size_t body_len = use_lz ? compressed.size() : input_len;
    out.resize(kHeaderSize + body_len);
    out[0] = kMagic0;
    out[1] = kMagic1;
    out[2] = kMagic2;
    out[3] = kMagic3;
    write_u32_le(out.data() + 4, static_cast<uint32_t>(input_len));
    out[8] = use_lz ? 1 : 0;
    if (body_len > 0) {
        std::memcpy(out.data() + kHeaderSize, use_lz ? compressed.data() : input, body_len);
    }
    return true;
}

bool decompress_payload(const uint8_t* input, size_t input_len, size_t max_out_len, std::vector<uint8_t>& out) {
    if (!input || input_len < kHeaderSize) return false;
    if (input[0] != kMagic0 || input[1] != kMagic1 || input[2] != kMagic2 || input[3] != kMagic3) {
        return false;
    }
    const uint32_t orig_len = read_u32_le(input + 4);
    if (orig_len > max_out_len) return false;

    const uint8_t mode = input[8];
    if (mode == 0) {
        if (input_len - kHeaderSize != orig_len) return false;
        out.resize(orig_len);
        if (orig_len > 0) {
            std::memcpy(out.data(), input + kHeaderSize, orig_len);
        }
        return true;
    }
    if (mode != 1) return false;

    out.clear();
    out.reserve(orig_len);
    size_t pos = kHeaderSize;
    while (pos < input_len && out.size() < orig_len) {
        const uint8_t flags = input[pos++];
        for (int bit = 0; bit < 8 && out.size() < orig_len; ++bit) {
            if ((flags & (1u << bit)) != 0) {
                if (pos + 1 >= input_len) return false;
                uint16_t token = (static_cast<uint16_t>(input[pos]) << 8) | static_cast<uint16_t>(input[pos + 1]);
                pos += 2;
                size_t dist = static_cast<size_t>((token >> 4) & 0x0FFF);
                size_t len = static_cast<size_t>(token & 0x0F) + kMinMatchLen;
                if (dist == 0 || dist > out.size() || out.size() + len > orig_len) {
                    return false;
                }
                for (size_t k = 0; k < len; ++k) {
                    out.push_back(out[out.size() - dist]);
                }
            } else {
                if (pos >= input_len) return false;
                out.push_back(input[pos++]);
            }
        }
    }
    return out.size() == orig_len;
}

std::string canonical_pair_hmac(
    const uint8_t* key, size_t key_len,
    const std::string& account_a,
    const std::string& account_b
) {
    if (!key || key_len < 16 || account_a.empty() || account_b.empty()) return {};
    const std::string& first = (account_a <= account_b) ? account_a : account_b;
    const std::string& second = (account_a <= account_b) ? account_b : account_a;
    std::string combined = "telefam:pair:v1|" + first + "|" + second;
    auto mac = hmac_sha256(key, key_len, reinterpret_cast<const uint8_t*>(combined.data()), combined.size());
    secure_zero(combined.data(), combined.size());
    return to_hex(mac.data(), mac.size());
}

int32_t evaluate_chat_risk(
    int32_t msgs_last_10s,
    int32_t msgs_last_60s,
    int32_t distinct_peers_5m,
    int64_t min_interval_ms
) noexcept {
    int32_t score = 0;
    if (msgs_last_10s >= 18) score += 45;
    else if (msgs_last_10s >= 10) score += 20;

    if (msgs_last_60s >= 60) score += 35;
    else if (msgs_last_60s >= 35) score += 15;

    if (distinct_peers_5m >= 20) score += 30;
    else if (distinct_peers_5m >= 10) score += 15;

    if (min_interval_ms >= 0 && min_interval_ms < 120) score += 25;
    else if (min_interval_ms >= 0 && min_interval_ms < 250) score += 10;

    if (score > 100) score = 100;
    return score;
}

}  // namespace telefam::core
