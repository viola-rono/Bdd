# Security Summary

**Reviewed Files**: 79
**Issues Resolved**: 8

### Issues Resolved
| Area | File | Line | What Was Happening | Impact | Status | How It Was Fixed |
|---|---|---|---|---|---|---|
| Session Authentication Bypass | `backend/go/internal/handler/auth.go` | 117 | Protected endpoints trusted an unauthenticated `X-Telefam-Account-ID` header and only checked Bearer token length instead of validating the token against cryptographic signatures and active database sessions. | High | Fixed | Replaced header trust with `AuthenticateBearer`, which decrypts and verifies AES-256-GCM Bearer tokens bound to `X-Telefam-Device-FP`, checks expiration, and verifies non-revoked sessions in `telefam_sessions` via `access_token_digest`. |
| Broken OTP Verification Digest | `core-engine/cpp/telefam_auth_engine.cpp` | 84 | OTP generation included the IP fingerprint in the HMAC payload while OTP verification omitted it, causing valid 6-digit codes to fail authentication. | High | Fixed | Aligned `create_otp_challenge` and `verify_otp_challenge` to compute the same canonical `email|otp|device_fingerprint` HMAC-SHA256 digest and added `compute_link_digest` for magic-link checks. |
| Unverified Email Magic-Link Endpoint | `backend/go/internal/handler/auth.go` | 332 | `VerifyLink` discarded its query verification variables and returned `200 OK` (`verified`) without validating `link_digest_hex` or consuming the challenge in PostgreSQL. | High | Fixed | Wired `Engine.ComputeLinkDigest` into `VerifyLink` inside an RLS-scoped `telefam_auth_worker` transaction that verifies, consumes, and marks the account verified while optionally issuing bound session tokens. |
| Missing Session Refresh & Revocation APIs | `backend/go/cmd/telefam-api/main.go` | 78 | Short-lived 15-minute access tokens were issued without `/v1/auth/refresh` or `/v1/auth/logout` endpoints on the backend or Android client. | Medium | Fixed | Added `/v1/auth/refresh` (rotating tokens with `refresh_token_digest` lookup and old session revocation) and `/v1/auth/logout` across Go, `TelefamAuthApi.kt`, `TelefamAuthRepository.kt`, and `TelefamAuthViewModel.kt`. |
| Media Upload Ownership Bypass | `backend/go/internal/handler/profile.go` | 121 | `SetupProfile` and `SaveBackgrounds` attached submitted `upload_id` values without verifying that the uploaded media belonged to the caller and matched the expected `media_kind`. | Medium | Fixed | Added strict UUID validation and ownership checks against `telefam_media_uploads` (`account_id` and `media_kind` matching `'avatar'` or `'background'`) before associating uploads. |
| Client IP Spoofing & Unthrottled Moderation Endpoints | `backend/go/internal/middleware/security.go` | 62 | `ExtractClientIP` unconditionally trusted client-supplied `X-Forwarded-For` headers, and media upload, report, block, and nickname endpoints lacked abuse rate limits. | Medium | Fixed | Gated `X-Forwarded-For` parsing behind `TELEFAM_TRUST_PROXY=true` and enforced shared per-account, per-device, and per-IP `RateGuard` throttling across media uploads, nicknames, blocks, and reports. |
| Local Vault Filename Traversal Risk | `app/src/main/java/com/telefam/company/app/security/TelefamEncryptedVault.kt` | 26 | File helper methods passed caller-supplied `fileName` directly to `File(context.filesDir, fileName)` without enforcing filename allowlisting or canonical sandbox checks. | Medium | Fixed | Added `requireSafeVaultFileName`, canonical parent-directory confinement inside `context.filesDir`, and checked atomic rename/copy persistence. |
| Dead Fallback & Bitmap Cleanup in Media Sanitizer | `app/src/main/java/com/telefam/company/app/security/TelefamMediaSanitizer.kt` | 191 | `sanitizeBitmapInternal` kept an unused WebP fallback branch despite enforcing strict JPEG output and did not guard `output.recycle()` in a `try/finally` block. | Low | Fixed | Removed the dead WebP branch, ensured strict JPEG re-encoding with magic-byte validation, and moved `output.recycle()` into `finally`. |

### Safeguards Verified
| Area | File | How It's Protected |
|---|---|---|
| Encryption at Rest (Backend) | `core-engine/cpp/telefam_crypto.cpp` | Uses C++ AES-256-GCM with per-field Additional Authenticated Data (AAD) and HKDF-SHA256 subkeys derived from `TELEFAM_MASTER_KEY_HEX`. |
| Encryption at Rest (Android) | `app/src/main/java/com/telefam/company/app/security/TelefamEncryptedVault.kt` | Encrypts all cached tokens, profiles, media, and contacts queues using Android Keystore 256-bit AES-GCM keys bound to package AAD. |
| Database Isolation (RLS) | `backend/sql/rls_policies.sql` | Forces Row-Level Security on all 14 tables (`telefam_api_role` and `telefam_auth_worker`), binding access to `app.current_account_id`, `app.current_device_fp`, and `app.current_link_digest`. |
| OTP & Rate-Limit Escalation | `core-engine/cpp/telefam_ratelimit.cpp` | Enforces 3x 60s, then 15m, 1h, and 24h cooldown windows across account, device, and IP buckets, backed by an Erlang distributed limiter. |
| Media Upload Isolation | `backend/go/internal/handler/profile.go` | Caps uploads to 2 MiB and 4096x4096 dimensions, validates content magic bytes, decodes and re-encodes to strip EXIF metadata, and enforces a 5-second timeout. |
| Device Transport & Error Sanitization | `app/src/main/java/com/telefam/company/app/data/remote/TelefamNetworkClient.kt` | Enforces HTTPS with `MODERN_TLS`/`RESTRICTED_TLS` and returns generic user-safe errors without leaking stack traces or internal state. |

