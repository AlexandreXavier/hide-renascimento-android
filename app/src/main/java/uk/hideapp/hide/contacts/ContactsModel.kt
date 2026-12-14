package uk.hideapp.hide.contacts

import android.app.Application
import java.util.concurrent.ConcurrentHashMap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.hideapp.hide.core.Contact
import uk.hideapp.hide.core.Contacts
import uk.hideapp.hide.core.HideError

/**
 * The contacts of this device as the screens show them (ContactsModel of HIDE para iPhone e iPad).
 * Every change is kept at once and the list read again, so what is seen is what is kept. One for the
 * whole activity, so every tab sees the same contacts.
 *
 * The changes are made off the main thread; each says why it was refused by throwing the
 * [HideError] it was.
 */
class ContactsModel(application: Application) : AndroidViewModel(application) {
    private val contacts = Contacts.ofDevice(application)

    /** The code each contact had before it was replaced, while the app runs: old code to new. */
    private val newCodes = ConcurrentHashMap<String, String>()

    private val _all = MutableStateFlow<List<Contact>?>(null)

    /** Every contact, by name; null until the file has been read. */
    val all: StateFlow<List<Contact>?> = _all.asStateFlow()

    private val _failure = MutableStateFlow<HideError?>(null)

    /** Why the contacts could not be read at all, until they can. */
    val failure: StateFlow<HideError?> = _failure.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) { reload() }
    }

    /** The name the code in [text] is already saved under, if it is. */
    suspend fun nameOfContact(text: String): String? =
        withContext(Dispatchers.IO) {
            try {
                contacts.contactWithCode(text)?.name
            } catch (_: HideError) {
                null
            }
        }

    /** Refuses a code that [add] would refuse, before a name is asked for. */
    suspend fun checkNewCode(text: String) {
        withContext(Dispatchers.IO) { contacts.checkNewCode(text) }
    }

    suspend fun add(text: String, name: String): Contact = change { contacts.add(text, name) }

    suspend fun rename(contact: Contact, name: String): Contact = change { contacts.rename(contact, name) }

    suspend fun replaceCode(contact: Contact, text: String): Contact =
        change {
            contacts.replaceCode(contact, text).also { replaced ->
                newCodes.remove(replaced.code)
                newCodes[contact.code] = replaced.code
            }
        }

    suspend fun setVerified(contact: Contact, verified: Boolean): Contact =
        change { contacts.setVerified(contact, verified) }

    suspend fun remove(contact: Contact) {
        change { contacts.remove(contact) }
    }

    /** Null when this device has no identity, or it cannot be read. */
    suspend fun verificationNumber(contact: Contact): String? =
        withContext(Dispatchers.IO) {
            try {
                contacts.verificationNumber(contact)
            } catch (_: HideError) {
                null
            }
        }

    /**
     * [contact] as it is in [all]: renamed, verified or given another code since it was read, or null
     * once it is removed. What Ocultar's recipient follows.
     */
    fun current(contact: Contact, all: List<Contact>): Contact? {
        var code = contact.code
        val seen = mutableSetOf(code)
        while (true) {
            val next = newCodes[code] ?: break
            if (!seen.add(next)) break
            code = next
        }
        return all.firstOrNull { it.code == code }
    }

    /** Makes [change], then reads the list again, whether it was made or refused. */
    private suspend fun <T> change(change: () -> T): T =
        withContext(Dispatchers.IO) {
            try {
                change()
            } finally {
                reload()
            }
        }

    private fun reload() {
        try {
            _all.value = contacts.all()
            _failure.value = null
        } catch (error: HideError) {
            if (_all.value == null) _all.value = emptyList()
            _failure.value = error
        }
    }
}
