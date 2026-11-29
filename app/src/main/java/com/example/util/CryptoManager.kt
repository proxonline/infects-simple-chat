package com.example.util

import android.content.Context
import android.util.Base64
import com.example.data.model.EncryptedKeyBackup
import org.json.JSONObject
import java.math.BigInteger
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPrivateKeySpec
import java.security.spec.ECPublicKeySpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class UserIdentityKeys(
    val privateKey: PrivateKey,
    val publicKey: PublicKey,
    val publicKeyJson: String,
    val fingerprint: String,
)

object CryptoManager {
    private const val PREFS_NAME = "simple_chat_e2ee_keys"
    private const val CURVE_NAME = "secp256r1"
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_LEN = 12
    private val secureRandom = SecureRandom()

    private fun prefsKeyPriv(uid: String) = "priv_pkcs8_$uid"
    private fun prefsKeyPub(uid: String) = "pub_x509_$uid"

    fun getOrCreateUserKeys(context: Context, uid: String): UserIdentityKeys {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val privB64 = prefs.getString(prefsKeyPriv(uid), null)
        val pubB64 = prefs.getString(prefsKeyPub(uid), null)
        if (!privB64.isNullOrBlank() && !pubB64.isNullOrBlank()) {
            try {
                val kf = KeyFactory.getInstance("EC")
                val priv = kf.generatePrivate(PKCS8EncodedKeySpec(Base64.decode(privB64, Base64.NO_WRAP)))
                val pub = kf.generatePublic(X509EncodedKeySpec(Base64.decode(pubB64, Base64.NO_WRAP)))
                val pubJson = exportPublicKeyJwkJson(pub as ECPublicKey)
                return UserIdentityKeys(
                    privateKey = priv,
                    publicKey = pub,
                    publicKeyJson = pubJson,
                    fingerprint = computeFingerprint(pubJson),
                )
            } catch (_: Exception) {
                // Regenerate cleanly if stored key material is corrupt
            }
        }

        val kpg = KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec(CURVE_NAME), secureRandom)
        }
        val kp: KeyPair = kpg.generateKeyPair()
        prefs.edit()
            .putString(prefsKeyPriv(uid), Base64.encodeToString(kp.private.encoded, Base64.NO_WRAP))
            .putString(prefsKeyPub(uid), Base64.encodeToString(kp.public.encoded, Base64.NO_WRAP))
            .apply()

        val pubJson = exportPublicKeyJwkJson(kp.public as ECPublicKey)
        return UserIdentityKeys(
            privateKey = kp.private,
            publicKey = kp.public,
            publicKeyJson = pubJson,
            fingerprint = computeFingerprint(pubJson),
        )
    }

    private fun bigIntTo32Bytes(value: BigInteger): ByteArray {
        val raw = value.toByteArray()
        return when {
            raw.size == 32 -> raw
            raw.size > 32 -> raw.copyOfRange(raw.size - 32, raw.size)
            else -> ByteArray(32 - raw.size) + raw
        }
    }

    fun exportPublicKeyJwkJson(pub: ECPublicKey): String {
        val xBytes = bigIntTo32Bytes(pub.w.affineX)
        val yBytes = bigIntTo32Bytes(pub.w.affineY)
        val x = Base64.encodeToString(xBytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        val y = Base64.encodeToString(yBytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        return JSONObject().apply {
            put("kty", "EC")
            put("crv", "P-256")
            put("x", x)
            put("y", y)
        }.toString()
    }

    private fun ecParameterSpec(): ECParameterSpec {
        val params = AlgorithmParameters.getInstance("EC")
        params.init(ECGenParameterSpec(CURVE_NAME))
        return params.getParameterSpec(ECParameterSpec::class.java)
    }

    fun importPublicKeyFromJson(json: String): PublicKey? {
        return try {
            val trimmed = json.trim()
            if (trimmed.startsWith("{")) {
                val obj = JSONObject(trimmed)
                val xStr = obj.getString("x")
                val yStr = obj.getString("y")
                val xBytes = Base64.decode(xStr, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
                val yBytes = Base64.decode(yStr, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
                val point = ECPoint(BigInteger(1, xBytes), BigInteger(1, yBytes))
                val spec = ECPublicKeySpec(point, ecParameterSpec())
                KeyFactory.getInstance("EC").generatePublic(spec)
            } else {
                KeyFactory.getInstance("EC").generatePublic(
                    X509EncodedKeySpec(Base64.decode(trimmed, Base64.NO_WRAP))
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    fun computeFingerprint(publicKeyJson: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(publicKeyJson.toByteArray(Charsets.UTF_8))
        return digest.take(16).joinToString(" ") { b -> "%02X".format(b) }
    }

    fun derivePairwiseSharedKey(privateKey: PrivateKey, peerPublicKeyJson: String): SecretKey? {
        val peerPub = importPublicKeyFromJson(peerPublicKeyJson) ?: return null
        return try {
            val agreement = KeyAgreement.getInstance("ECDH")
            agreement.init(privateKey)
            agreement.doPhase(peerPub, true)
            val sharedSecret = agreement.generateSecret()
            // Match P-256 raw 32-byte key derivation
            val normalized = if (sharedSecret.size >= 32) {
                sharedSecret.copyOfRange(0, 32)
            } else {
                MessageDigest.getInstance("SHA-256").digest(sharedSecret)
            }
            SecretKeySpec(normalized, "AES")
        } catch (_: Exception) {
            null
        }
    }

    fun generateGroupAesKey(): SecretKey {
        val kg = KeyGenerator.getInstance("AES")
        kg.init(256, secureRandom)
        return kg.generateKey()
    }

    fun aesKeyToBytes(key: SecretKey): ByteArray = key.encoded

    fun bytesToAesKey(bytes: ByteArray): SecretKey = SecretKeySpec(bytes, "AES")

    fun encryptText(plainText: String, aesKey: SecretKey): Pair<String, String> {
        val iv = ByteArray(GCM_IV_LEN).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, aesKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(encrypted, Base64.NO_WRAP) to
            Base64.encodeToString(iv, Base64.NO_WRAP)
    }

    fun decryptText(cipherTextB64: String, ivB64: String, aesKey: SecretKey): String? {
        return try {
            val cipherBytes = Base64.decode(cipherTextB64, Base64.NO_WRAP)
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, aesKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun wrapGroupKey(groupKey: SecretKey, sharedKey: SecretKey): Pair<String, String> {
        val iv = ByteArray(GCM_IV_LEN).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, sharedKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        val wrapped = cipher.doFinal(groupKey.encoded)
        return Base64.encodeToString(wrapped, Base64.NO_WRAP) to
            Base64.encodeToString(iv, Base64.NO_WRAP)
    }

    fun unwrapGroupKey(wrappedB64: String, ivB64: String, sharedKey: SecretKey): SecretKey? {
        return try {
            val wrapped = Base64.decode(wrappedB64, Base64.NO_WRAP)
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, sharedKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            SecretKeySpec(cipher.doFinal(wrapped), "AES")
        } catch (_: Exception) {
            null
        }
    }

    private fun derivePassphraseKey(passphrase: String, salt: ByteArray): SecretKey {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, 100_000, 256)
        val secret = factory.generateSecret(spec)
        return SecretKeySpec(secret.encoded, "AES")
    }

    fun createKeyBackup(keys: UserIdentityKeys, passphrase: String): EncryptedKeyBackup {
        val salt = ByteArray(16).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(GCM_IV_LEN).also { secureRandom.nextBytes(it) }
        val wrapKey = derivePassphraseKey(passphrase, salt)
        val payload = JSONObject().apply {
            put("priv", Base64.encodeToString(keys.privateKey.encoded, Base64.NO_WRAP))
            put("pub", Base64.encodeToString(keys.publicKey.encoded, Base64.NO_WRAP))
        }.toString()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, wrapKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        val encrypted = cipher.doFinal(payload.toByteArray(Charsets.UTF_8))
        return EncryptedKeyBackup(
            salt = Base64.encodeToString(salt, Base64.NO_WRAP),
            iv = Base64.encodeToString(iv, Base64.NO_WRAP),
            wrappedKey = Base64.encodeToString(encrypted, Base64.NO_WRAP),
        )
    }

    fun restoreKeyBackup(
        context: Context,
        uid: String,
        backup: EncryptedKeyBackup,
        passphrase: String,
    ): UserIdentityKeys? {
        return try {
            val salt = Base64.decode(backup.salt, Base64.NO_WRAP)
            val iv = Base64.decode(backup.iv, Base64.NO_WRAP)
            val wrapped = Base64.decode(backup.wrappedKey, Base64.NO_WRAP)
            val wrapKey = derivePassphraseKey(passphrase, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, wrapKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            val json = JSONObject(String(cipher.doFinal(wrapped), Charsets.UTF_8))
            val privB64 = json.getString("priv")
            val pubB64 = json.getString("pub")
            val kf = KeyFactory.getInstance("EC")
            val priv = kf.generatePrivate(PKCS8EncodedKeySpec(Base64.decode(privB64, Base64.NO_WRAP))) as ECPrivateKey
            val pub = kf.generatePublic(X509EncodedKeySpec(Base64.decode(pubB64, Base64.NO_WRAP))) as ECPublicKey

            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putString(prefsKeyPriv(uid), privB64)
                .putString(prefsKeyPub(uid), pubB64)
                .apply()

            val pubJson = exportPublicKeyJwkJson(pub)
            UserIdentityKeys(priv, pub, pubJson, computeFingerprint(pubJson))
        } catch (_: Exception) {
            null
        }
    }
}
