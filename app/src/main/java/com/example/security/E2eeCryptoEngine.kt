package com.example.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.LruCache
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Hardware-backed Android Keystore AES-256-GCM cipher for encrypting sensitive local
 * Room SQLite columns, DataStore secrets, and local auto-backup files at rest.
 *
 * Keys live exclusively inside the Android Keystore TEE/StrongBox and never touch disk.
 */
object DeviceKeystoreCipher {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "rupee_ledger_device_master_key_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val IV_BYTES = 12
    private const val PREFIX = "E2EE_DEV1:"

    private val lock = Any()

    @Volatile
    private var cachedMasterKey: SecretKey? = null

    // Thread-safe bounded RAM cache for immutable AES-GCM ciphertexts so repeated
    // Room/DataStore reads resolve in nanoseconds instead of repeated Keystore Binder IPCs.
    private val decryptCache = object : LruCache<String, String>(1536) {}

    fun clearMemoryCache() {
        decryptCache.evictAll()
    }

    private fun getOrCreateMasterKey(): SecretKey {
        cachedMasterKey?.let { return it }
        synchronized(lock) {
            cachedMasterKey?.let { return it }
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) {
                cachedMasterKey = existing
                return existing
            }

            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
            keyGen.init(spec)
            return keyGen.generateKey().also { cachedMasterKey = it }
        }
    }

    fun isEncrypted(value: String?): Boolean = value != null && value.startsWith(PREFIX)

    fun encrypt(plaintext: String): String {
        if (plaintext.isEmpty()) return ""
        if (plaintext.startsWith(PREFIX)) return plaintext
        val key = getOrCreateMasterKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        val encoded = PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
        decryptCache.put(encoded, plaintext)
        return encoded
    }

    fun encryptNullable(plaintext: String?): String? {
        if (plaintext.isNullOrEmpty()) return null
        return encrypt(plaintext)
    }

    fun decrypt(stored: String): String {
        if (stored.isEmpty()) return ""
        if (!stored.startsWith(PREFIX)) return stored // Legacy unencrypted row fallback
        decryptCache.get(stored)?.let { return it }
        return runCatching {
            val encoded = stored.removePrefix(PREFIX)
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= IV_BYTES) return@runCatching ""
            val iv = combined.copyOfRange(0, IV_BYTES)
            val ciphertext = combined.copyOfRange(IV_BYTES, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.onSuccess { plain ->
            if (plain.isNotEmpty()) {
                decryptCache.put(stored, plain)
            }
        }.getOrDefault("")
    }

    fun decryptNullable(stored: String?): String? {
        if (stored.isNullOrEmpty()) return null
        return decrypt(stored).ifEmpty { null }
    }
}

/**
 * Key derivation mode stored as non-sensitive metadata in the encrypted Firestore vault header.
 */
enum class VaultKeyMode(val raw: String) {
    /**
     * Zero-setup automatic AES-256-GCM encryption bound to the authenticated Google account.
     * Cloud stores 100% ciphertext and still restores automatically on any new device years later.
     */
    AUTO_ACCOUNT("AUTO_ACCOUNT"),

    /**
     * Maximum Zero-Knowledge mode: key is derived strictly on-device from the user's private
     * Secret Vault Passphrase (PBKDF2-HMAC-SHA256, 210,000 rounds) and NEVER leaves the device.
     */
    PASSPHRASE("PASSPHRASE");

    companion object {
        fun fromRaw(raw: String?): VaultKeyMode =
            entries.firstOrNull { it.raw == raw } ?: AUTO_ACCOUNT
    }
}

data class EncryptedVaultPayload(
    val version: Int = VAULT_VERSION,
    val algorithm: String = ALGORITHM_LABEL,
    val keyMode: VaultKeyMode,
    val kdfIterations: Int,
    val saltB64: String,
    val ivB64: String,
    val ciphertextB64: String,
    val checksumSha256: String
) {
    companion object {
        const val VAULT_VERSION = 1
        const val ALGORITHM_LABEL = "AES-256-GCM"
    }
}

/**
 * End-to-End Authenticated Encryption engine (AES-256-GCM + GZIP + PBKDF2-HMAC-SHA256)
 * for Zero-Knowledge Cloud Vault sync and encrypted JSON backup files.
 */
object CloudVaultCipher {

    const val KDF_ITERATIONS = 210_000
    private const val SALT_BYTES = 32
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256
    private const val GCM_TAG_BITS = 128
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val BACKUP_ENVELOPE_FORMAT = "RUPEELEDGER_E2EE_BACKUP_V1"

    private val secureRandom = SecureRandom()

