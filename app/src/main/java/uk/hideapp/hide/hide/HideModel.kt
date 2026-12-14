package uk.hideapp.hide.hide

import android.app.Application
import androidx.annotation.StringRes
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.hideapp.hide.R
import uk.hideapp.hide.core.Contact
import uk.hideapp.hide.core.CoverImage
import uk.hideapp.hide.core.Hide
import uk.hideapp.hide.core.HiddenImage
import uk.hideapp.hide.core.HideError
import uk.hideapp.hide.core.Identity
import uk.hideapp.hide.explanation

/** A cover image with a message hidden in it, as a file ready to leave the app. */
class HiddenResult(
    val image: HiddenImage,
    /** The PNG on disk, under a name that says nothing about what it carries. */
    val file: File,
)

/** Why Ocultar cannot go ahead yet. */
sealed interface Blocker {
    data object NoCover : Blocker

    data object CoverTooSmall : Blocker

    data object EmptyMessage : Blocker

    data class TooLong(val by: Int) : Blocker
}

/**
 * Why a message of [textBytes] bytes of UTF-8 cannot be hidden in a cover with room for
 * [capacity] bytes, or null when it can. A null [capacity] is no cover.
 */
fun blocker(capacity: Int?, textBytes: Int): Blocker? =
    when {
        capacity == null -> Blocker.NoCover
        capacity == 0 -> Blocker.CoverTooSmall
        textBytes == 0 -> Blocker.EmptyMessage
        textBytes > capacity -> Blocker.TooLong(by = textBytes - capacity)
        else -> null
    }

/**
 * Ocultar for one screen (HideModel of HIDE para iPhone e iPad): a cover image, who the message is
 * for, the message, and the image that carries it.
 *
 * Only the main thread calls it. The engine's work runs off it, and what it opens is taken or
 * closed under [lock], so that no cover image is left open once it is replaced.
 */
class HideModel(application: Application) : AndroidViewModel(application) {
    sealed interface Cover {
        data object None : Cover

        data object Opening : Cover

        class Ready(val image: CoverImage, val preview: ImageBitmap?) : Cover

        class Failed(@param:StringRes val explanation: Int) : Cover
    }

    /** The message, as the person writes it. */
    val text = TextFieldState()

    private val _recipient = MutableStateFlow<Contact?>(null)

    /** Who alone can extract the message; null for anyone, an open message. */
    val recipient: StateFlow<Contact?> = _recipient.asStateFlow()

    /** The identity a destined message is sent from, created by the first one. */
    private val identity = Identity.ofDevice(application)

    private val _cover = MutableStateFlow<Cover>(Cover.None)
    val cover: StateFlow<Cover> = _cover.asStateFlow()

    private val _isHiding = MutableStateFlow(false)
    val isHiding: StateFlow<Boolean> = _isHiding.asStateFlow()

    private val _failure = MutableStateFlow<HideError?>(null)
    val failure: StateFlow<HideError?> = _failure.asStateFlow()

    private val _result = MutableStateFlow<HiddenResult?>(null)

    /** Set once the image written has been reopened and gave the message back. */
    val result: StateFlow<HiddenResult?> = _result.asStateFlow()

    private val _resultDelivered = MutableStateFlow(false)

    /**
     * Whether the result has left the app, saved to the gallery or given to a destination of the
     * share sheet. From then on the message is done with, and leaving its screen starts a new one.
     */
    val resultDelivered: StateFlow<Boolean> = _resultDelivered.asStateFlow()

    private val hiddenResults = Channel<HiddenResult>(Channel.CONFLATED)

    /** Each image as it is hidden, for the screen to show it. */
    val hidden: Flow<HiddenResult> = hiddenResults.receiveAsFlow()

    private val lock = Any()

    /**
     * Counts the covers put in place, so that one still opening when another is chosen is dropped,
     * and a message hidden in a cover since replaced is not shown. Read and written under [lock].
     */
    private var choice = 0
    private var cleared = false

    private val folder = File(application.cacheDir, "ocultadas")

    init {
        // What an earlier run of the app left behind.
        viewModelScope.launch(Dispatchers.IO) { folder.deleteRecursively() }
        viewModelScope.launch { ShareChosenReceiver.destinations.collect { delivered() } }
    }

    /**
     * What fits in the cover, in bytes of UTF-8, for a message to [recipient]: less for a destined
     * message than for an open one. Null with no cover.
     */
    fun capacity(cover: Cover, recipient: Contact?): Int? =
        (cover as? Cover.Ready)?.image?.let { if (recipient == null) it.openCapacity else it.addressedCapacity }

    /** Makes the message for [recipient] alone, or for anyone when it is null. */
    fun chooseRecipient(recipient: Contact?) {
        _recipient.value = recipient
    }

    /**
     * Follows the recipient through [current], which gives a contact as it is now: renamed or given
     * another code, it stays the recipient; removed, the message is for anyone again.
     */
    fun followRecipient(current: (Contact) -> Contact?) {
        _recipient.value = _recipient.value?.let(current)
    }

