#include "telefam_ratelimit.hpp"

#include <algorithm>

namespace telefam::core {

int32_t OtpRateLimiter::cooldown_for_send_count(int32_t send_count) noexcept {
    // 1st, 2nd, 3rd send -> 60s (1 minute, 3 times)
    // 4th send -> 900s (15 minutes)
    // 5th send -> 3600s (1 hour)
    // 6th+ send -> 86400s (1 day)
    if (send_count <= 3) return 60;
    if (send_count == 4) return 900;
    if (send_count == 5) return 3600;
    return 86400;
}

bool OtpRateLimiter::check_bucket(
    std::unordered_map<std::string, BucketState>& map,
    const std::string& key,
    int64_t now_epoch_sec,
    int64_t window_sec,
    int32_t max_hits,
    int64_t& out_retry_after) {
    if (key.empty()) return true;
    auto& bucket = map[key];
    if (bucket.window_start_sec == 0 || (now_epoch_sec - bucket.window_start_sec) >= window_sec) {
        bucket.window_start_sec = now_epoch_sec;
        bucket.hits = 1;
        return true;
    }
    if (bucket.hits >= max_hits) {
        out_retry_after = std::max<int64_t>(1, (bucket.window_start_sec + window_sec) - now_epoch_sec);
        return false;
    }
    bucket.hits += 1;
    return true;
}

CooldownDecision OtpRateLimiter::check_and_record(
    const std::string& account_key,
    const std::string& device_fp,
    const std::string& ip_fp,
    int64_t now_epoch_sec) {
    std::lock_guard<std::mutex> lock(mu_);
    CooldownDecision decision{};

    // Prune stale maps periodically to keep memory footprint tiny
    if (accounts_.size() > 8192) accounts_.clear();
    if (devices_.size() > 8192) devices_.clear();
    if (ips_.size() > 8192) ips_.clear();

    // 1. Check per-IP sliding window (max 15 OTP requests / 15 min)
    int64_t ip_retry = 0;
    if (!check_bucket(ips_, ip_fp, now_epoch_sec, 900, 15, ip_retry)) {
        decision.allowed = false;
        decision.retry_after_sec = ip_retry;
        decision.next_cooldown_sec = static_cast<int32_t>(ip_retry);
        return decision;
    }

    // 2. Check per-device sliding window (max 8 OTP requests / 15 min)
    int64_t dev_retry = 0;
    if (!check_bucket(devices_, device_fp, now_epoch_sec, 900, 8, dev_retry)) {
        decision.allowed = false;
        decision.retry_after_sec = dev_retry;
        decision.next_cooldown_sec = static_cast<int32_t>(dev_retry);
        return decision;
    }

    // 3. Check per-account exact resend cooldown schedule
    auto& acc = accounts_[account_key];
    if (acc.window_reset_sec != 0 && now_epoch_sec >= acc.window_reset_sec) {
        acc.send_count = 0;
        acc.next_allowed_sec = 0;
        acc.window_reset_sec = 0;
    }

    if (acc.next_allowed_sec > now_epoch_sec) {
        decision.allowed = false;
        decision.retry_after_sec = acc.next_allowed_sec - now_epoch_sec;
        decision.next_cooldown_sec = cooldown_for_send_count(acc.send_count);
        decision.stage = acc.send_count;
        return decision;
    }

    acc.send_count += 1;
    int32_t cooldown = cooldown_for_send_count(acc.send_count);
    acc.next_allowed_sec = now_epoch_sec + cooldown;
    acc.window_reset_sec = now_epoch_sec + 86400;

    decision.allowed = true;
    decision.retry_after_sec = 0;
    decision.next_cooldown_sec = cooldown;
    decision.stage = acc.send_count;
    return decision;
}

}  // namespace telefam::core
