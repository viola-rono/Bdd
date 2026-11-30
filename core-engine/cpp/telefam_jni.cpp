#include <jni.h>
#include "telefam_auth_engine.hpp"
#include "telefam_chat_engine.hpp"
#include "telefam_crypto.hpp"
#include "telefam_fingerprint.hpp"
#include "telefam_ratelimit.hpp"

#include <array>
#include <string>
#include <vector>

namespace {

std::string jstring_to_std(JNIEnv* env, jstring s) {
    if (!s) return {};
    const char* chars = env->GetStringUTFChars(s, nullptr);
    if (!chars) return {};
    std::string out(chars);
    env->ReleaseStringUTFChars(s, chars);
    return out;
}

}  // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_telefam_company_app_engine_TelefamNativeBridge_nativeComputeDeviceFingerprint(
    JNIEnv* env,
    jobject /* thiz */,
    jbyteArray master_key,
    jstring device_name,
    jstring model,
    jstring manufacturer,
    jstring hardware,
    jstring board,
    jstring imei,
    jstring android_id) {
    jsize key_len = env->GetArrayLength(master_key);
    std::vector<uint8_t> key_bytes(static_cast<size_t>(key_len));
    env->GetByteArrayRegion(master_key, 0, key_len, reinterpret_cast<jbyte*>(key_bytes.data()));

    telefam::core::AuthEngine engine(key_bytes.data(), key_bytes.size());
    telefam::core::DeviceHardwareInput in{
        jstring_to_std(env, device_name),
        jstring_to_std(env, model),
        jstring_to_std(env, manufacturer),
        jstring_to_std(env, hardware),
        jstring_to_std(env, board),
        jstring_to_std(env, imei),
        jstring_to_std(env, android_id)
    };
    std::string hex = engine.hash_device(in);
    return env->NewStringUTF(hex.c_str());
}

JNIEXPORT jint JNICALL
Java_com_telefam_company_app_engine_TelefamNativeBridge_nativeCooldownSecondsForSendCount(
    JNIEnv* /* env */,
    jobject /* thiz */,
    jint send_count) {
    return telefam::core::OtpRateLimiter::cooldown_for_send_count(send_count);
}

JNIEXPORT jbyteArray JNICALL
Java_com_telefam_company_app_engine_TelefamNativeBridge_nativeSealAtRest(
    JNIEnv* env,
    jobject /* thiz */,
    jbyteArray key_bytes,
    jbyteArray plaintext,
    jbyteArray aad) {
    jsize klen = env->GetArrayLength(key_bytes);
    jsize plen = env->GetArrayLength(plaintext);
    jsize alen = aad ? env->GetArrayLength(aad) : 0;

    std::vector<uint8_t> kb(static_cast<size_t>(klen));
    std::vector<uint8_t> pb(static_cast<size_t>(plen));
    std::vector<uint8_t> ab(static_cast<size_t>(alen));

    env->GetByteArrayRegion(key_bytes, 0, klen, reinterpret_cast<jbyte*>(kb.data()));
    if (plen > 0) env->GetByteArrayRegion(plaintext, 0, plen, reinterpret_cast<jbyte*>(pb.data()));
    if (alen > 0) env->GetByteArrayRegion(aad, 0, alen, reinterpret_cast<jbyte*>(ab.data()));

    telefam::core::AuthEngine engine(kb.data(), kb.size());
    std::vector<uint8_t> sealed;
    if (!engine.seal_at_rest(pb.data(), pb.size(), ab.data(), ab.size(), sealed)) {
        return nullptr;
    }

    jbyteArray out = env->NewByteArray(static_cast<jsize>(sealed.size()));
    env->SetByteArrayRegion(out, 0, static_cast<jsize>(sealed.size()), reinterpret_cast<const jbyte*>(sealed.data()));
    return out;
}

JNIEXPORT jbyteArray JNICALL
Java_com_telefam_company_app_engine_TelefamNativeBridge_nativeOpenAtRest(
    JNIEnv* env,
    jobject /* thiz */,
    jbyteArray key_bytes,
    jbyteArray sealed,
    jbyteArray aad) {
    jsize klen = env->GetArrayLength(key_bytes);
    jsize slen = env->GetArrayLength(sealed);
    jsize alen = aad ? env->GetArrayLength(aad) : 0;

    std::vector<uint8_t> kb(static_cast<size_t>(klen));
    std::vector<uint8_t> sb(static_cast<size_t>(slen));
    std::vector<uint8_t> ab(static_cast<size_t>(alen));

    env->GetByteArrayRegion(key_bytes, 0, klen, reinterpret_cast<jbyte*>(kb.data()));
    if (slen > 0) env->GetByteArrayRegion(sealed, 0, slen, reinterpret_cast<jbyte*>(sb.data()));
    if (alen > 0) env->GetByteArrayRegion(aad, 0, alen, reinterpret_cast<jbyte*>(ab.data()));

    telefam::core::AuthEngine engine(kb.data(), kb.size());
    std::vector<uint8_t> plain;
    if (!engine.open_at_rest(sb.data(), sb.size(), ab.data(), ab.size(), plain)) {
        return nullptr;
    }

    jbyteArray out = env->NewByteArray(static_cast<jsize>(plain.size()));
    if (!plain.empty()) {
        env->SetByteArrayRegion(out, 0, static_cast<jsize>(plain.size()), reinterpret_cast<const jbyte*>(plain.data()));
    }
    return out;
}

