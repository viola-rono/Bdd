package com.telefam.company.app.security

import com.telefam.company.app.data.local.ChatDao
import com.telefam.company.app.data.local.SignalStoreEntity
import com.telefam.company.app.data.remote.PublishSignalKeysRequestDto
import com.telefam.company.app.data.remote.SignalBundleResponseDto
import com.telefam.company.app.data.remote.SignalPreKeyItemDto
import com.telefam.company.app.data.remote.TelefamAuthApi
import com.telefam.company.app.engine.TelefamNativeBridge
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.whispersystems.libsignal.IdentityKey
import org.whispersystems.libsignal.IdentityKeyPair
import org.whispersystems.libsignal.InvalidKeyIdException
import org.whispersystems.libsignal.SessionBuilder
import org.whispersystems.libsignal.SessionCipher
import org.whispersystems.libsignal.SignalProtocolAddress
import org.whispersystems.libsignal.ecc.Curve
import org.whispersystems.libsignal.protocol.CiphertextMessage
import org.whispersystems.libsignal.protocol.PreKeySignalMessage
import org.whispersystems.libsignal.protocol.SignalMessage
import org.whispersystems.libsignal.state.IdentityKeyStore
import org.whispersystems.libsignal.state.PreKeyBundle
import org.whispersystems.libsignal.state.PreKeyRecord
import org.whispersystems.libsignal.state.SessionRecord
import org.whispersystems.libsignal.state.SignalProtocolStore
import org.whispersystems.libsignal.state.SignedPreKeyRecord
import org.whispersystems.libsignal.util.KeyHelper
import java.nio.ByteBuffer
import java.util.Base64

data class EncryptedEnvelope(
    val protocol: String,
    val ciphertextB64: String
)

/**
 * Signal Protocol (X3DH + Double Ratchet) end-to-end encryption manager.
 * All IdentityKeyPairs, PreKeys, SignedPreKeys, and SessionRecords are sealed
 * with Android Keystore AES-256-GCM inside Room's signal_store table.
 * Payloads are losslessly compressed using the C++20 TFZ1 codec before encryption.
 */
