package uk.hideapp.hide.core

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.io.IOException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The identity's secret key in [file], encrypted with an AES key of the Android Keystore that never
 * leaves this device (ADR-0003; KeychainIdentityStorage of HIDE para iPhone e iPad). The secp256k1
 * key cannot live in the Keystore itself, which does not know the curve.
 *
 * [file] belongs in the app's files that are never backed up nor transferred: a copy elsewhere
 * would be useless anyway, without the Keystore key that opens it.
 *
 * The file holds a version byte, the 12-byte nonce, then the key encrypted with AES-GCM.
 */
class KeystoreIdentityStorage(private val file: File) : IdentityStorage {
    override fun secretKey(): ByteArray? =
        synchronized(lock) {
            if (!file.exists()) return null
            val stored = AtomicFile(file).readFully()
            if (stored.size <= HEADER || stored[0] != VERSION) throw IOException("not an identity file")
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val nonce = GCMParameterSpec(TAG_BITS, stored, 1, NONCE_BYTES)
            cipher.init(Cipher.DECRYPT_MODE, checkNotNull(keystoreKey()) { "the Keystore key is gone" }, nonce)
            cipher.doFinal(stored, HEADER, stored.size - HEADER)
        }

    override fun keep(secretKey: ByteArray): ByteArray =
        synchronized(lock) {
            secretKey()?.let { return it }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, keystoreKey() ?: newKeystoreKey())
            val nonce = cipher.iv
            check(nonce.size == NONCE_BYTES) { "unexpected nonce" }
            val stored = byteArrayOf(VERSION) + nonce + cipher.doFinal(secretKey)
            file.parentFile?.mkdirs()
            val atomic = AtomicFile(file)
            val stream = atomic.startWrite()
            try {
                stream.write(stored)
                atomic.finishWrite(stream)
            } catch (failure: IOException) {
                atomic.failWrite(stream)
                throw failure
            }
            secretKey.copyOf()
        }

    internal companion object {
        /** The file's name in the app's files that are never backed up nor transferred. */
        const val FILE_NAME = "identidade-v1"

        /** The Keystore key's alias, as the iPhone names its Keychain item (service and account). */
        const val KEY_ALIAS = "uk.hideapp.hide.identidade.v1"

        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val VERSION: Byte = 1
        private const val NONCE_BYTES = 12
        private const val HEADER = 1 + NONCE_BYTES
        private const val TAG_BITS = 128

        /** One identity per device: every instance reads and writes under the same lock. */
        private val lock = Any()

        private fun keystoreKey(): SecretKey? {
            val keystore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            return keystore.getKey(KEY_ALIAS, null) as SecretKey?
        }

        private fun newKeystoreKey(): SecretKey {
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            generator.init(
                KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setKeySize(256)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
            return generator.generateKey()
        }
    }
}
