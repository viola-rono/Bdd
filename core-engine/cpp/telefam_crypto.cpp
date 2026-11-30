#include "telefam_crypto.hpp"

#include <algorithm>
#include <cstring>
#include <fcntl.h>
#include <unistd.h>

namespace telefam::core {

void secure_zero(void* ptr, size_t len) noexcept {
    if (!ptr || len == 0) return;
    volatile uint8_t* p = static_cast<volatile uint8_t*>(ptr);
    while (len--) {
        *p++ = 0;
    }
}

bool constant_time_equal(const uint8_t* a, const uint8_t* b, size_t len) noexcept {
    if (!a || !b) return false;
    uint8_t diff = 0;
    for (size_t i = 0; i < len; ++i) {
        diff |= static_cast<uint8_t>(a[i] ^ b[i]);
    }
    return diff == 0;
}

bool constant_time_equal_hex(const std::string& a, const std::string& b) noexcept {
    if (a.size() != b.size()) return false;
    return constant_time_equal(
        reinterpret_cast<const uint8_t*>(a.data()),
        reinterpret_cast<const uint8_t*>(b.data()),
        a.size());
}

bool random_bytes(uint8_t* out, size_t len) noexcept {
    if (!out || len == 0) return false;
    int fd = ::open("/dev/urandom", O_RDONLY | O_CLOEXEC);
    if (fd < 0) return false;
    size_t read_total = 0;
    while (read_total < len) {
        ssize_t n = ::read(fd, out + read_total, len - read_total);
        if (n <= 0) {
            ::close(fd);
            return false;
        }
        read_total += static_cast<size_t>(n);
    }
    ::close(fd);
    return true;
}

std::string generate_6_digit_otp() {
    uint32_t value = 0;
    constexpr uint32_t kBound = 1000000u;
    constexpr uint32_t kLimit = (UINT32_MAX / kBound) * kBound;
    do {
        uint8_t buf[4]{};
        if (!random_bytes(buf, sizeof(buf))) {
            return {};
        }
        value = (static_cast<uint32_t>(buf[0]) << 24) |
                (static_cast<uint32_t>(buf[1]) << 16) |
                (static_cast<uint32_t>(buf[2]) << 8) |
                static_cast<uint32_t>(buf[3]);
        secure_zero(buf, sizeof(buf));
    } while (value >= kLimit);

    uint32_t code = value % kBound;
    std::string out(6, '0');
    for (int i = 5; i >= 0; --i) {
        out[static_cast<size_t>(i)] = static_cast<char>('0' + (code % 10));
        code /= 10;
    }
    return out;
}

std::string generate_url_token_hex32() {
    uint8_t raw[32]{};
    if (!random_bytes(raw, sizeof(raw))) {
        return {};
    }
    std::string hex = to_hex(raw, sizeof(raw));
    secure_zero(raw, sizeof(raw));
    return hex;
}

namespace {

constexpr uint32_t kSha256K[64] = {
    0x428a2f98u, 0x71374491u, 0xb5c0fbcfu, 0xe9b5dba5u, 0x3956c25bu, 0x59f111f1u, 0x923f82a4u, 0xab1c5ed5u,
    0xd807aa98u, 0x12835b01u, 0x243185beu, 0x550c7dc3u, 0x72be5d74u, 0x80deb1feu, 0x9bdc06a7u, 0xc19bf174u,
    0xe49b69c1u, 0xefbe4786u, 0x0fc19dc6u, 0x240ca1ccu, 0x2de92c6fu, 0x4a7484aau, 0x5cb0a9dcu, 0x76f988dau,
    0x983e5152u, 0xa831c66du, 0xb00327c8u, 0xbf597fc7u, 0xc6e00bf3u, 0xd5a79147u, 0x06ca6351u, 0x14292967u,
    0x27b70a85u, 0x2e1b2138u, 0x4d2c6dfcu, 0x53380d13u, 0x650a7354u, 0x766a0abbu, 0x81c2c92eu, 0x92722c85u,
    0xa2bfe8a1u, 0xa81a664bu, 0xc24b8b70u, 0xc76c51a3u, 0xd192e819u, 0xd6990624u, 0xf40e3585u, 0x106aa070u,
    0x19a4c116u, 0x1e376c08u, 0x2748774cu, 0x34b0bcb5u, 0x391c0cb3u, 0x4ed8aa4au, 0x5b9cca4fu, 0x682e6ff3u,
    0x748f82eeu, 0x78a5636fu, 0x84c87814u, 0x8cc70208u, 0x90befffau, 0xa4506cebu, 0xbef9a3f7u, 0xc67178f2u
};

inline uint32_t rotr(uint32_t x, uint32_t n) noexcept {
    return (x >> n) | (x << (32 - n));
}

struct Sha256State {
    uint32_t h[8] = {
        0x6a09e667u, 0xbb67ae85u, 0x3c6ef372u, 0xa54ff53au,
        0x510e527fu, 0x9b05688cu, 0x1f83d9abu, 0x5be0cd19u
    };
    uint8_t buf[64]{};
    uint64_t total_bits = 0;
    size_t buf_len = 0;