    /** Opens the image [load] gives as the cover. A newer choice replaces one still opening. */
    fun chooseCover(load: suspend () -> ByteArray) {
        val ticket = replaceCover(Cover.Opening)
        _failure.value = null
        viewModelScope.launch(Dispatchers.Default) {
            val opened = opened(load)
            // No suspension from here on: what was opened is either taken or closed.
            synchronized(lock) {
                if (ticket == choice && !cleared) {
                    _cover.value = opened
                } else {
                    (opened as? Cover.Ready)?.image?.close()
                }
            }
        }
    }

    /** Hides the message in the cover, and hands the result over by [hidden]. */
    fun hide() {
        val ready = _cover.value as? Cover.Ready ?: return
        val recipient = _recipient.value
        if (_isHiding.value || blocker(capacity(ready, recipient), textBytes(text.text)) != null) return
        val ticket = synchronized(lock) { choice }
        val message = text.text.toString()
        _isHiding.value = true
        _failure.value = null
        viewModelScope.launch {
            val outcome =
                withContext(Dispatchers.Default) {
                    try {
                        Result.success(hiddenResult(message, ready.image, recipient))
                    } catch (error: HideError) {
                        Result.failure(error)
                    } catch (_: IllegalStateException) {
                        // The cover was closed because another was chosen meanwhile.
                        Result.failure(HideError.InvalidImage())
                    }
                }
            _isHiding.value = false
            if (ticket != synchronized(lock) { choice }) return@launch
            outcome
                .onSuccess { hidden ->
                    _resultDelivered.value = false
                    _result.value = hidden
                    hiddenResults.trySend(hidden)
                }.onFailure { _failure.value = it as HideError }
        }
    }

    /** The result was saved to the gallery or given to a destination of the share sheet. */
    fun delivered() {
        if (_result.value != null) _resultDelivered.value = true
    }

    /**
     * The result's screen was left. Once the image has left the app, Ocultar starts again from
     * nothing, as when the app opens; before that, the cover and the message are kept to be changed.
     */
    fun resultClosed() {
        if (_result.value == null) return
        if (_resultDelivered.value) startOver() else _result.value = null
    }

    /** No cover, no message, anyone as the recipient, and no copy of the last image left on the device. */
    fun startOver() {
        replaceCover(Cover.None)
        text.clearText()
        _recipient.value = null
        _failure.value = null
        _result.value = null
        _resultDelivered.value = false
        viewModelScope.launch(Dispatchers.IO) { folder.deleteRecursively() }
    }

    override fun onCleared() {
        synchronized(lock) {
            cleared = true
            closeLater(_cover.value)
        }
    }

    /** Puts [cover] in place of the one there, which is closed, and returns the new choice's number. */
    private fun replaceCover(cover: Cover): Int =
        synchronized(lock) {
            closeLater(_cover.value)
            _cover.value = cover
            ++choice
        }

    /**
     * Closes the image of [cover], off the main thread: closing waits for the engine, which may
     * still be hiding a message in it.
     */
    private fun closeLater(cover: Cover) {
        val image = (cover as? Cover.Ready)?.image ?: return
        Dispatchers.Default.dispatch(EmptyCoroutineContext) { image.close() }
    }

    private suspend fun opened(load: suspend () -> ByteArray): Cover {
        val file =
            try {
                load()
            } catch (_: IOException) {
                return Cover.Failed(HideError.InvalidImage().explanation)
            } catch (_: SecurityException) {
                return Cover.Failed(HideError.InvalidImage().explanation)
            }
        return try {
            Cover.Ready(Hide.cover(file), preview(file))
        } catch (error: HideError) {
            // A HEIC that this Android does not open says so, rather than that the file is damaged.
            if (error is HideError.InvalidImage && isHeif(file)) {
                Cover.Failed(R.string.error_heic_unsupported)
            } else {
                Cover.Failed(error.explanation)
            }
        }
    }

    private fun hiddenResult(message: String, cover: CoverImage, recipient: Contact?): HiddenResult {
        val image = if (recipient == null) Hide.hide(message, cover) else Hide.hide(message, cover, recipient, identity)
        return HiddenResult(image, written(image.png))
    }

    /**
     * Writes the image where the share sheet and the gallery pick it up, replacing what earlier
     * results left there, under the name the app gives it in its language: «imagem.png»,
     * «image.png», «imagen.png».
     */
    private fun written(png: ByteArray): File {
        folder.deleteRecursively()
        val name = getApplication<Application>().getString(R.string.image_file_name)
        val file = File(File(folder, UUID.randomUUID().toString()), "$name.png")
        try {
            checkNotNull(file.parentFile).mkdirs()
            file.writeBytes(png)
        } catch (_: IOException) {
            throw HideError.VerificationFailed()
        }
        return file
    }
}

/** The length of [text] in UTF-8, the unit the capacity is counted in. */
fun textBytes(text: CharSequence): Int = text.toString().toByteArray(Charsets.UTF_8).size