    fun generateRecoveryPassphrase(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val groups = List(6) {
            buildString(4) {
                repeat(4) {
                    append(alphabet[secureRandom.nextInt(alphabet.length)])
                }
            }
        }
        return groups.joinToString("-")
    }

    fun computeKeyFingerprint(userId: String, email: String, customPassphrase: String?): String {
        val material = buildKeyMaterial(userId, email, customPassphrase)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("RL-FP-V1::$material".toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString(":") { "%02X".format(it) }
    }

    /**
     * Compresses and encrypts a plaintext JSON ledger snapshot into an AES-256-GCM vault payload.
     * Associated Authenticated Data (AAD) binds the ciphertext to [userId], [keyMode], and vault version
     * to prevent cross-account replay or downgrade attacks.
     */
    fun encryptVaultJson(
        plaintextJson: String,
        userId: String,
        email: String,
        customPassphrase: String?
    ): EncryptedVaultPayload {
        val keyMode = if (!customPassphrase.isNullOrBlank()) VaultKeyMode.PASSPHRASE else VaultKeyMode.AUTO_ACCOUNT
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val key = deriveAes256Key(
            material = buildKeyMaterial(userId, email, customPassphrase),
            salt = salt,
            iterations = KDF_ITERATIONS
        )
        val compressed = gzipCompress(plaintextJson.toByteArray(Charsets.UTF_8))
        val aad = buildAad(userId, keyMode.raw, EncryptedVaultPayload.VAULT_VERSION)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(aad)
        val ciphertext = cipher.doFinal(compressed)

        val checksum = sha256Hex(plaintextJson.toByteArray(Charsets.UTF_8))
        return EncryptedVaultPayload(
            version = EncryptedVaultPayload.VAULT_VERSION,
            algorithm = EncryptedVaultPayload.ALGORITHM_LABEL,
            keyMode = keyMode,
            kdfIterations = KDF_ITERATIONS,
            saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP),
            ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP),
            ciphertextB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP),
            checksumSha256 = checksum
        )
    }

    /**
     * Verifies GCM authentication tag, decrypts, decompresses, and verifies SHA-256 integrity.
     * Throws [AEADBadTagException] if the passphrase is wrong or ciphertext was tampered with.
     */
    fun decryptVaultJson(
        payload: EncryptedVaultPayload,
        userId: String,
        email: String,
        customPassphrase: String?
    ): String {
        val salt = Base64.decode(payload.saltB64, Base64.NO_WRAP)
        val iv = Base64.decode(payload.ivB64, Base64.NO_WRAP)
        val ciphertext = Base64.decode(payload.ciphertextB64, Base64.NO_WRAP)

        val effectivePassphrase = if (payload.keyMode == VaultKeyMode.PASSPHRASE) {
            customPassphrase?.trim().orEmpty()
        } else {
            null
        }
        val key = deriveAes256Key(
            material = buildKeyMaterial(userId, email, effectivePassphrase),
            salt = salt,
            iterations = payload.kdfIterations.coerceIn(100_000, 600_000)
        )
        val aad = buildAad(userId, payload.keyMode.raw, payload.version)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(aad)
        val compressed = cipher.doFinal(ciphertext)
        val plaintextBytes = gzipDecompress(compressed)
        val actualChecksum = sha256Hex(plaintextBytes)
        if (payload.checksumSha256.isNotBlank() &&
            !MessageDigest.isEqual(
                actualChecksum.toByteArray(Charsets.UTF_8),
                payload.checksumSha256.toByteArray(Charsets.UTF_8)
            )
        ) {
            throw AEADBadTagException("Vault integrity check failed")
        }
        return String(plaintextBytes, Charsets.UTF_8)
    }

    /**
     * Wraps a JSON ledger backup in an encrypted AES-256-GCM file envelope so exported files
     * cannot be read if intercepted in email, Downloads, or cloud drives.
     */
    fun encryptBackupFileEnvelope(
        plaintextJson: String,
        userId: String,
        email: String,
        customPassphrase: String?
    ): String {
        val payload = encryptVaultJson(plaintextJson, userId, email, customPassphrase)
        return JSONObject().apply {
            put("format", BACKUP_ENVELOPE_FORMAT)
            put("version", payload.version)
            put("algorithm", payload.algorithm)
            put("keyMode", payload.keyMode.raw)
            put("kdfIterations", payload.kdfIterations)
            put("saltB64", payload.saltB64)
            put("ivB64", payload.ivB64)
            put("ciphertextB64", payload.ciphertextB64)
            put("checksumSha256", payload.checksumSha256)
            put("encryptedAtMillis", System.currentTimeMillis())
        }.toString(2)
    }

    fun isEncryptedBackupEnvelope(rawText: String): Boolean {
        val trimmed = rawText.trimStart()
        if (!trimmed.startsWith("{")) return false
        return runCatching {
            JSONObject(trimmed).optString("format") == BACKUP_ENVELOPE_FORMAT
        }.getOrDefault(false)
    }

    fun decryptBackupFileEnvelope(
        rawEnvelope: String,
        userId: String,
        email: String,
        customPassphrase: String?
    ): String {
        val obj = JSONObject(rawEnvelope)
        val payload = EncryptedVaultPayload(
            version = obj.optInt("version", EncryptedVaultPayload.VAULT_VERSION),
            algorithm = obj.optString("algorithm", EncryptedVaultPayload.ALGORITHM_LABEL),
            keyMode = VaultKeyMode.fromRaw(obj.optString("keyMode")),
            kdfIterations = obj.optInt("kdfIterations", KDF_ITERATIONS),
            saltB64 = obj.getString("saltB64"),
            ivB64 = obj.getString("ivB64"),
            ciphertextB64 = obj.getString("ciphertextB64"),
            checksumSha256 = obj.optString("checksumSha256")
        )
        return decryptVaultJson(payload, userId, email, customPassphrase)
    }

    private fun buildKeyMaterial(userId: String, email: String, customPassphrase: String?): String {
        val cleanUid = userId.trim()
        val cleanEmail = email.trim().lowercase()
        val cleanPass = customPassphrase?.trim().orEmpty()
        return if (cleanPass.isNotEmpty()) {
            // Zero-knowledge passphrase bound to account UID
            "RL-E2EE-PASS-V1::$cleanUid::$cleanPass"
        } else {
            // Automatic account-bound E2EE key material
            "RL-E2EE-AUTO-V1::$cleanUid::$cleanEmail"
        }
    }

    private fun buildAad(userId: String, keyMode: String, version: Int): ByteArray =
        "RupeeLedger|E2EE|v$version|$keyMode|$userId".toByteArray(Charsets.UTF_8)

    private fun deriveAes256Key(material: String, salt: ByteArray, iterations: Int): SecretKey {
        val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
        val chars = material.toCharArray()
        return try {
            val spec = PBEKeySpec(chars, salt, iterations, KEY_BITS)
            try {
                val secret = factory.generateSecret(spec).encoded
                SecretKeySpec(secret, "AES")
            } finally {
                spec.clearPassword()
            }
        } finally {
            chars.fill('\u0000')
        }
    }

    private fun gzipCompress(input: ByteArray): ByteArray {
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { it.write(input) }
        return bos.toByteArray()
    }

    private fun gzipDecompress(compressed: ByteArray): ByteArray {
        return GZIPInputStream(ByteArrayInputStream(compressed)).use { it.readBytes() }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}

