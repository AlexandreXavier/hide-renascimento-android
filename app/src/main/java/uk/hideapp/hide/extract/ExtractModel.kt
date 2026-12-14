package uk.hideapp.hide.extract

import android.app.Application
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.hideapp.hide.core.ExtractedMessage
import uk.hideapp.hide.core.Hide
import uk.hideapp.hide.core.HideError
import uk.hideapp.hide.core.Identity
import uk.hideapp.hide.hide.preview

/**
 * Extrair for one screen (ExtractModel of HIDE para iPhone e iPad): an image goes in and the
 * message, or the reason there is none, comes out. Nothing is asked in between: a destined message
 * opens with the identity of this device, when it has one.
 */
class ExtractModel(application: Application) : AndroidViewModel(application) {
    private val identity = Identity.ofDevice(application)

    sealed interface Outcome {
        data object Waiting : Outcome

        data object Extracting : Outcome

        data class Message(val message: ExtractedMessage) : Outcome

        data class Failed(val error: HideError) : Outcome
    }

    private val state = MutableStateFlow<Outcome>(Outcome.Waiting)
    val outcome: StateFlow<Outcome> = state.asStateFlow()

    private val shown = MutableStateFlow<ImageBitmap?>(null)

    /** A small copy of the image chosen, which a screen wide enough shows next to its choice. */
    val preview: StateFlow<ImageBitmap?> = shown.asStateFlow()

    private var current: Job? = null

    /** Extracts from the file [load] reads. A newer choice replaces one still in progress. */
    fun extract(load: suspend () -> ByteArray) {
        current?.cancel()
        state.value = Outcome.Extracting
        shown.value = null
        current =
            viewModelScope.launch {
                // Cancelled meanwhile, withContext throws instead of returning, so an older choice
                // never shows over a newer one.
                val file = withContext(Dispatchers.Default) { read(load) }
                state.value = file?.let { withContext(Dispatchers.Default) { extracted(it) } } ?: Outcome.Failed(HideError.InvalidImage())
                // After the outcome, which never waits for it.
                if (file != null) shown.value = withContext(Dispatchers.Default) { preview(file) }
            }
    }

    /** The file [load] reads; null when the image never reached us: unreadable, or nothing chosen. */
    private suspend fun read(load: suspend () -> ByteArray): ByteArray? =
        try {
            load()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }

    private fun extracted(file: ByteArray): Outcome {
        return try {
            Outcome.Message(Hide.extract(file, identity))
        } catch (error: HideError) {
            Outcome.Failed(error)
        }
    }
}