JNIEXPORT jboolean JNICALL
Java_com_telefam_company_app_engine_TelefamNativeBridge_nativeValidateAge13Plus(
    JNIEnv* /* env */,
    jobject /* thiz */,
    jint birth_year,
    jint birth_month,
    jint birth_day,
    jint current_year,
    jint current_month,
    jint current_day) {
    return telefam_validate_age_13_plus(
        birth_year, birth_month, birth_day, current_year, current_month, current_day) == TELEFAM_OK;
}

JNIEXPORT jstring JNICALL
Java_com_telefam_company_app_engine_TelefamNativeBridge_nativeFingerprintUpload(
    JNIEnv* env,
    jobject /* thiz */,
    jbyteArray image_bytes,
    jstring mime_type) {
    jsize len = env->GetArrayLength(image_bytes);
    if (len <= 0) return env->NewStringUTF("");
    std::vector<uint8_t> buf(static_cast<size_t>(len));
    env->GetByteArrayRegion(image_bytes, 0, len, reinterpret_cast<jbyte*>(buf.data()));
    auto hash = telefam::core::sha256(buf.data(), buf.size());
    std::string content_hex = telefam::core::to_hex(hash.data(), hash.size());
    std::string tagged = "telefam:upload:v1|" + jstring_to_std(env, mime_type) + "|" + content_hex;
    auto digest = telefam::core::sha256(reinterpret_cast<const uint8_t*>(tagged.data()), tagged.size());
    std::string out_hex = telefam::core::to_hex(digest.data(), digest.size());
    return env->NewStringUTF(out_hex.c_str());
}

JNIEXPORT jstring JNICALL
Java_com_telefam_company_app_engine_TelefamNativeBridge_nativeHashContactIdentifier(
    JNIEnv* env,
    jobject /* thiz */,
    jstring raw_contact) {
    std::string raw = jstring_to_std(env, raw_contact);
    char out_hex[65]{};
    if (telefam_hash_contact_identifier(raw.c_str(), out_hex, sizeof(out_hex)) != TELEFAM_OK) {
        return env->NewStringUTF("");
    }
    return env->NewStringUTF(out_hex);
}

JNIEXPORT jbyteArray JNICALL
Java_com_telefam_company_app_engine_TelefamNativeBridge_nativeCompressPayload(
    JNIEnv* env,
    jobject /* thiz */,
    jbyteArray input) {
    if (!input) return nullptr;
    jsize len = env->GetArrayLength(input);
    std::vector<uint8_t> src(static_cast<size_t>(len));
    if (len > 0) env->GetByteArrayRegion(input, 0, len, reinterpret_cast<jbyte*>(src.data()));
    std::vector<uint8_t> compressed;
    if (!telefam::core::compress_payload(src.data(), src.size(), compressed)) {
        return nullptr;
    }
    jbyteArray out = env->NewByteArray(static_cast<jsize>(compressed.size()));
    if (!compressed.empty()) {
        env->SetByteArrayRegion(out, 0, static_cast<jsize>(compressed.size()), reinterpret_cast<const jbyte*>(compressed.data()));
    }
    return out;
}

JNIEXPORT jbyteArray JNICALL
Java_com_telefam_company_app_engine_TelefamNativeBridge_nativeDecompressPayload(
    JNIEnv* env,
    jobject /* thiz */,
    jbyteArray input,
    jint max_out_len) {
    if (!input || max_out_len <= 0) return nullptr;
    jsize len = env->GetArrayLength(input);
    if (len <= 0) return nullptr;
    std::vector<uint8_t> src(static_cast<size_t>(len));
    env->GetByteArrayRegion(input, 0, len, reinterpret_cast<jbyte*>(src.data()));
    std::vector<uint8_t> plain;
    if (!telefam::core::decompress_payload(src.data(), src.size(), static_cast<size_t>(max_out_len), plain)) {
        return nullptr;
    }
    jbyteArray out = env->NewByteArray(static_cast<jsize>(plain.size()));
    if (!plain.empty()) {
        env->SetByteArrayRegion(out, 0, static_cast<jsize>(plain.size()), reinterpret_cast<const jbyte*>(plain.data()));
    }
    return out;
}

JNIEXPORT void JNICALL
Java_com_telefam_company_app_engine_TelefamNativeBridge_nativeSecureZeroBytes(
    JNIEnv* env,
    jobject /* thiz */,
    jbyteArray target) {
    if (!target) return;
    jsize len = env->GetArrayLength(target);
    if (len <= 0) return;
    std::vector<uint8_t> zeros(static_cast<size_t>(len), 0);
    env->SetByteArrayRegion(target, 0, len, reinterpret_cast<const jbyte*>(zeros.data()));
    telefam::core::secure_zero(zeros.data(), zeros.size());
}

}
