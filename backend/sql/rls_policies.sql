-- Telefam Zero-Trust PostgreSQL Schema & Row-Level Security (RLS) Policies
-- All sensitive PII, hardware attributes, profiles, and media uploads are compressed
-- and encrypted at rest by the C++ core engine (AES-256-GCM) before storage.

CREATE EXTENSION IF NOT EXISTS pgcrypto;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'telefam_api_role') THEN
        CREATE ROLE telefam_api_role NOLOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'telefam_auth_worker') THEN
        CREATE ROLE telefam_auth_worker NOLOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT;
    END IF;
END $$;

CREATE TABLE IF NOT EXISTS telefam_accounts (
    account_id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email_blind_index   CHAR(64) NOT NULL UNIQUE,
    encrypted_email     BYTEA NOT NULL,
    google_sub_hash     CHAR(64) UNIQUE,
    email_verified      BOOLEAN NOT NULL DEFAULT FALSE,
    profile_completed   BOOLEAN NOT NULL DEFAULT FALSE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS telefam_devices (
    device_id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    account_id              UUID NOT NULL REFERENCES telefam_accounts(account_id) ON DELETE CASCADE,
    device_fingerprint      CHAR(64) NOT NULL,
    ip_fingerprint          CHAR(64) NOT NULL,
    encrypted_hw_profile    BYTEA NOT NULL,
    encrypted_imei_digest   BYTEA NOT NULL,
    encrypted_ip_meta       BYTEA NOT NULL,
    attestation_verified    BOOLEAN NOT NULL DEFAULT FALSE,
    last_seen_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (account_id, device_fingerprint)
);

CREATE TABLE IF NOT EXISTS telefam_otp_challenges (
    challenge_id        UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    account_id          UUID NOT NULL REFERENCES telefam_accounts(account_id) ON DELETE CASCADE,
    device_fingerprint  CHAR(64) NOT NULL,
    ip_fingerprint      CHAR(64) NOT NULL,
    otp_digest_hex      CHAR(64) NOT NULL,
    link_digest_hex     CHAR(64) NOT NULL UNIQUE,
    failed_attempts     SMALLINT NOT NULL DEFAULT 0 CHECK (failed_attempts >= 0 AND failed_attempts <= 5),
    consumed            BOOLEAN NOT NULL DEFAULT FALSE,
    expires_at          TIMESTAMPTZ NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS telefam_sessions (
    session_id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    account_id              UUID NOT NULL REFERENCES telefam_accounts(account_id) ON DELETE CASCADE,
    device_fingerprint      CHAR(64) NOT NULL,
    ip_fingerprint          CHAR(64) NOT NULL,
    access_token_digest     CHAR(64) NOT NULL UNIQUE,
    refresh_token_digest    CHAR(64) NOT NULL UNIQUE,
    encrypted_session_blob  BYTEA NOT NULL,
    revoked                 BOOLEAN NOT NULL DEFAULT FALSE,
    expires_at              TIMESTAMPTZ NOT NULL,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS telefam_rate_limits (
    bucket_key          CHAR(64) PRIMARY KEY,
    bucket_scope        TEXT NOT NULL CHECK (bucket_scope IN ('account', 'device', 'ip')),
    send_count          INTEGER NOT NULL DEFAULT 0,
    next_allowed_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    window_reset_at     TIMESTAMPTZ NOT NULL DEFAULT (NOW() + INTERVAL '24 hours'),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS telefam_media_uploads (
    upload_id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    account_id              UUID NOT NULL REFERENCES telefam_accounts(account_id) ON DELETE CASCADE,
    media_kind              TEXT NOT NULL DEFAULT 'avatar' CHECK (media_kind IN ('avatar', 'background', 'post')),
    upload_fingerprint      CHAR(64) NOT NULL,
    mime_type               TEXT NOT NULL CHECK (mime_type IN ('image/jpeg', 'image/png')),
    byte_size               INTEGER NOT NULL CHECK (byte_size > 0 AND byte_size <= 2097152),
    compressed_encrypted    BYTEA NOT NULL,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS telefam_profiles (
    account_id              UUID PRIMARY KEY REFERENCES telefam_accounts(account_id) ON DELETE CASCADE,
    username_blind_index    CHAR(64) NOT NULL UNIQUE,
    encrypted_full_name     BYTEA NOT NULL,
    encrypted_username      BYTEA NOT NULL,
    encrypted_phone         BYTEA NOT NULL,
    encrypted_gender        BYTEA NOT NULL,
    encrypted_dob           BYTEA NOT NULL,
    encrypted_location      BYTEA NOT NULL,
    encrypted_bio           BYTEA NOT NULL,
    avatar_upload_id        UUID REFERENCES telefam_media_uploads(upload_id) ON DELETE SET NULL,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_telefam_devices_account ON telefam_devices(account_id);
CREATE INDEX IF NOT EXISTS idx_telefam_otp_account_active ON telefam_otp_challenges(account_id, expires_at) WHERE consumed = FALSE;
CREATE INDEX IF NOT EXISTS idx_telefam_sessions_account_active ON telefam_sessions(account_id, expires_at) WHERE revoked = FALSE;
CREATE INDEX IF NOT EXISTS idx_telefam_sessions_access_digest ON telefam_sessions(access_token_digest) WHERE revoked = FALSE;
CREATE INDEX IF NOT EXISTS idx_telefam_media_account ON telefam_media_uploads(account_id);

-- Enable & Force Row-Level Security on every table
ALTER TABLE telefam_accounts ENABLE ROW LEVEL SECURITY;
ALTER TABLE telefam_accounts FORCE ROW LEVEL SECURITY;

ALTER TABLE telefam_devices ENABLE ROW LEVEL SECURITY;
ALTER TABLE telefam_devices FORCE ROW LEVEL SECURITY;

ALTER TABLE telefam_otp_challenges ENABLE ROW LEVEL SECURITY;
ALTER TABLE telefam_otp_challenges FORCE ROW LEVEL SECURITY;

ALTER TABLE telefam_sessions ENABLE ROW LEVEL SECURITY;
ALTER TABLE telefam_sessions FORCE ROW LEVEL SECURITY;

ALTER TABLE telefam_rate_limits ENABLE ROW LEVEL SECURITY;
ALTER TABLE telefam_rate_limits FORCE ROW LEVEL SECURITY;

ALTER TABLE telefam_media_uploads ENABLE ROW LEVEL SECURITY;
ALTER TABLE telefam_media_uploads FORCE ROW LEVEL SECURITY;

ALTER TABLE telefam_profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE telefam_profiles FORCE ROW LEVEL SECURITY;

CREATE POLICY accounts_self_isolation ON telefam_accounts
    FOR ALL TO telefam_api_role
    USING (account_id::text = NULLIF(current_setting('app.current_account_id', true), ''))
    WITH CHECK (account_id::text = NULLIF(current_setting('app.current_account_id', true), ''));

CREATE POLICY accounts_auth_worker ON telefam_accounts
    FOR ALL TO telefam_auth_worker
    USING (TRUE)
    WITH CHECK (TRUE);

CREATE POLICY devices_owner_and_fp_isolation ON telefam_devices
    FOR ALL TO telefam_api_role
    USING (
        account_id::text = NULLIF(current_setting('app.current_account_id', true), '')
        AND device_fingerprint = NULLIF(current_setting('app.current_device_fp', true), '')
    )
    WITH CHECK (
        account_id::text = NULLIF(current_setting('app.current_account_id', true), '')
        AND device_fingerprint = NULLIF(current_setting('app.current_device_fp', true), '')
    );

CREATE POLICY devices_auth_worker ON telefam_devices
    FOR ALL TO telefam_auth_worker
    USING (TRUE)
    WITH CHECK (TRUE);

CREATE POLICY otp_device_bound_isolation ON telefam_otp_challenges
    FOR ALL TO telefam_auth_worker
    USING (
        device_fingerprint = NULLIF(current_setting('app.current_device_fp', true), '')
        OR link_digest_hex = NULLIF(current_setting('app.current_link_digest', true), '')
    )
    WITH CHECK (
        device_fingerprint = NULLIF(current_setting('app.current_device_fp', true), '')
    );

CREATE POLICY sessions_strict_binding ON telefam_sessions
    FOR ALL TO telefam_api_role
    USING (
        account_id::text = NULLIF(current_setting('app.current_account_id', true), '')
        AND device_fingerprint = NULLIF(current_setting('app.current_device_fp', true), '')
        AND revoked = FALSE
        AND expires_at > NOW()
    )
    WITH CHECK (
        account_id::text = NULLIF(current_setting('app.current_account_id', true), '')
        AND device_fingerprint = NULLIF(current_setting('app.current_device_fp', true), '')
    );

CREATE POLICY sessions_auth_worker ON telefam_sessions
    FOR ALL TO telefam_auth_worker
    USING (TRUE)
    WITH CHECK (TRUE);

CREATE POLICY rate_limits_worker_only ON telefam_rate_limits
    FOR ALL TO telefam_auth_worker
    USING (TRUE)
    WITH CHECK (TRUE);

CREATE POLICY profiles_owner_isolation ON telefam_profiles
    FOR ALL TO telefam_api_role
    USING (account_id::text = NULLIF(current_setting('app.current_account_id', true), ''))
    WITH CHECK (account_id::text = NULLIF(current_setting('app.current_account_id', true), ''));

CREATE POLICY profiles_auth_worker ON telefam_profiles
    FOR ALL TO telefam_auth_worker
    USING (TRUE)
    WITH CHECK (TRUE);

CREATE POLICY media_owner_isolation ON telefam_media_uploads
    FOR ALL TO telefam_api_role
    USING (account_id::text = NULLIF(current_setting('app.current_account_id', true), ''))
    WITH CHECK (account_id::text = NULLIF(current_setting('app.current_account_id', true), ''));

CREATE POLICY media_auth_worker ON telefam_media_uploads
    FOR ALL TO telefam_auth_worker
    USING (TRUE)
    WITH CHECK (TRUE);

CREATE TABLE IF NOT EXISTS telefam_follows (
    follower_id     UUID NOT NULL REFERENCES telefam_accounts(account_id) ON DELETE CASCADE,
    followee_id     UUID NOT NULL REFERENCES telefam_accounts(account_id) ON DELETE CASCADE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (follower_id, followee_id),
    CHECK (follower_id <> followee_id)
);

CREATE TABLE IF NOT EXISTS telefam_contact_hashes (
    account_id      UUID NOT NULL REFERENCES telefam_accounts(account_id) ON DELETE CASCADE,
    contact_hash    CHAR(64) NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (account_id, contact_hash)
);

CREATE TABLE IF NOT EXISTS telefam_follow_risk_events (
    event_id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    account_id          UUID NOT NULL REFERENCES telefam_accounts(account_id) ON DELETE CASCADE,
    device_fingerprint  CHAR(64) NOT NULL,
    ip_fingerprint      CHAR(64) NOT NULL,
    action_type         TEXT NOT NULL CHECK (action_type IN ('follow', 'unfollow', 'sync', 'report', 'block', 'nickname', 'media', 'privacy', 'theme', 'chat_send', 'chat_key', 'chat_ws', 'fcm', 'mute', 'disappearing', 'chat_react', 'chat_edit', 'chat_pin', 'chat_delete')),
    risk_score          SMALLINT NOT NULL CHECK (risk_score >= 0 AND risk_score <= 100),
    blocked             BOOLEAN NOT NULL DEFAULT FALSE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_telefam_follows_followee ON telefam_follows(followee_id, follower_id);
CREATE INDEX IF NOT EXISTS idx_telefam_contact_hashes_hash ON telefam_contact_hashes(contact_hash);
CREATE INDEX IF NOT EXISTS idx_telefam_risk_account_time ON telefam_follow_risk_events(account_id, created_at DESC);

ALTER TABLE telefam_follows ENABLE ROW LEVEL SECURITY;
ALTER TABLE telefam_follows FORCE ROW LEVEL SECURITY;

ALTER TABLE telefam_contact_hashes ENABLE ROW LEVEL SECURITY;
ALTER TABLE telefam_contact_hashes FORCE ROW LEVEL SECURITY;

ALTER TABLE telefam_follow_risk_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE telefam_follow_risk_events FORCE ROW LEVEL SECURITY;

CREATE POLICY follows_participant_read ON telefam_follows
    FOR SELECT TO telefam_api_role
    USING (
        follower_id::text = NULLIF(current_setting('app.current_account_id', true), '')
        OR followee_id::text = NULLIF(current_setting('app.current_account_id', true), '')
    );

CREATE POLICY follows_owner_write ON telefam_follows
    FOR INSERT TO telefam_api_role
    WITH CHECK (follower_id::text = NULLIF(current_setting('app.current_account_id', true), ''));

CREATE POLICY follows_owner_delete ON telefam_follows
    FOR DELETE TO telefam_api_role
    USING (follower_id::text = NULLIF(current_setting('app.current_account_id', true), ''));

CREATE POLICY follows_auth_worker ON telefam_follows
    FOR ALL TO telefam_auth_worker
    USING (TRUE)
    WITH CHECK (TRUE);

CREATE POLICY contact_hashes_owner_isolation ON telefam_contact_hashes
    FOR ALL TO telefam_api_role
    USING (account_id::text = NULLIF(current_setting('app.current_account_id', true), ''))
    WITH CHECK (account_id::text = NULLIF(current_setting('app.current_account_id', true), ''));

CREATE POLICY contact_hashes_auth_worker ON telefam_contact_hashes
    FOR ALL TO telefam_auth_worker
    USING (TRUE)
    WITH CHECK (TRUE);

CREATE POLICY risk_events_worker_only ON telefam_follow_risk_events
    FOR ALL TO telefam_auth_worker
    USING (TRUE)
    WITH CHECK (TRUE);

CREATE TABLE IF NOT EXISTS telefam_profile_backgrounds (
    account_id      UUID NOT NULL REFERENCES telefam_accounts(account_id) ON DELETE CASCADE,
    slot_index      SMALLINT NOT NULL CHECK (slot_index >= 0 AND slot_index < 5),
    upload_id       UUID NOT NULL REFERENCES telefam_media_uploads(upload_id) ON DELETE CASCADE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (account_id, slot_index)
);

ALTER TABLE telefam_profile_backgrounds ENABLE ROW LEVEL SECURITY;
ALTER TABLE telefam_profile_backgrounds FORCE ROW LEVEL SECURITY;

CREATE POLICY profile_backgrounds_owner_isolation ON telefam_profile_backgrounds
    FOR ALL TO telefam_api_role
    USING (account_id::text = NULLIF(current_setting('app.current_account_id', true), ''))
    WITH CHECK (account_id::text = NULLIF(current_setting('app.current_account_id', true), ''));

CREATE POLICY profile_backgrounds_auth_worker ON telefam_profile_backgrounds
    FOR ALL TO telefam_auth_worker
    USING (TRUE)
    WITH CHECK (TRUE);

CREATE TABLE IF NOT EXISTS telefam_user_nicknames (
    owner_account_id    UUID NOT NULL REFERENCES telefam_accounts(account_id) ON DELETE CASCADE,
    target_account_id   UUID NOT NULL REFERENCES telefam_accounts(account_id) ON DELETE CASCADE,
    encrypted_nickname  BYTEA NOT NULL,
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (owner_account_id, target_account_id),
    CHECK (owner_account_id <> target_account_id)
);

CREATE TABLE IF NOT EXISTS telefam_user_blocks (
    blocker_id  UUID NOT NULL REFERENCES telefam_accounts(account_id) ON DELETE CASCADE,
    blocked_id  UUID NOT NULL REFERENCES telefam_accounts(account_id) ON DELETE CASCADE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (blocker_id, blocked_id),
    CHECK (blocker_id <> blocked_id)
);

CREATE TABLE IF NOT EXISTS telefam_user_reports (
    report_id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reporter_id         UUID NOT NULL REFERENCES telefam_accounts(account_id) ON DELETE CASCADE,
    target_account_id   UUID NOT NULL REFERENCES telefam_accounts(account_id) ON DELETE CASCADE,
    reason_code         TEXT NOT NULL CHECK (reason_code IN ('spam', 'harassment', 'impersonation', 'inappropriate', 'other')),
    encrypted_details   BYTEA NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK (reporter_id <> target_account_id)
);

CREATE INDEX IF NOT EXISTS idx_telefam_blocks_blocked ON telefam_user_blocks(blocked_id);
CREATE INDEX IF NOT EXISTS idx_telefam_reports_reporter ON telefam_user_reports(reporter_id, created_at DESC);

ALTER TABLE telefam_user_nicknames ENABLE ROW LEVEL SECURITY;
ALTER TABLE telefam_user_nicknames FORCE ROW LEVEL SECURITY;

ALTER TABLE telefam_user_blocks ENABLE ROW LEVEL SECURITY;
ALTER TABLE telefam_user_blocks FORCE ROW LEVEL SECURITY;

ALTER TABLE telefam_user_reports ENABLE ROW LEVEL SECURITY;
ALTER TABLE telefam_user_reports FORCE ROW LEVEL SECURITY;

CREATE POLICY user_nicknames_owner_isolation ON telefam_user_nicknames
    FOR ALL TO telefam_api_role
    USING (owner_account_id::text = NULLIF(current_setting('app.current_account_id', true), ''))
    WITH CHECK (owner_account_id::text = NULLIF(current_setting('app.current_account_id', true), ''));

CREATE POLICY user_nicknames_auth_worker ON telefam_user_nicknames
    FOR ALL TO telefam_auth_worker
    USING (TRUE)
    WITH CHECK (TRUE);

CREATE POLICY user_blocks_owner_isolation ON telefam_user_blocks
    FOR ALL TO telefam_api_role
    USING (blocker_id::text = NULLIF(current_setting('app.current_account_id', true), ''))
    WITH CHECK (blocker_id::text = NULLIF(current_setting('app.current_account_id', true), ''));

CREATE POLICY user_blocks_auth_worker ON telefam_user_blocks
    FOR ALL TO telefam_auth_worker
    USING (TRUE)
    WITH CHECK (TRUE);

CREATE POLICY user_reports_owner_isolation ON telefam_user_reports
    FOR ALL TO telefam_api_role
    USING (reporter_id::text = NULLIF(current_setting('app.current_account_id', true), ''))
    WITH CHECK (reporter_id::text = NULLIF(current_setting('app.current_account_id', true), ''));

CREATE POLICY user_reports_auth_worker ON telefam_user_reports
    FOR ALL TO telefam_auth_worker
    USING (TRUE)
    WITH CHECK (TRUE);

CREATE TABLE IF NOT EXISTS telefam_privacy_settings (
    account_id          UUID PRIMARY KEY REFERENCES telefam_accounts(account_id) ON DELETE CASCADE,
    who_can_screenshot  TEXT NOT NULL DEFAULT 'anyone' CHECK (who_can_screenshot IN ('anyone', 'no_one')),
    online_indicators   TEXT NOT NULL DEFAULT 'anyone' CHECK (online_indicators IN ('anyone', 'no_one')),
    typing_indicators   TEXT NOT NULL DEFAULT 'anyone' CHECK (typing_indicators IN ('anyone', 'no_one')),
    read_receipt        BOOLEAN NOT NULL DEFAULT TRUE,
    forward_message     TEXT NOT NULL DEFAULT 'anyone' CHECK (forward_message IN ('anyone', 'no_one')),
    copy_message        TEXT NOT NULL DEFAULT 'anyone' CHECK (copy_message IN ('anyone', 'no_one')),
    save_media          TEXT NOT NULL DEFAULT 'anyone' CHECK (save_media IN ('anyone', 'no_one')),
    message_request     BOOLEAN NOT NULL DEFAULT TRUE,
    allow_calls         TEXT NOT NULL DEFAULT 'anyone' CHECK (allow_calls IN ('anyone', 'no_one')),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS telefam_chat_themes (
    account_id  UUID PRIMARY KEY REFERENCES telefam_accounts(account_id) ON DELETE CASCADE,
    theme_id    TEXT NOT NULL DEFAULT 'classic_home' CHECK (theme_id IN (
        'classic_home',
        'spring_meadow',
        'winter_frost',
        'ocean_reef',
        'scholar_chalk',
        'dusk_blossom',
        'velvet_neon',
        'festive_hearth',
        'retro_arcade'
    )),
    color_mode  TEXT NOT NULL DEFAULT 'system' CHECK (color_mode IN ('system', 'light', 'dark')),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE telefam_privacy_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE telefam_privacy_settings FORCE ROW LEVEL SECURITY;

ALTER TABLE telefam_chat_themes ENABLE ROW LEVEL SECURITY;
ALTER TABLE telefam_chat_themes FORCE ROW LEVEL SECURITY;

CREATE POLICY privacy_owner_isolation ON telefam_privacy_settings
    FOR ALL TO telefam_api_role
    USING (account_id::text = NULLIF(current_setting('app.current_account_id', true), ''))
    WITH CHECK (account_id::text = NULLIF(current_setting('app.current_account_id', true), ''));

CREATE POLICY privacy_auth_worker ON telefam_privacy_settings
    FOR ALL TO telefam_auth_worker
    USING (TRUE)
    WITH CHECK (TRUE);

CREATE POLICY chat_themes_owner_isolation ON telefam_chat_themes
    FOR ALL TO telefam_api_role
    USING (account_id::text = NULLIF(current_setting('app.current_account_id', true), ''))
    WITH CHECK (account_id::text = NULLIF(current_setting('app.current_account_id', true), ''));

CREATE POLICY chat_themes_auth_worker ON telefam_chat_themes
    FOR ALL TO telefam_auth_worker
    USING (TRUE)
    WITH CHECK (TRUE);

-- ============================================================================
-- Signal Protocol E2EE Key Directory, Encrypted Individual Chats & FCM Security
-- ============================================================================

CREATE TABLE IF NOT EXISTS telefam_signal_identities (
    account_id          UUID NOT NULL REFERENCES telefam_accounts(account_id) ON DELETE CASCADE,
    device_id           INTEGER NOT NULL DEFAULT 1,
    registration_id     INTEGER NOT NULL CHECK (registration_id > 0),
    identity_key_b64    TEXT NOT NULL,
    signed_prekey_id    INTEGER NOT NULL,
    signed_prekey_b64   TEXT NOT NULL,
    signed_prekey_sig_b64 TEXT NOT NULL,
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (account_id, device_id)
);

CREATE TABLE IF NOT EXISTS telefam_signal_prekeys (
    account_id      UUID NOT NULL REFERENCES telefam_accounts(account_id) ON DELETE CASCADE,
    device_id       INTEGER NOT NULL DEFAULT 1,
    prekey_id       INTEGER NOT NULL,
    public_key_b64  TEXT NOT NULL,
    consumed        BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (account_id, device_id, prekey_id)
);

CREATE INDEX IF NOT EXISTS idx_signal_prekeys_avail
    ON telefam_signal_prekeys(account_id, device_id, prekey_id)
    WHERE consumed = FALSE;

CREATE TABLE IF NOT EXISTS telefam_conversations (
    conversation_id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_a                  UUID NOT NULL REFERENCES telefam_accounts(account_id) ON DELETE CASCADE,
    user_b                  UUID NOT NULL REFERENCES telefam_accounts(account_id) ON DELETE CASCADE,
    pair_hmac               CHAR(64) NOT NULL UNIQUE,
    disappearing_ttl_sec    BIGINT NOT NULL DEFAULT 0 CHECK (disappearing_ttl_sec >= 0 AND disappearing_ttl_sec <= 31536000),
    pinned_message_id       UUID,
    last_message_id         UUID,
    last_message_seq        BIGINT NOT NULL DEFAULT 0,
    last_message_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK (user_a < user_b)
);

CREATE INDEX IF NOT EXISTS idx_telefam_conv_user_a ON telefam_conversations(user_a, last_message_at DESC);
CREATE INDEX IF NOT EXISTS idx_telefam_conv_user_b ON telefam_conversations(user_b, last_message_at DESC);

CREATE TABLE IF NOT EXISTS telefam_conversation_settings (
    conversation_id UUID NOT NULL REFERENCES telefam_conversations(conversation_id) ON DELETE CASCADE,
    account_id      UUID NOT NULL REFERENCES telefam_accounts(account_id) ON DELETE CASCADE,
    muted_until     TIMESTAMPTZ,
    unread_count    INTEGER NOT NULL DEFAULT 0 CHECK (unread_count >= 0),
    last_read_seq   BIGINT NOT NULL DEFAULT 0,
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (conversation_id, account_id)
);

CREATE TABLE IF NOT EXISTS telefam_messages (
    message_id          UUID PRIMARY KEY,
    conversation_id     UUID NOT NULL REFERENCES telefam_conversations(conversation_id) ON DELETE CASCADE,
    seq_id              BIGSERIAL NOT NULL,
    sender_id           UUID NOT NULL REFERENCES telefam_accounts(account_id) ON DELETE CASCADE,
    recipient_id        UUID NOT NULL REFERENCES telefam_accounts(account_id) ON DELETE CASCADE,
    sender_device_fp    CHAR(64) NOT NULL,
    msg_type            TEXT NOT NULL CHECK (msg_type IN ('text', 'sticker', 'gif', 'clip', 'voice', 'voice_once', 'system')),
    e2ee_protocol       TEXT NOT NULL CHECK (e2ee_protocol IN ('signal_prekey', 'signal_whisper', 'sealed_envelope')),
    ciphertext_blob     BYTEA NOT NULL,
    reply_to_message_id UUID,
    forwarded_from_user_id UUID,
    media_url           TEXT NOT NULL DEFAULT '',
    media_duration_ms   INTEGER NOT NULL DEFAULT 0 CHECK (media_duration_ms >= 0 AND media_duration_ms <= 600000),
    status              TEXT NOT NULL DEFAULT 'sent' CHECK (status IN ('sent', 'delivered', 'seen')),
    view_once_consumed  BOOLEAN NOT NULL DEFAULT FALSE,
    edited_at           TIMESTAMPTZ,
    deleted_for_a       BOOLEAN NOT NULL DEFAULT FALSE,
    deleted_for_b       BOOLEAN NOT NULL DEFAULT FALSE,
    expires_at          TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS telefam_message_reactions (
    message_id      UUID NOT NULL REFERENCES telefam_messages(message_id) ON DELETE CASCADE,
    conversation_id UUID NOT NULL REFERENCES telefam_conversations(conversation_id) ON DELETE CASCADE,
    account_id      UUID NOT NULL REFERENCES telefam_accounts(account_id) ON DELETE CASCADE,
    reaction_key    TEXT NOT NULL CHECK (char_length(reaction_key) BETWEEN 1 AND 32),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (message_id, account_id)
);

CREATE INDEX IF NOT EXISTS idx_telefam_reactions_conv ON telefam_message_reactions(conversation_id, message_id);

CREATE INDEX IF NOT EXISTS idx_telefam_messages_conv_seq
    ON telefam_messages(conversation_id, seq_id DESC);
CREATE INDEX IF NOT EXISTS idx_telefam_messages_expires
    ON telefam_messages(expires_at)
    WHERE expires_at IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_telefam_messages_recipient_status
    ON telefam_messages(recipient_id, status, seq_id DESC);

CREATE TABLE IF NOT EXISTS telefam_fcm_tokens (
    account_id          UUID NOT NULL REFERENCES telefam_accounts(account_id) ON DELETE CASCADE,
    device_fingerprint  CHAR(64) NOT NULL,
    encrypted_fcm_token BYTEA NOT NULL,
    token_hash          CHAR(64) NOT NULL,
    security_locked     BOOLEAN NOT NULL DEFAULT FALSE,
    lock_reason         TEXT NOT NULL DEFAULT '',
    locked_until        TIMESTAMPTZ,
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (account_id, device_fingerprint)
);

ALTER TABLE telefam_signal_identities ENABLE ROW LEVEL SECURITY;
ALTER TABLE telefam_signal_identities FORCE ROW LEVEL SECURITY;

ALTER TABLE telefam_signal_prekeys ENABLE ROW LEVEL SECURITY;
ALTER TABLE telefam_signal_prekeys FORCE ROW LEVEL SECURITY;

ALTER TABLE telefam_conversations ENABLE ROW LEVEL SECURITY;
ALTER TABLE telefam_conversations FORCE ROW LEVEL SECURITY;

ALTER TABLE telefam_conversation_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE telefam_conversation_settings FORCE ROW LEVEL SECURITY;

ALTER TABLE telefam_messages ENABLE ROW LEVEL SECURITY;
ALTER TABLE telefam_messages FORCE ROW LEVEL SECURITY;

ALTER TABLE telefam_message_reactions ENABLE ROW LEVEL SECURITY;
ALTER TABLE telefam_message_reactions FORCE ROW LEVEL SECURITY;

ALTER TABLE telefam_fcm_tokens ENABLE ROW LEVEL SECURITY;
ALTER TABLE telefam_fcm_tokens FORCE ROW LEVEL SECURITY;

CREATE POLICY signal_identities_owner_write ON telefam_signal_identities
    FOR ALL TO telefam_api_role
    USING (account_id::text = NULLIF(current_setting('app.current_account_id', true), ''))
    WITH CHECK (account_id::text = NULLIF(current_setting('app.current_account_id', true), ''));

CREATE POLICY signal_identities_auth_worker ON telefam_signal_identities
    FOR ALL TO telefam_auth_worker
    USING (TRUE)
    WITH CHECK (TRUE);

CREATE POLICY signal_prekeys_owner_write ON telefam_signal_prekeys
    FOR ALL TO telefam_api_role
    USING (account_id::text = NULLIF(current_setting('app.current_account_id', true), ''))
    WITH CHECK (account_id::text = NULLIF(current_setting('app.current_account_id', true), ''));

CREATE POLICY signal_prekeys_auth_worker ON telefam_signal_prekeys
    FOR ALL TO telefam_auth_worker
    USING (TRUE)
    WITH CHECK (TRUE);

CREATE POLICY conversations_participant_isolation ON telefam_conversations
    FOR ALL TO telefam_api_role
    USING (
        user_a::text = NULLIF(current_setting('app.current_account_id', true), '')
        OR user_b::text = NULLIF(current_setting('app.current_account_id', true), '')
    )
    WITH CHECK (
        user_a::text = NULLIF(current_setting('app.current_account_id', true), '')
        OR user_b::text = NULLIF(current_setting('app.current_account_id', true), '')
    );

CREATE POLICY conversations_auth_worker ON telefam_conversations
    FOR ALL TO telefam_auth_worker
    USING (TRUE)
    WITH CHECK (TRUE);

CREATE POLICY conv_settings_owner_isolation ON telefam_conversation_settings
    FOR ALL TO telefam_api_role
    USING (account_id::text = NULLIF(current_setting('app.current_account_id', true), ''))
    WITH CHECK (account_id::text = NULLIF(current_setting('app.current_account_id', true), ''));

CREATE POLICY conv_settings_auth_worker ON telefam_conversation_settings
    FOR ALL TO telefam_auth_worker
    USING (TRUE)
    WITH CHECK (TRUE);

CREATE POLICY messages_participant_isolation ON telefam_messages
    FOR ALL TO telefam_api_role
    USING (
        sender_id::text = NULLIF(current_setting('app.current_account_id', true), '')
        OR recipient_id::text = NULLIF(current_setting('app.current_account_id', true), '')
    )
    WITH CHECK (
        sender_id::text = NULLIF(current_setting('app.current_account_id', true), '')
    );

CREATE POLICY messages_auth_worker ON telefam_messages
    FOR ALL TO telefam_auth_worker
    USING (TRUE)
    WITH CHECK (TRUE);

CREATE POLICY reactions_participant_read ON telefam_message_reactions
    FOR SELECT TO telefam_api_role
    USING (
        EXISTS (
            SELECT 1 FROM telefam_conversations c
            WHERE c.conversation_id = telefam_message_reactions.conversation_id
              AND (
                  c.user_a::text = NULLIF(current_setting('app.current_account_id', true), '')
                  OR c.user_b::text = NULLIF(current_setting('app.current_account_id', true), '')
              )
        )
    );

CREATE POLICY reactions_owner_write ON telefam_message_reactions
    FOR ALL TO telefam_api_role
    USING (account_id::text = NULLIF(current_setting('app.current_account_id', true), ''))
    WITH CHECK (account_id::text = NULLIF(current_setting('app.current_account_id', true), ''));

CREATE POLICY reactions_auth_worker ON telefam_message_reactions
    FOR ALL TO telefam_auth_worker
    USING (TRUE)
    WITH CHECK (TRUE);

CREATE POLICY fcm_tokens_owner_isolation ON telefam_fcm_tokens
    FOR ALL TO telefam_api_role
    USING (
        account_id::text = NULLIF(current_setting('app.current_account_id', true), '')
        AND device_fingerprint = NULLIF(current_setting('app.current_device_fp', true), '')
    )
    WITH CHECK (
        account_id::text = NULLIF(current_setting('app.current_account_id', true), '')
        AND device_fingerprint = NULLIF(current_setting('app.current_device_fp', true), '')
    );

CREATE POLICY fcm_tokens_auth_worker ON telefam_fcm_tokens
    FOR ALL TO telefam_auth_worker
    USING (TRUE)
    WITH CHECK (TRUE);

REVOKE ALL ON ALL TABLES IN SCHEMA public FROM PUBLIC;
GRANT SELECT, INSERT, UPDATE, DELETE ON telefam_accounts, telefam_devices, telefam_sessions, telefam_profiles, telefam_media_uploads, telefam_profile_backgrounds, telefam_follows, telefam_contact_hashes, telefam_user_nicknames, telefam_user_blocks, telefam_user_reports, telefam_privacy_settings, telefam_chat_themes, telefam_signal_identities, telefam_signal_prekeys, telefam_conversations, telefam_conversation_settings, telefam_messages, telefam_message_reactions, telefam_fcm_tokens TO telefam_api_role;
GRANT SELECT, INSERT, UPDATE, DELETE ON telefam_accounts, telefam_devices, telefam_otp_challenges, telefam_sessions, telefam_rate_limits, telefam_profiles, telefam_media_uploads, telefam_profile_backgrounds, telefam_follows, telefam_contact_hashes, telefam_follow_risk_events, telefam_user_nicknames, telefam_user_blocks, telefam_user_reports, telefam_privacy_settings, telefam_chat_themes, telefam_signal_identities, telefam_signal_prekeys, telefam_conversations, telefam_conversation_settings, telefam_messages, telefam_message_reactions, telefam_fcm_tokens TO telefam_auth_worker;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO telefam_api_role, telefam_auth_worker;
