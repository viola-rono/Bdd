#ifndef TELEFAM_FINGERPRINT_HPP
#define TELEFAM_FINGERPRINT_HPP

#include <array>
#include <cstdint>
#include <string>

namespace telefam::core {

struct DeviceHardwareInput {
    std::string device_name;
    std::string model;
    std::string manufacturer;
    std::string hardware;
    std::string board;
    std::string imei;
    std::string android_id;
};

std::string canonicalize_token(const std::string& raw);
std::string normalize_ip_subnet(const std::string& ip);

std::string compute_device_fingerprint(
    const std::array<uint8_t, 32>& hmac_key,
    const DeviceHardwareInput& input);

std::string compute_ip_fingerprint(
    const std::array<uint8_t, 32>& hmac_key,
    const std::string& remote_ip,
    const std::string& user_agent);

}  // namespace telefam::core

#endif