## PoC Verification

### 1. Forged Account Header & Unauthenticated Bearer Token Rejection

#### Summary
| Field | Value |
|---|---|
| Issue Type | Broken Session Authentication & Header Spoofing |
| Impact | High |
| Affected File | `backend/go/internal/handler/auth.go:117` |
| Test Scenario | `GET /v1/contacts/discover` or `POST /v1/profile/setup` with forged `Authorization: Bearer aaaaaaaaaaaaaaaaaaaaaaaa` and `X-Telefam-Account-ID: <victim-uuid>` |

#### How It Was Fixed
Replaced header-based account extraction with `AuthenticateBearer`, which decrypts the AES-256-GCM `access_token`, compares the bound `device_fingerprint` in constant time against `X-Telefam-Device-FP`, verifies token expiry, and confirms an active non-revoked session row via `access_token_digest` in `telefam_sessions`.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | Forged request arrives at `ContactsHandler.Discover` (`contacts.go:118`) or `ProfileHandler.SetupProfile` (`profile.go:60`) | `AuthenticateBearer(r, h.Engine, h.DB)` is called |
| 2 | `AuthenticateBearer` decodes Base64URL and invokes `engine.OpenAtRest(..., "access_token:v1")` (`auth.go:138`) | Decryption fails on forged token (or `subtle.ConstantTimeCompare` fails on mismatched `deviceFP` at `auth.go:152`) |
| 3 | Handler receives `ok == false` and calls `middleware.WriteSanitizedError(w, 401, ...)` | **Rejected with HTTP 401** |

#### Conclusion
**Fix Verified** - Attackers cannot impersonate another account by supplying `X-Telefam-Account-ID` or arbitrary 20+ character Bearer strings.

---

### 2. Unverified Email Magic-Link Token Rejection

#### Summary
| Field | Value |
|---|---|
| Issue Type | Missing Cryptographic Verification on Magic Link |
| Impact | High |
| Affected File | `backend/go/internal/handler/auth.go:332` |
| Test Scenario | `GET /v1/auth/link/verify?token=0000...0000&email=victim@telefam.company` (64 zeros not backed by an unconsumed challenge) |

#### How It Was Fixed
`VerifyLink` now validates the email and 64-character hex token, computes the C++ HMAC-SHA256 `linkDigest` via `Engine.ComputeLinkDigest`, binds PostgreSQL RLS `app.current_link_digest`, verifies an unconsumed non-expired challenge row, and marks the challenge consumed before issuing any session.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | Crafted GET request arrives at `AuthHandler.VerifyLink` (`auth.go:332`) | Syntax check passes for 64-hex token and valid email |
| 2 | `h.Engine.ComputeLinkDigest(normEmail, token)` (`auth.go:350`) computes HMAC using `otp_key_` | Digest does not match any active `telefam_otp_challenges` row |
| 3 | `tx.QueryRow(...)` (`auth.go:383`) returns `pgx.ErrNoRows`; handler returns sanitized 401 | **Rejected with HTTP 401** |

#### Conclusion
**Fix Verified** - Arbitrary 64-character tokens can no longer bypass email verification or forge verified sessions.

---

### 3. OTP Digest Verification Parity

#### Summary
| Field | Value |
|---|---|
| Issue Type | Authentication Digest Mismatch |
| Impact | High |
| Affected File | `core-engine/cpp/telefam_auth_engine.cpp:84` |
| Test Scenario | `create_otp_challenge("user@telefam.company", dev_fp, ip_fp_1, ...)` followed by `verify_otp_challenge("user@telefam.company", out_otp, out_otp_digest_hex, dev_fp, dev_fp, ...)` |

#### How It Was Fixed
Aligned `create_otp_challenge` (`telefam_auth_engine.cpp:84`) with `verify_otp_challenge` (`telefam_auth_engine.cpp:122`) so both hash the exact canonical string `norm + "|" + otp + "|" + device_fp`.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | `create_otp_challenge` computes `otp_msg = norm + "|" + out_otp + "|" + device_fp` (`telefam_auth_engine.cpp:84`) | Stores HMAC digest in `out_otp_digest_hex` |
| 2 | `verify_otp_challenge` verifies expiry, 6-digit format, and device binding (`telefam_auth_engine.cpp:111-119`) | Proceeds to HMAC comparison |
| 3 | `candidate_msg = norm + "|" + otp_input + "|" + device_fp` (`telefam_auth_engine.cpp:122`) matches in constant time (`line 129`) | **Verified (`TELEFAM_OK`)** |

