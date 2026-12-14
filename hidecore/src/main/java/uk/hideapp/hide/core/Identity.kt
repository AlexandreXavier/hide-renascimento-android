package uk.hideapp.hide.core

import android.content.Context
import java.io.File

/**
 * The identity of this device: what lets a person extract the messages addressed to them
 * (Identity of HIDE para iPhone e iPad). It is created on request, never replaced, and never leaves
 * the device (ADR-0003). The engine makes the key and the code; [storage] keeps the key.
 *
 * Every call may read or write the storage: make them off the main thread.
 */
class Identity(private val storage: IdentityStorage) {
    /**
     * The code of the identity on this device, or null when there is none yet.
     *
     * @throws HideError.IdentityUnavailable when the storage cannot be read, or keeps no valid key.
     */
    fun code(): String? = secretKey()?.let { engine { Native.code(it) } }

    /**
     * Creates the identity when there is none; one that exists is kept as it is. Returns its code.
     *
     * @throws HideError.IdentityUnavailable when the storage cannot keep the key.
     */
    fun create(): String {
        code()?.let { return it }
        val made = engine { Native.newSecretKey() }
        // The storage keeps the first key: if another was kept meanwhile, that one is the identity.
        val kept = unavailableOnFailure { storage.keep(made) }
        return engine { Native.code(kept) }
    }

    /** The secret key kept for this identity, or null when there is none. */
    internal fun secretKey(): ByteArray? = unavailableOnFailure { storage.secretKey() }

    companion object {
        /**
         * The identity of this device, kept by the Keystore in the app's files that are never
         * backed up nor transferred. Every instance is the same identity.
         */
        fun ofDevice(context: Context): Identity =
            Identity(KeystoreIdentityStorage(File(context.noBackupFilesDir, KeystoreIdentityStorage.FILE_NAME)))

        /**
         * The link another person opens to save [code] as a contact:
         * `https://app.hideapp.uk/#contacto=<code>`, as the HIDE web makes it. The code goes after the
         * `#`, so it is never sent to whoever serves the page.
         */
        fun link(code: String): String = Native.link(code)

        /**
         * Whether [url] is a contact link, as the HIDE web and the other HIDE make it: https,
         * `app.hideapp.uk`, and a fragment that starts with `contacto=`, whatever follows. A link
         * with a broken code is still one, so that the app opens and explains it.
         */
        fun isContactLink(url: String): Boolean = Native.isContactLink(url)
    }
}

/**
 * Where the secret key of the identity is kept (IdentityStorage of the engine). The first key kept
 * wins: once there is one, it is never replaced.
 */
interface IdentityStorage {
    /** The secret key kept here, or null when there is none. */
    fun secretKey(): ByteArray?

    /** Keeps [secretKey] unless one is already kept, and returns the one kept afterwards. */
    fun keep(secretKey: ByteArray): ByteArray
}

/** An identity kept only as long as this object lives: for the tests. */
class MemoryIdentityStorage(secretKey: ByteArray? = null) : IdentityStorage {
    private var kept: ByteArray? = secretKey?.copyOf()

    @Synchronized override fun secretKey(): ByteArray? = kept?.copyOf()

    @Synchronized
    override fun keep(secretKey: ByteArray): ByteArray {
        val kept = this.kept ?: secretKey.copyOf().also { this.kept = it }
        return kept.copyOf()
    }
}

/**
 * Calls the storage. Its failures, whatever their kind, are for whoever debugs them: the app only
 * says that the identity is unavailable, as the engine does.
 */
private inline fun <T> unavailableOnFailure(call: () -> T): T =
    try {
        call()
    } catch (failure: HideError) {
        throw failure
    } catch (_: Exception) {
        throw HideError.IdentityUnavailable()
    }