    void compress(const uint8_t block[64]) noexcept {
        uint32_t w[64]{};
        for (int i = 0; i < 16; ++i) {
            w[i] = (static_cast<uint32_t>(block[i * 4]) << 24) |
                   (static_cast<uint32_t>(block[i * 4 + 1]) << 16) |
                   (static_cast<uint32_t>(block[i * 4 + 2]) << 8) |
                   static_cast<uint32_t>(block[i * 4 + 3]);
        }
        for (int i = 16; i < 64; ++i) {
            uint32_t s0 = rotr(w[i - 15], 7) ^ rotr(w[i - 15], 18) ^ (w[i - 15] >> 3);
            uint32_t s1 = rotr(w[i - 2], 17) ^ rotr(w[i - 2], 19) ^ (w[i - 2] >> 10);
            w[i] = w[i - 16] + s0 + w[i - 7] + s1;
        }
        uint32_t a = h[0], b = h[1], c = h[2], d = h[3];
        uint32_t e = h[4], f = h[5], g = h[6], hh = h[7];
        for (int i = 0; i < 64; ++i) {
            uint32_t S1 = rotr(e, 6) ^ rotr(e, 11) ^ rotr(e, 25);
            uint32_t ch = (e & f) ^ ((~e) & g);
            uint32_t temp1 = hh + S1 + ch + kSha256K[i] + w[i];
            uint32_t S0 = rotr(a, 2) ^ rotr(a, 13) ^ rotr(a, 22);
            uint32_t maj = (a & b) ^ (a & c) ^ (b & c);
            uint32_t temp2 = S0 + maj;
            hh = g; g = f; f = e; e = d + temp1;
            d = c; c = b; b = a; a = temp1 + temp2;
        }
        h[0] += a; h[1] += b; h[2] += c; h[3] += d;
        h[4] += e; h[5] += f; h[6] += g; h[7] += hh;
        secure_zero(w, sizeof(w));
    }

    void update(const uint8_t* data, size_t len) noexcept {
        if (!data || len == 0) return;
        total_bits += static_cast<uint64_t>(len) * 8u;
        size_t offset = 0;
        if (buf_len > 0) {
            size_t take = std::min(64 - buf_len, len);
            std::memcpy(buf + buf_len, data, take);
            buf_len += take;
            offset += take;
            if (buf_len == 64) {
                compress(buf);
                buf_len = 0;
            }
        }
        while (offset + 64 <= len) {
            compress(data + offset);
            offset += 64;
        }
        if (offset < len) {
            buf_len = len - offset;
            std::memcpy(buf, data + offset, buf_len);
        }
    }

