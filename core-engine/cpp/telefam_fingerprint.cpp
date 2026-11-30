#include "telefam_fingerprint.hpp"
#include "telefam_crypto.hpp"

#include <algorithm>
#include <cctype>

namespace telefam::core {

std::string canonicalize_token(const std::string& raw) {
    std::string out;
    out.reserve(raw.size());
    for (unsigned char ch : raw) {
        if (ch >= 0x20 && ch <= 0x7e && ch != '|' && ch != '\n' && ch != '\r') {
            out.push_back(static_cast<char>(std::tolower(ch)));
        }
    }
    while (!out.empty() && out.front() == ' ') out.erase(out.begin());
    while (!out.empty() && out.back() == ' ') out.pop_back();
    return out;
}

std::string normalize_ip_subnet(const std::string& ip) {
    std::string clean = canonicalize_token(ip);
    // Strip port if present on IPv4
    auto colon = clean.find(':');
    auto dot = clean.find('.');
    if (dot != std::string::npos && colon != std::string::npos) {
        clean = clean.substr(0, colon);
    }
    // Mask IPv4 to /24 or IPv6 to /48 for stable network-affinity signal
    if (dot != std::string::npos) {
        int dots = 0;
        for (size_t i = 0; i < clean.size(); ++i) {
            if (clean[i] == '.' && ++dots == 3) {
                return clean.substr(0, i) + ".0/24";
            }
        }
    }
    return clean;
}

std::string compute_device_fingerprint(
    const std::array<uint8_t, 32>& hmac_key,
    const DeviceHardwareInput& input) {
    // Domain-separated canonical payload
    std::string payload;
    payload.reserve(256);
    payload += "telefam:dfp:v1|";
    payload += canonicalize_token(input.device_name);
    payload += '|';
    payload += canonicalize_token(input.model);
    payload += '|';
    payload += canonicalize_token(input.manufacturer);
    payload += '|';
    payload += canonicalize_token(input.hardware);
    payload += '|';
    payload += canonicalize_token(input.board);
    payload += '|';
    payload += canonicalize_token(input.imei);
    payload += '|';
    payload += canonicalize_token(input.android_id);

    auto mac = hmac_sha256(
        hmac_key.data(), hmac_key.size(),
        reinterpret_cast<const uint8_t*>(payload.data()), payload.size());
    std::string hex = to_hex(mac.data(), mac.size());
    secure_zero(payload.data(), payload.size());
    secure_zero(mac.data(), mac.size());
    return hex;
}

std::string compute_ip_fingerprint(
    const std::array<uint8_t, 32>& hmac_key,
    const std::string& remote_ip,
    const std::string& user_agent) {
    std::string payload = "telefam:ipfp:v1|" +
        canonicalize_token(remote_ip) + "|" +
        normalize_ip_subnet(remote_ip) + "|" +
        canonicalize_token(user_agent);

    auto mac = hmac_sha256(
        hmac_key.data(), hmac_key.size(),
        reinterpret_cast<const uint8_t*>(payload.data()), payload.size());
    std::string hex = to_hex(mac.data(), mac.size());
    secure_zero(payload.data(), payload.size());
    secure_zero(mac.data(), mac.size());
    return hex;
}

}  // namespace telefam::core
