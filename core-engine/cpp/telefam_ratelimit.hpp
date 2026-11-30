#ifndef TELEFAM_RATELIMIT_HPP
#define TELEFAM_RATELIMIT_HPP

#include <cstdint>
#include <mutex>
#include <string>
#include <unordered_map>

namespace telefam::core {

struct CooldownDecision {
    bool allowed = false;
    int64_t retry_after_sec = 0;
    int32_t next_cooldown_sec = 60;
    int32_t stage = 0;
};

class OtpRateLimiter {
public:
    // Exact OTP resend cooldown schedule:
    // 1 minute (60s) x 3 times -> 15 minutes (900s) -> 1 hour (3600s) -> 1 day (86400s)
    static int32_t cooldown_for_send_count(int32_t send_count) noexcept;

    CooldownDecision check_and_record(
        const std::string& account_key,
        const std::string& device_fp,
        const std::string& ip_fp,
        int64_t now_epoch_sec);

private:
    struct AccountState {
        int32_t send_count = 0;
        int64_t next_allowed_sec = 0;
        int64_t window_reset_sec = 0;
    };

    struct BucketState {
        int32_t hits = 0;
        int64_t window_start_sec = 0;
    };

    bool check_bucket(
        std::unordered_map<std::string, BucketState>& map,
        const std::string& key,
        int64_t now_epoch_sec,
        int64_t window_sec,
        int32_t max_hits,
        int64_t& out_retry_after);

    std::mutex mu_;
    std::unordered_map<std::string, AccountState> accounts_;
    std::unordered_map<std::string, BucketState> devices_;
    std::unordered_map<std::string, BucketState> ips_;
};

}  // namespace telefam::core

#endif