    std::array<uint8_t, 32> finish() noexcept {
        buf[buf_len++] = 0x80;
        if (buf_len > 56) {
            while (buf_len < 64) buf[buf_len++] = 0;
            compress(buf);
            buf_len = 0;
        }
        while (buf_len < 56) buf[buf_len++] = 0;
        for (int i = 0; i < 8; ++i) {
            buf[56 + i] = static_cast<uint8_t>((total_bits >> ((7 - i) * 8)) & 0xffu);
        }
        compress(buf);
        std::array<uint8_t, 32> out{};
        for (int i = 0; i < 8; ++i) {
            out[static_cast<size_t>(i * 4)] = static_cast<uint8_t>((h[i] >> 24) & 0xffu);
            out[static_cast<size_t>(i * 4 + 1)] = static_cast<uint8_t>((h[i] >> 16) & 0xffu);
            out[static_cast<size_t>(i * 4 + 2)] = static_cast<uint8_t>((h[i] >> 8) & 0xffu);
            out[static_cast<size_t>(i * 4 + 3)] = static_cast<uint8_t>(h[i] & 0xffu);
        }
        secure_zero(buf, sizeof(buf));
        secure_zero(h, sizeof(h));
        return out;
    }
};

// AES-256 block cipher + GHASH for AES-256-GCM
constexpr uint8_t kSbox[256] = {
    0x63,0x7c,0x77,0x7b,0xf2,0x6b,0x6f,0xc5,0x30,0x01,0x67,0x2b,0xfe,0xd7,0xab,0x76,
    0xca,0x82,0xc9,0x7d,0xfa,0x59,0x47,0xf0,0xad,0xd4,0xa2,0xaf,0x9c,0xa4,0x72,0xc0,
    0xb7,0xfd,0x93,0x26,0x36,0x3f,0xf7,0xcc,0x34,0xa5,0xe5,0xf1,0x71,0xd8,0x31,0x15,
    0x04,0xc7,0x23,0xc3,0x18,0x96,0x05,0x9a,0x07,0x12,0x80,0xe2,0xeb,0x27,0xb2,0x75,
    0x09,0x83,0x2c,0x1a,0x1b,0x6e,0x5a,0xa0,0x52,0x3b,0xd6,0xb3,0x29,0xe3,0x2f,0x84,
    0x53,0xd1,0x00,0xed,0x20,0xfc,0xb1,0x5b,0x6a,0xcb,0xbe,0x39,0x4a,0x4c,0x58,0xcf,
    0xd0,0xef,0xaa,0xfb,0x43,0x4d,0x33,0x85,0x45,0xf9,0x02,0x7f,0x50,0x3c,0x9f,0xa8,
    0x51,0xa3,0x40,0x8f,0x92,0x9d,0x38,0xf5,0xbc,0xb6,0xda,0x21,0x10,0xff,0xf3,0xd2,
    0xcd,0x0c,0x13,0xec,0x5f,0x97,0x44,0x17,0xc4,0xa7,0x7e,0x3d,0x64,0x5d,0x19,0x73,
    0x60,0x81,0x4f,0xdc,0x22,0x2a,0x90,0x88,0x46,0xee,0xb8,0x14,0xde,0x5e,0x0b,0xdb,
    0xe0,0x32,0x3a,0x0a,0x49,0x06,0x24,0x5c,0xc2,0xd3,0xac,0x62,0x91,0x95,0xe4,0x79,
    0xe7,0xc8,0x37,0x6d,0x8d,0xd5,0x4e,0xa9,0x6c,0x56,0xf4,0xea,0x65,0x7a,0xae,0x08,
    0xba,0x78,0x25,0x2e,0x1c,0xa6,0xb4,0xc6,0xe8,0xdd,0x74,0x1f,0x4b,0xbd,0x8b,0x8a,
    0x70,0x3e,0xb5,0x66,0x48,0x03,0xf6,0x0e,0x61,0x35,0x57,0xb9,0x86,0xc1,0x1d,0x9e,
    0xe1,0xf8,0x98,0x11,0x69,0xd9,0x8e,0x94,0x9b,0x1e,0x87,0xe9,0xce,0x55,0x28,0xdf,
    0x8c,0xa1,0x89,0x0d,0xbf,0xe6,0x42,0x68,0x41,0x99,0x2d,0x0f,0xb0,0x54,0xbb,0x16
};

constexpr uint8_t kRcon[8] = {0x01, 0x02, 0x04, 0x08, 0x10, 0x20, 0x40, 0x80};

inline uint8_t xtime(uint8_t x) noexcept {
    return static_cast<uint8_t>((x << 1) ^ (((x >> 7) & 1) * 0x1b));
}

struct Aes256Key {
    uint8_t rk[240]{};

