package uk.hideapp.hide.core

import android.content.Context
import android.util.AtomicFile
import java.io.File

/** Another person's identity, saved under a name, to whom messages can be destined. */
data class Contact(
    /** The code this person shared. */
    val code: String,
    val name: String,
    /** Whether the two people compared their verification number and it matched. */
    val isVerified: Boolean,
)

/**
 * The contacts of this device (Contacts of HIDE para iPhone e iPad): other people's codes saved
 * under a name, kept by [storage] as one JSON document in the format of the HIDE web. The engine
 * reads and changes the document; [identity] tells it whose device this is. Every change is kept
 * at once.
 *
 * Every call reads the storage, and may read the identity: make them off the main thread.
 */
class Contacts(private val storage: ContactsStorage, private val identity: Identity) {
    /** Every contact, by name, with accents and capitals not counting. */
    fun all(): List<Contact> =
        synchronized(lock) { engine { Native.contacts(load()) }.toList().chunked(3).map(::contact) }

    /**
     * The contact saved for the code in [text], if there is one. [text] is a code, a link or anything
     * containing a code.
     *
     * @throws HideError.InvalidCode when there is no code in [text].
     */
    fun contactWithCode(text: String): Contact? =
        synchronized(lock) { engine { Native.contactWithCode(load(), text) }?.let { contact(it.toList()) } }

    /**
     * Refuses the code in [text] as [add] would, before a name is asked for.
     *
     * @throws HideError.InvalidCode, [HideError.DuplicateContact] or [HideError.OwnCode].
     */
    fun checkNewCode(text: String) {
        synchronized(lock) { engine { Native.changeContacts(load(), identity.secretKey(), "check", text, null) } }
    }

    /**
     * Saves the code in [text] under [name], with its runs of spaces made one, none at the ends, and
     * cut to [MAX_NAME_LENGTH] characters.
     *
     * @throws HideError.InvalidCode, [HideError.DuplicateContact], [HideError.OwnCode] or
     *   [HideError.NameRequired].
     */
    fun add(text: String, name: String): Contact = change("add", text, name) { checkNotNull(contactWithCode(text)) }

    /** @throws HideError.NameRequired when [name] has nothing but spaces. */
    fun rename(contact: Contact, name: String): Contact = change("rename", contact.code, name) { same(contact) }

    /**
     * For a contact who created a new identity: the same name, the code in [text], and not verified
     * any more.
     *
     * @throws HideError.SameCode when it is the code already saved, or what [add] throws for it.
     */
    fun replaceCode(contact: Contact, text: String): Contact =
        change("replace", contact.code, text) { checkNotNull(contactWithCode(text)) }

    fun setVerified(contact: Contact, verified: Boolean): Contact =
        change(if (verified) "verify" else "unverify", contact.code, null) { same(contact) }

    fun remove(contact: Contact) {
        change("remove", contact.code, null) {}
    }

    /**
     * The 30 digits two people compare, in person or on a call, to know that the codes they
     * exchanged are the true ones. It is the same on both devices. Null when this device has no
     * identity.
     */
    fun verificationNumber(contact: Contact): String? =
        synchronized(lock) {
            val secretKey = identity.secretKey() ?: return null
            engine { Native.verificationNumber(load(), secretKey, contact.code) }
        }

    /** Makes [change] to the document, keeps it, and returns the contact [changed] finds in it. */
    private fun <T> change(change: String, code: String, text: String?, changed: () -> T): T =
        synchronized(lock) {
            val document = engine { Native.changeContacts(load(), identity.secretKey(), change, code, text) }
            storageUnavailableOnFailure { storage.save(document) }
            changed()
        }

    /** The contact saved with the code of [contact], as it is now. */
    private fun same(contact: Contact): Contact = checkNotNull(contactWithCode(contact.code))

    private fun load(): ByteArray? = storageUnavailableOnFailure { storage.load() }

    companion object {
        /** The longest name a contact has, in characters. */
        const val MAX_NAME_LENGTH = 60

        /** Whether [text] holds a code: a code alone, a contact link, or any text with one in it. */
        fun containsCode(text: String): Boolean = Native.containsCode(text)

        /**
         * The contacts of this device, in `contactos.json` among the app's files: a direct transfer
         * from phone to phone takes them, a backup to the cloud never does (ADR-0003).
         */
        fun ofDevice(context: Context): Contacts =
            Contacts(FileContactsStorage(File(context.filesDir, FileContactsStorage.FILE_NAME)), Identity.ofDevice(context))

        /** One change at a time to the contacts of this process, whichever object makes it. */
        private val lock = Any()
    }
}

/** A contact from its three strings, as the engine gives them. */
private fun contact(fields: List<String>): Contact =
    Contact(code = fields[0], name = fields[1], isVerified = fields[2] == "true")

/** Where the contacts are kept, as one document (ContactsStorage of the engine). */
interface ContactsStorage {
    /** The document kept, or null when there is none yet. */
    fun load(): ByteArray?

    /** Keeps [document] in place of the one kept. */
    fun save(document: ByteArray)
}

/** The contacts in [file], replaced whole on each change, so that a write cut short loses nothing. */
class FileContactsStorage(private val file: File) : ContactsStorage {
    override fun load(): ByteArray? = if (file.exists()) AtomicFile(file).readFully() else null

    override fun save(document: ByteArray) {
        file.parentFile?.mkdirs()
        val atomic = AtomicFile(file)
        val stream = atomic.startWrite()
        try {
            stream.write(document)
            atomic.finishWrite(stream)
        } catch (failure: Exception) {
            atomic.failWrite(stream)
            throw failure
        }
    }

    companion object {
        /** The name of the HIDE para iPhone e iPad's file, `contactos.json`. */
        const val FILE_NAME = "contactos.json"
    }
}

/** Contacts kept only as long as this object lives: for the tests. */
class MemoryContactsStorage(document: ByteArray? = null) : ContactsStorage {
    private var kept: ByteArray? = document?.copyOf()

    @Synchronized override fun load(): ByteArray? = kept?.copyOf()

    @Synchronized
    override fun save(document: ByteArray) {
        kept = document.copyOf()
    }
}

/**
 * Calls the storage. Its failures, whatever their kind, are for whoever debugs them: the app only
 * says that the contacts are unavailable, as the engine does.
 */
private inline fun <T> storageUnavailableOnFailure(call: () -> T): T =
    try {
        call()
    } catch (failure: HideError) {
        throw failure
    } catch (_: Exception) {
        throw HideError.StorageUnavailable()
    }
