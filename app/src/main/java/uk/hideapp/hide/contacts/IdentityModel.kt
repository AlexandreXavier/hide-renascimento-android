package uk.hideapp.hide.contacts

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import uk.hideapp.hide.core.HideError
import uk.hideapp.hide.core.Identity

/**
 * The identity of this device as the app shows it (IdentityModel of HIDE para iPhone e iPad): there
 * or not, and the code to share when it is. One for the whole activity, so every tab sees the same
 * identity.
 */
class IdentityModel(application: Application) : AndroidViewModel(application) {
    private val identity = Identity.ofDevice(application)

    /** What is known of the identity. */
    sealed interface State {
        /** It is being read, which takes the Keystore a moment. */
        data object Reading : State

        /** This device has none yet. */
        data object None : State

        /** This device's identity, with its [code] and the [link] that shares it. */
        data class Ready(val code: String, val link: String) : State
    }

    private val _state = MutableStateFlow<State>(State.Reading)
    val state: StateFlow<State> = _state.asStateFlow()

    /** Why the identity could not be read or created, until it can. */
    private val _failure = MutableStateFlow<HideError?>(null)
    val failure: StateFlow<HideError?> = _failure.asStateFlow()

    /** One read or creation at a time: a creation never runs before the first read has ended. */
    private val turn = Mutex()

    init {
        run { identity.code() }
    }

    /** Creates the identity of this device, or shows the one that already exists. */
    fun create() {
        run { identity.create() }
    }

    private fun run(call: () -> String?) {
        viewModelScope.launch(Dispatchers.IO) {
            turn.withLock {
                try {
                    val code = call()
                    _state.value = if (code == null) State.None else State.Ready(code, Identity.link(code))
                    _failure.value = null
                } catch (error: HideError) {
                    if (_state.value == State.Reading) _state.value = State.None
                    _failure.value = error
                }
            }
        }
    }
}