#### Conclusion
**Fix Verified** - Valid 6-digit OTP codes from the bound device consistently pass verification even across mobile IP handoffs.

---

### 4. Cross-Account Upload ID Reference Prevention

#### Summary
| Field | Value |
|---|---|
| Issue Type | Insecure Direct Object Reference (IDOR) on Media Uploads |
| Impact | Medium |
| Affected File | `backend/go/internal/handler/profile.go:121` & `333` |
| Test Scenario | Attacker sends `POST /v1/profile/backgrounds` with `{"upload_ids":["<other-users-upload-uuid>"]}` or `POST /v1/profile/setup` with another user's `avatar_upload_id` |

#### How It Was Fixed
Both `SetupProfile` and `SaveBackgrounds` validate every ID with `isValidUUID` and query `telefam_media_uploads` confirming `account_id = caller` and matching `media_kind` (`'avatar'` or `'background'`) before writing to `telefam_profiles` or `telefam_profile_backgrounds`.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | Authenticated caller submits foreign `upload_id` to `SaveBackgrounds` (`profile.go:294`) | UUID syntax check passes (`line 313`) |
| 2 | Ownership query checks `upload_id = $1::uuid AND account_id = $2::uuid AND media_kind = 'background'` (`profile.go:335-340`) | Returns `owned == false` |
| 3 | Handler aborts transaction and calls `WriteSanitizedError(w, 403, ...)` (`profile.go:342`) | **Blocked with HTTP 403** |

#### Conclusion
**Fix Verified** - Users cannot link or expose another account's encrypted media uploads in their profile or background slots.

---

### 5. Proxy Header Spoofing & Abuse Throttling on Moderation/Media Routes

#### Summary
| Field | Value |
|---|---|
| Issue Type | IP Rate-Limit Bypass & Unthrottled Abuse Surface |
| Impact | Medium |
| Affected File | `backend/go/internal/middleware/security.go:62` & `backend/go/internal/handler/rate_guard.go:29` |
| Test Scenario | Rapid `POST /v1/users/report` burst (>5 requests/min) with rotating spoofed `X-Forwarded-For: 1.2.3.4` headers |

#### How It Was Fixed
`ExtractClientIP` now ignores `X-Forwarded-For` unless `TELEFAM_TRUST_PROXY=true` is explicitly configured in the deployment environment, and `RateGuard.CheckAndScore` enforces per-account, per-device, and per-IP sliding limits across report, block, nickname, and media upload handlers.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | Burst requests arrive at `UsersHandler.ReportUser` (`users.go:473`) with spoofed `X-Forwarded-For` | Enters `AuthenticateBearer` and `Guard.CheckAndScore` |
| 2 | `ExtractClientIP` (`security.go:63`) skips `X-Forwarded-For` when `TELEFAM_TRUST_PROXY != "true"` and hashes `r.RemoteAddr` | Real socket IP used consistently |
| 3 | 6th report in 60s exceeds `accLimit = 5` (`rate_guard.go:41`) or triggers bot cadence risk score >= 80 (`rate_guard.go:97`) | **Blocked with HTTP 429** |

#### Conclusion
**Fix Verified** - Rotating `X-Forwarded-For` headers cannot evade per-IP throttling, and moderation/upload endpoints enforce multi-scope rate limits.

---

### 6. Android Encrypted Vault Path Traversal Confinement

#### Summary
| Field | Value |
|---|---|
| Issue Type | Path Traversal in Local Encrypted Storage |
| Impact | Medium |
| Affected File | `app/src/main/java/com/telefam/company/app/security/TelefamEncryptedVault.kt:26` |
| Test Scenario | Calling `requireSafeVaultFileName("../../etc/passwd")` or `writeEncryptedString("../escape.enc", ...)` |

#### How It Was Fixed
Added `requireSafeVaultFileName` enforcing a strict filename allowlist (`^[a-zA-Z0-9][a-zA-Z0-9._-]{0,95}$`) and disallowing `..`, slashes, and null bytes, paired with `resolveSafeVaultFile` confirming canonical path confinement within `context.filesDir`. Verified by `TelefamCoreEngineTest.encryptedVault_rejectsPathTraversalAndIllegalNames`.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | Traversal input `../../etc/passwd` is passed to `TelefamEncryptedVault` (`TelefamEncryptedVault.kt:39`) | `requireSafeVaultFileName` runs at line 28 |
| 2 | Pattern mismatch and `/` / `..` checks fail at lines 29-35 | Throws `IllegalArgumentException` before touching `File` I/O |
| 3 | Even for valid names, `resolveSafeVaultFile` verifies `target.parentFile == baseDir` (`line 42`) | **Traversal Blocked** |

#### Conclusion
**Fix Verified** - Encrypted vault operations are strictly confined to valid filenames inside the app sandbox files directory.