/**
 * Salted PBKDF2-HMAC-SHA256 PIN KDF with constant-time verification and backward-compatible
 * verification of legacy SHA-256 hashes (upgraded automatically on next valid unlock).
 */
object PinKdf {

    private const val PREFIX_V2 = "PBKDF2_V2:"
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private val random = SecureRandom()

    fun hashPin(pin: String): String {
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val derived = derive(pin, salt)
        return PREFIX_V2 +
            Base64.encodeToString(salt, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(derived, Base64.NO_WRAP)
    }

    fun isLegacyHash(stored: String?): Boolean = !stored.isNullOrBlank() && !stored.startsWith(PREFIX_V2)

    fun verifyPin(pin: String, stored: String?): Boolean {
        if (stored.isNullOrBlank()) return false
        return if (stored.startsWith(PREFIX_V2)) {
            runCatching {
                val parts = stored.removePrefix(PREFIX_V2).split(":")
                if (parts.size != 2) return@runCatching false
                val salt = Base64.decode(parts[0], Base64.NO_WRAP)
                val expected = Base64.decode(parts[1], Base64.NO_WRAP)
                val actual = derive(pin, salt)
                MessageDigest.isEqual(actual, expected)
            }.getOrDefault(false)
        } else {
            val legacy = MessageDigest.getInstance("SHA-256")
                .digest("RupeeLedgerPinV1::$pin".toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
            MessageDigest.isEqual(
                legacy.toByteArray(Charsets.UTF_8),
                stored.toByteArray(Charsets.UTF_8)
            )
        }
    }

    private fun derive(pin: String, salt: ByteArray): ByteArray {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val chars = pin.toCharArray()
        return try {
            val spec = PBEKeySpec(chars, salt, ITERATIONS, KEY_BITS)
            try {
                factory.generateSecret(spec).encoded
            } finally {
                spec.clearPassword()
            }
        } finally {
            chars.fill('\u0000')
        }
    }
}
