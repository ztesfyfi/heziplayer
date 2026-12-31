package app.hezi.player.data.iptv

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.IOException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import android.util.Base64

/** Encryption boundary for sensitive playlist and EPG payloads stored in Room. */
interface IptvContentCipher {
    fun encrypt(plainText: String, associatedData: String): String
    fun decrypt(cipherText: String, associatedData: String): String
}

class AndroidKeystoreIptvContentCipher : IptvContentCipher {
    override fun encrypt(plainText: String, associatedData: String): String {
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            cipher.updateAAD(associatedData.toByteArray(Charsets.UTF_8))
            val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            return PREFIX + Base64.encodeToString(cipher.iv + encrypted, Base64.NO_WRAP)
        } catch (error: Exception) {
            throw IOException("无法安全加密 IPTV 本地数据", error)
        }
    }

    override fun decrypt(cipherText: String, associatedData: String): String {
        try {
            require(cipherText.startsWith(PREFIX)) { "不支持的 IPTV 加密数据版本" }
            val payload = Base64.decode(cipherText.removePrefix(PREFIX), Base64.NO_WRAP)
            require(payload.size > IV_BYTES) { "IPTV 加密数据不完整" }
            val iv = payload.copyOfRange(0, IV_BYTES)
            val encrypted = payload.copyOfRange(IV_BYTES, payload.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getExistingKey(), GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(associatedData.toByteArray(Charsets.UTF_8))
            return String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (error: Exception) {
            // Never replace unreadable ciphertext with an empty value or a newly generated key.
            throw IOException("无法解密 IPTV 本地数据；密钥可能不可用，原始数据已保留", error)
        }
    }

    private fun getExistingKey(): SecretKey {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return (store.getKey(KEY_ALIAS, null) as? SecretKey)
            ?: throw IllegalStateException("IPTV 加密密钥不存在")
    }

    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).run {
            init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setRandomizedEncryptionRequired(true)
                    .build()
            )
            generateKey()
        }
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "hezi_iptv_content_aes_gcm_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val PREFIX = "enc:v1:"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