class TelefamSignalProtocolManager(
    private val chatDao: ChatDao,
    private val vault: TelefamEncryptedVault
) : SignalProtocolStore {

    private val cryptoMutex = Mutex()
    private val b64Encoder = Base64.getEncoder()
    private val b64Decoder = Base64.getDecoder()

    @Volatile
    private var publishedToServer = false

    private fun sealRecord(key: String, category: String, raw: ByteArray) {
        val sealed = vault.sealBytes("signal:$key", raw)
        runBlocking {
            chatDao.putSignalRecord(
                SignalStoreEntity(
                    storeKey = key,
                    category = category,
                    encryptedRecord = sealed,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        }
    }

    private fun openRecord(key: String): ByteArray? {
        val entity = runBlocking { chatDao.getSignalRecord(key) } ?: return null
        return vault.openBytes("signal:$key", entity.encryptedRecord)
    }

    private fun ensureLocalKeysCreated(): Triple<IdentityKeyPair, Int, SignedPreKeyRecord> {
        val idBytes = openRecord("local_identity_pair")
        val regBytes = openRecord("local_registration_id")
        val spkBytes = openRecord("signed_prekey:1")

        val identityPair = if (idBytes != null) {
            IdentityKeyPair(idBytes)
        } else {
            KeyHelper.generateIdentityKeyPair().also {
                sealRecord("local_identity_pair", "identity", it.serialize())
            }
        }

        val registrationId = if (regBytes != null && regBytes.size == 4) {
            ByteBuffer.wrap(regBytes).int
        } else {
            KeyHelper.generateRegistrationId(false).also {
                val buf = ByteBuffer.allocate(4).putInt(it).array()
                sealRecord("local_registration_id", "identity", buf)
            }
        }

        val signedPreKey = if (spkBytes != null) {
            SignedPreKeyRecord(spkBytes)
        } else {
            KeyHelper.generateSignedPreKey(identityPair, 1).also {
                sealRecord("signed_prekey:1", "signed_prekey", it.serialize())
            }
        }

        return Triple(identityPair, registrationId, signedPreKey)
    }

    suspend fun ensureKeysPublished(api: TelefamAuthApi, bearer: String) {
        cryptoMutex.withLock {
            val (identityPair, registrationId, signedPreKey) = ensureLocalKeysCreated()
            val preKeysExisting = chatDao.getSignalRecordsByCategory("prekey")
            var needPublish = !publishedToServer || preKeysExisting.isEmpty()

            if (!needPublish) {
                val countRes = runCatching { api.getSignalPreKeyCount(bearer) }.getOrNull()
                val remaining = countRes?.body()?.count ?: -1
                if (remaining in 0..14) {
                    needPublish = true
                } else if (remaining > 14) {
                    publishedToServer = true
                    return
                }
            }

            val nextStartId = (openRecord("next_prekey_id")?.let {
                if (it.size == 4) ByteBuffer.wrap(it).int else 1
            } ?: 1).coerceAtLeast(1)

            val newBatch = KeyHelper.generatePreKeys(nextStartId, 50)
            newBatch.forEach { rec ->
                sealRecord("prekey:${rec.id}", "prekey", rec.serialize())
            }
            sealRecord(
                "next_prekey_id",
                "meta",
                ByteBuffer.allocate(4).putInt(nextStartId + 50).array()
            )

            val dto = PublishSignalKeysRequestDto(
                deviceId = 1,
                registrationId = registrationId,
                identityKeyB64 = b64Encoder.encodeToString(identityPair.publicKey.serialize()),
                signedPreKeyId = signedPreKey.id,
                signedPreKeyB64 = b64Encoder.encodeToString(signedPreKey.keyPair.publicKey.serialize()),
                signedPreKeySigB64 = b64Encoder.encodeToString(signedPreKey.signature),
                oneTimePreKeys = newBatch.map { rec ->
                    SignalPreKeyItemDto(
                        preKeyId = rec.id,
                        publicKeyB64 = b64Encoder.encodeToString(rec.keyPair.publicKey.serialize())
                    )
                }
            )
            val res = runCatching { api.publishSignalKeys(bearer, dto) }.getOrNull()
            if (res != null && res.isSuccessful) {
                publishedToServer = true
            }
        }
    }

    suspend fun encryptMessage(
        peerUserId: String,
        plaintextBytes: ByteArray,
        api: TelefamAuthApi,
        bearer: String
    ): EncryptedEnvelope? = cryptoMutex.withLock {
        ensureLocalKeysCreated()
        val address = SignalProtocolAddress(peerUserId, 1)
        if (!containsSession(address)) {
            val res = runCatching { api.getSignalKeyBundle(bearer, peerUserId) }.getOrNull() ?: return@withLock null
            val bundleDto = res.body()
            if (!res.isSuccessful || bundleDto == null) return@withLock null
            val bundle = buildPreKeyBundle(bundleDto) ?: return@withLock null
            SessionBuilder(this, address).process(bundle)
        }

        val compressed = TelefamNativeBridge.compressPayload(plaintextBytes)
        val cipher = SessionCipher(this, address)
        val ciphertext = cipher.encrypt(compressed)
        TelefamNativeBridge.secureZeroBytes(compressed)

        val proto = if (ciphertext.type == CiphertextMessage.PREKEY_TYPE) {
            "signal_prekey"
        } else {
            "signal_whisper"
        }
        EncryptedEnvelope(
            protocol = proto,
            ciphertextB64 = b64Encoder.encodeToString(ciphertext.serialize())
        )
    }

    suspend fun decryptMessage(
        senderUserId: String,
        protocol: String,
        ciphertextB64: String
    ): ByteArray? = cryptoMutex.withLock {
        if (ciphertextB64.isBlank()) return@withLock null
        ensureLocalKeysCreated()
        val rawBytes = runCatching { b64Decoder.decode(ciphertextB64) }.getOrNull() ?: return@withLock null
        val address = SignalProtocolAddress(senderUserId, 1)
        val cipher = SessionCipher(this, address)

        val decrypted = runCatching {
            when (protocol) {
                "signal_prekey" -> cipher.decrypt(PreKeySignalMessage(rawBytes))
                "signal_whisper" -> cipher.decrypt(SignalMessage(rawBytes))
                else -> rawBytes
            }
        }.getOrNull() ?: return@withLock null

        val decompressed = TelefamNativeBridge.decompressPayload(decrypted)
        decompressed ?: decrypted
    }

    private fun buildPreKeyBundle(dto: SignalBundleResponseDto): PreKeyBundle? {
        return runCatching {
            val identityKey = IdentityKey(b64Decoder.decode(dto.identityKeyB64), 0)
            val signedPreKey = Curve.decodePoint(b64Decoder.decode(dto.signedPreKeyB64), 0)
            val signedPreKeySig = b64Decoder.decode(dto.signedPreKeySigB64)
            val oneTimePreKey = dto.oneTimePreKeyB64?.takeIf { it.isNotBlank() }?.let {
                Curve.decodePoint(b64Decoder.decode(it), 0)
            }
            val oneTimePreKeyId = dto.oneTimePreKeyId ?: 0
            PreKeyBundle(
                dto.registrationId,
                dto.deviceId.coerceAtLeast(1),
                oneTimePreKeyId,
                oneTimePreKey,
                dto.signedPreKeyId,
                signedPreKey,
                signedPreKeySig,
                identityKey
            )
        }.getOrNull()
    }

    // --- SignalProtocolStore implementation backed by AES-GCM sealed Room storage ---

    override fun getIdentityKeyPair(): IdentityKeyPair = ensureLocalKeysCreated().first

    override fun getLocalRegistrationId(): Int = ensureLocalKeysCreated().second

    override fun saveIdentity(address: SignalProtocolAddress, identityKey: IdentityKey): Boolean {
        val key = "peer_identity:${address.name}:${address.deviceId}"
        val existing = getIdentity(address)
        sealRecord(key, "peer_identity", identityKey.serialize())
        return existing != null && existing != identityKey
    }

    override fun isTrustedIdentity(
        address: SignalProtocolAddress,
        identityKey: IdentityKey,
        direction: IdentityKeyStore.Direction
    ): Boolean {
        val trusted = getIdentity(address) ?: return true
        return trusted == identityKey
    }

    override fun getIdentity(address: SignalProtocolAddress): IdentityKey? {
        val raw = openRecord("peer_identity:${address.name}:${address.deviceId}") ?: return null
        return runCatching { IdentityKey(raw, 0) }.getOrNull()
    }

    override fun loadPreKey(preKeyId: Int): PreKeyRecord {
        val raw = openRecord("prekey:$preKeyId") ?: throw InvalidKeyIdException("Missing prekey $preKeyId")
        return PreKeyRecord(raw)
    }

    override fun storePreKey(preKeyId: Int, record: PreKeyRecord) {
        sealRecord("prekey:$preKeyId", "prekey", record.serialize())
    }

    override fun containsPreKey(preKeyId: Int): Boolean = openRecord("prekey:$preKeyId") != null

    override fun removePreKey(preKeyId: Int) {
        runBlocking { chatDao.deleteSignalRecord("prekey:$preKeyId") }
    }

    override fun loadSignedPreKey(signedPreKeyId: Int): SignedPreKeyRecord {
        val raw = openRecord("signed_prekey:$signedPreKeyId")
            ?: throw InvalidKeyIdException("Missing signed prekey $signedPreKeyId")
        return SignedPreKeyRecord(raw)
    }

    override fun loadSignedPreKeys(): List<SignedPreKeyRecord> {
        val records = runBlocking { chatDao.getSignalRecordsByCategory("signed_prekey") }
        return records.mapNotNull { entity ->
            vault.openBytes("signal:${entity.storeKey}", entity.encryptedRecord)?.let {
                runCatching { SignedPreKeyRecord(it) }.getOrNull()
            }
        }
    }

    override fun storeSignedPreKey(signedPreKeyId: Int, record: SignedPreKeyRecord) {
        sealRecord("signed_prekey:$signedPreKeyId", "signed_prekey", record.serialize())
    }

    override fun containsSignedPreKey(signedPreKeyId: Int): Boolean =
        openRecord("signed_prekey:$signedPreKeyId") != null

    override fun removeSignedPreKey(signedPreKeyId: Int) {
        runBlocking { chatDao.deleteSignalRecord("signed_prekey:$signedPreKeyId") }
    }

    override fun loadSession(address: SignalProtocolAddress): SessionRecord {
        val raw = openRecord("session:${address.name}:${address.deviceId}") ?: return SessionRecord()
        return runCatching { SessionRecord(raw) }.getOrElse { SessionRecord() }
    }

    override fun getSubDeviceSessions(name: String): List<Int> {
        val records = runBlocking { chatDao.getSignalRecordsByCategory("session") }
        val prefix = "session:$name:"
        return records.mapNotNull { entity ->
            if (entity.storeKey.startsWith(prefix)) {
                entity.storeKey.removePrefix(prefix).toIntOrNull()
            } else {
                null
            }
        }
    }

    override fun storeSession(address: SignalProtocolAddress, record: SessionRecord) {
        sealRecord("session:${address.name}:${address.deviceId}", "session", record.serialize())
    }

    override fun containsSession(address: SignalProtocolAddress): Boolean =
        openRecord("session:${address.name}:${address.deviceId}") != null

    override fun deleteSession(address: SignalProtocolAddress) {
        runBlocking { chatDao.deleteSignalRecord("session:${address.name}:${address.deviceId}") }
    }

    override fun deleteAllSessions(name: String) {
        val devices = getSubDeviceSessions(name)
        runBlocking {
            devices.forEach { devId ->
                chatDao.deleteSignalRecord("session:$name:$devId")
            }
        }
    }
}
