package uk.hideapp.hide.core

/**
 * The JNI of the engine, libhide_android.so (hide-android/src/lib.rs). Only the facade calls it.
 *
 * A failure of the engine comes as an [EngineFailure]; anything else is a bug and comes as a
 * RuntimeException.
 */
internal object Native {
    init {
        System.loadLibrary("hide_android")
    }

    /** Opens [file] as a cover image and returns its address, which [closeCover] frees. */
    @JvmStatic external fun openCover(file: ByteArray, decoder: SystemImageDecoder): Long

    /**
     * The original width and height, the width and height as written, and the open and the
     * addressed capacity of the cover image at [cover].
     */
    @JvmStatic external fun coverFacts(cover: Long): IntArray

    /** Frees the cover image at [cover], which is not used again. */
    @JvmStatic external fun closeCover(cover: Long)

    /**
     * Hides [text], in UTF-8, in the cover image at [cover] as an open message, and returns the PNG
     * that carries it, which the engine reopened and checked.
     */
    @JvmStatic external fun hide(cover: Long, text: ByteArray, decoder: SystemImageDecoder): ByteArray

    /**
     * Extracts the message hidden in [file] as the identity whose secret key is [secretKey], or as
     * none when it is null: the text, `open` or `addressed`, and the sender's code or null.
     */
    @JvmStatic external fun extract(file: ByteArray, decoder: SystemImageDecoder, secretKey: ByteArray?): Array<String?>

    /** The secret key of a new identity, which the engine made and does not keep. */
    @JvmStatic external fun newSecretKey(): ByteArray

    /** The code of the identity whose secret key is [secretKey]. */
    @JvmStatic external fun code(secretKey: ByteArray): String

    /** The link another person opens to save [code] as a contact. */
    @JvmStatic external fun link(code: String): String

    /** The QR code of [text] as a PNG, [scale] pixels per module, or null when it does not fit. */
    @JvmStatic external fun qrPng(text: String, scale: Int): ByteArray?
}

/** A failure of the engine, with the HIDE web's code for it, which [HideError.of] turns into one. */
internal class EngineFailure(val code: String) : Exception(code)

/** Calls the engine, and turns its failure into the [HideError] it is. */
internal inline fun <T> engine(call: () -> T): T =
    try {
        call()
    } catch (failure: EngineFailure) {
        throw HideError.of(failure.code)
    }