    explicit Aes256Key(const std::array<uint8_t, 32>& key) noexcept {
        std::memcpy(rk, key.data(), 32);
        int bytes = 32;
        int rcon_idx = 0;
        uint8_t temp[4]{};
        while (bytes < 240) {
            std::memcpy(temp, rk + bytes - 4, 4);
            if (bytes % 32 == 0) {
                uint8_t t = temp[0];
                temp[0] = kSbox[temp[1]] ^ kRcon[rcon_idx++];
                temp[1] = kSbox[temp[2]];
                temp[2] = kSbox[temp[3]];
                temp[3] = kSbox[t];
            } else if (bytes % 32 == 16) {
                for (int i = 0; i < 4; ++i) temp[i] = kSbox[temp[i]];
            }
            for (int i = 0; i < 4; ++i) {
                rk[bytes + i] = rk[bytes - 32 + i] ^ temp[i];
            }
            bytes += 4;
        }
        secure_zero(temp, sizeof(temp));
    }

    ~Aes256Key() {
        secure_zero(rk, sizeof(rk));
    }

    void encrypt_block(const uint8_t in[16], uint8_t out[16]) const noexcept {
        uint8_t s[16];
        std::memcpy(s, in, 16);
        auto add_round_key = [&](int round) {
            const uint8_t* k = rk + round * 16;
            for (int i = 0; i < 16; ++i) s[i] ^= k[i];
        };
        add_round_key(0);
        for (int round = 1; round <= 14; ++round) {
            for (int i = 0; i < 16; ++i) s[i] = kSbox[s[i]];
            // ShiftRows
            uint8_t t = s[1]; s[1] = s[5]; s[5] = s[9]; s[9] = s[13]; s[13] = t;
            t = s[2]; s[2] = s[10]; s[10] = t; t = s[6]; s[6] = s[14]; s[14] = t;
            t = s[15]; s[15] = s[11]; s[11] = s[7]; s[7] = s[3]; s[3] = t;
            if (round < 14) {
                for (int c = 0; c < 4; ++c) {
                    int i = c * 4;
                    uint8_t a0 = s[i], a1 = s[i + 1], a2 = s[i + 2], a3 = s[i + 3];
                    uint8_t xr = a0 ^ a1 ^ a2 ^ a3;
                    s[i]     = a0 ^ xr ^ xtime(a0 ^ a1);
                    s[i + 1] = a1 ^ xr ^ xtime(a1 ^ a2);
                    s[i + 2] = a2 ^ xr ^ xtime(a2 ^ a3);
                    s[i + 3] = a3 ^ xr ^ xtime(a3 ^ a0);
                }
            }
            add_round_key(round);
        }
        std::memcpy(out, s, 16);
        secure_zero(s, sizeof(s));
    }
};

void ghash_mul(const uint8_t H[16], uint8_t X[16]) noexcept {
    uint8_t Z[16]{};
    uint8_t V[16]{};
    std::memcpy(V, H, 16);
    for (int i = 0; i < 128; ++i) {
        if ((X[i / 8] >> (7 - (i % 8))) & 1u) {
            for (int j = 0; j < 16; ++j) Z[j] ^= V[j];
        }
        uint8_t lsb = V[15] & 1u;
        for (int j = 15; j > 0; --j) {
            V[j] = static_cast<uint8_t>((V[j] >> 1) | ((V[j - 1] & 1u) << 7));
        }
        V[0] >>= 1;
        if (lsb) V[0] ^= 0xe1u;
    }
    std::memcpy(X, Z, 16);
    secure_zero(Z, sizeof(Z));
    secure_zero(V, sizeof(V));
}

void ghash_update(const uint8_t H[16], uint8_t acc[16], const uint8_t* data, size_t len) noexcept {
    size_t off = 0;
    while (off < len) {
        size_t chunk = std::min<size_t>(16, len - off);
        for (size_t i = 0; i < chunk; ++i) {
            acc[i] ^= data[off + i];
        }
        ghash_mul(H, acc);
        off += chunk;
    }
}

void gcm_compute_tag(
    const Aes256Key& aes,
    const uint8_t iv[12],
    const uint8_t* aad, size_t aad_len,
    const uint8_t* ct, size_t ct_len,
    uint8_t out_tag[16]) noexcept {
    uint8_t zero[16]{};
    uint8_t H[16]{};
    aes.encrypt_block(zero, H);

    uint8_t acc[16]{};
    if (aad && aad_len > 0) ghash_update(H, acc, aad, aad_len);
    if (ct && ct_len > 0) ghash_update(H, acc, ct, ct_len);

    uint8_t len_block[16]{};
    uint64_t aad_bits = static_cast<uint64_t>(aad_len) * 8u;
    uint64_t ct_bits = static_cast<uint64_t>(ct_len) * 8u;
    for (int i = 0; i < 8; ++i) {
        len_block[i] = static_cast<uint8_t>((aad_bits >> ((7 - i) * 8)) & 0xffu);
        len_block[8 + i] = static_cast<uint8_t>((ct_bits >> ((7 - i) * 8)) & 0xffu);
    }
    ghash_update(H, acc, len_block, 16);

    uint8_t j0[16]{};
    std::memcpy(j0, iv, 12);
    j0[15] = 1;
    uint8_t ej0[16]{};
    aes.encrypt_block(j0, ej0);
    for (int i = 0; i < 16; ++i) out_tag[i] = acc[i] ^ ej0[i];

    secure_zero(H, sizeof(H));
    secure_zero(acc, sizeof(acc));
    secure_zero(ej0, sizeof(ej0));
}

void gcm_ctr_crypt(
    const Aes256Key& aes,
    const uint8_t iv[12],
    const uint8_t* in,
    uint8_t* out,
    size_t len) noexcept {
    uint8_t counter[16]{};
    std::memcpy(counter, iv, 12);
    uint32_t ctr = 2;
    size_t off = 0;
    uint8_t keystream[16]{};
    while (off < len) {
        counter[12] = static_cast<uint8_t>((ctr >> 24) & 0xffu);
        counter[13] = static_cast<uint8_t>((ctr >> 16) & 0xffu);
        counter[14] = static_cast<uint8_t>((ctr >> 8) & 0xffu);
        counter[15] = static_cast<uint8_t>(ctr & 0xffu);
        aes.encrypt_block(counter, keystream);
        size_t chunk = std::min<size_t>(16, len - off);
        for (size_t i = 0; i < chunk; ++i) {
            out[off + i] = in[off + i] ^ keystream[i];
        }
        off += chunk;
        ++ctr;
    }
    secure_zero(keystream, sizeof(keystream));
}

}  // namespace

std::array<uint8_t, 32> sha256(const uint8_t* data, size_t len) noexcept {
    Sha256State st;
    st.update(data, len);
    return st.finish();
}

std::array<uint8_t, 32> hmac_sha256(
    const uint8_t* key, size_t key_len,
    const uint8_t* data, size_t data_len) noexcept {
    uint8_t k_pad[64]{};
    if (key && key_len > 0) {
        if (key_len > 64) {
            auto hashed = sha256(key, key_len);
            std::memcpy(k_pad, hashed.data(), 32);
            secure_zero(hashed.data(), hashed.size());
        } else {
            std::memcpy(k_pad, key, key_len);
        }
    }
    uint8_t ipad[64]{};
    uint8_t opad[64]{};
    for (int i = 0; i < 64; ++i) {
        ipad[i] = k_pad[i] ^ 0x36u;
        opad[i] = k_pad[i] ^ 0x5cu;
    }
    Sha256State inner;
    inner.update(ipad, 64);
    if (data && data_len > 0) inner.update(data, data_len);
    auto inner_hash = inner.finish();

    Sha256State outer;
    outer.update(opad, 64);
    outer.update(inner_hash.data(), inner_hash.size());
    auto res = outer.finish();

    secure_zero(k_pad, sizeof(k_pad));
    secure_zero(ipad, sizeof(ipad));
    secure_zero(opad, sizeof(opad));
    secure_zero(inner_hash.data(), inner_hash.size());
    return res;
}

std::array<uint8_t, 32> hkdf_sha256_32(
    const uint8_t* ikm, size_t ikm_len,
    const uint8_t* salt, size_t salt_len,
    const uint8_t* info, size_t info_len) noexcept {
    uint8_t zero_salt[32]{};
    const uint8_t* real_salt = (salt && salt_len > 0) ? salt : zero_salt;
    size_t real_salt_len = (salt && salt_len > 0) ? salt_len : 32;
    auto prk = hmac_sha256(real_salt, real_salt_len, ikm, ikm_len);

    std::vector<uint8_t> t_in;
    t_in.reserve(info_len + 1);
    if (info && info_len > 0) t_in.insert(t_in.end(), info, info + info_len);
    t_in.push_back(0x01u);

    auto okm = hmac_sha256(prk.data(), prk.size(), t_in.data(), t_in.size());
    secure_zero(prk.data(), prk.size());
    secure_zero(t_in.data(), t_in.size());
    return okm;
}

std::string to_hex(const uint8_t* data, size_t len) {
    static constexpr char kHex[] = "0123456789abcdef";
    std::string out;
    out.resize(len * 2);
    for (size_t i = 0; i < len; ++i) {
        out[i * 2] = kHex[(data[i] >> 4) & 0x0fu];
        out[i * 2 + 1] = kHex[data[i] & 0x0fu];
    }
    return out;
}

bool aes256_gcm_seal(
    const std::array<uint8_t, 32>& key,
    const uint8_t* plaintext, size_t plaintext_len,
    const uint8_t* aad, size_t aad_len,
    std::vector<uint8_t>& out_sealed) noexcept {
    uint8_t iv[12]{};
    if (!random_bytes(iv, sizeof(iv))) return false;
    out_sealed.resize(12 + plaintext_len + 16);
    std::memcpy(out_sealed.data(), iv, 12);

    Aes256Key aes(key);
    if (plaintext && plaintext_len > 0) {
        gcm_ctr_crypt(aes, iv, plaintext, out_sealed.data() + 12, plaintext_len);
    }
    gcm_compute_tag(aes, iv, aad, aad_len, out_sealed.data() + 12, plaintext_len, out_sealed.data() + 12 + plaintext_len);
    secure_zero(iv, sizeof(iv));
    return true;
}

bool aes256_gcm_open(
    const std::array<uint8_t, 32>& key,
    const uint8_t* sealed, size_t sealed_len,
    const uint8_t* aad, size_t aad_len,
    std::vector<uint8_t>& out_plaintext) noexcept {
    if (!sealed || sealed_len < 28) return false;
    const uint8_t* iv = sealed;
    size_t ct_len = sealed_len - 28;
    const uint8_t* ct = sealed + 12;
    const uint8_t* tag = sealed + 12 + ct_len;

    Aes256Key aes(key);
    uint8_t expected_tag[16]{};
    gcm_compute_tag(aes, iv, aad, aad_len, ct, ct_len, expected_tag);
    bool valid = constant_time_equal(tag, expected_tag, 16);
    secure_zero(expected_tag, sizeof(expected_tag));
    if (!valid) return false;

    out_plaintext.resize(ct_len);
    if (ct_len > 0) {
        gcm_ctr_crypt(aes, iv, ct, out_plaintext.data(), ct_len);
    }
    return true;
}

}  // namespace telefam::core
