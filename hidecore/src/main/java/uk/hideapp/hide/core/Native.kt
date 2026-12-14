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
     * Hides [text], UTF-8, in the cover image at [cover] as a message addressed to the code
     * [recipient], from the identity whose secret key is [secretKey], and returns the PNG.
     */
    @JvmStatic external fun hideFor(
        cover: Long,
        text: ByteArray,
        recipient: String,
        secretKey: ByteArray,
        decoder: SystemImageDecoder,
    ): ByteArray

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

    /** Whether [url] is a contact link, even one whose code is broken. */
    @JvmStatic external fun isContactLink(url: String): Boolean

    /** The QR code of [text] as a PNG, [scale] pixels per module, or null when it does not fit. */
    @JvmStatic external fun qrPng(text: String, scale: Int): ByteArray?

    /**
     * The text of the QR code with a code in a camera frame, [luma] its brightness, [width] ×
     * [height] bytes from the top row. Fails with QR_WITHOUT_CODE or NO_QR_CODE.
     */
    @JvmStatic external fun codeInFrame(luma: ByteArray, width: Int, height: Int): String

    /**
     * Every contact in [document], or none when it is null, in the order of the list: three strings
     * each, its code, its name, and `true` or `false` for whether it is verified.
     */
    @JvmStatic external fun contacts(document: ByteArray?): Array<String>

    /** The three strings of the contact in [document] saved for the code in [text], or null. */
    @JvmStatic external fun contactWithCode(document: ByteArray?, text: String): Array<String>?

    /** Whether [text] holds a code: alone, in a contact link, or in any text. */
    @JvmStatic external fun containsCode(text: String): Boolean

    /**
     * Makes [change] to the contacts in [document] for the identity whose secret key is
     * [secretKey], and returns the document as it left it: `check`, `add`, `rename`, `replace`,
     * `verify`, `unverify` or `remove`, as hide-android/src/lib.rs describes them.
     */
    @JvmStatic
    external fun changeContacts(
        document: ByteArray?,
        secretKey: ByteArray?,
        change: String,
        code: String,
        text: String?,
    ): ByteArray

    /** The verification number of this identity and the contact with [code] in [document]. */
    @JvmStatic external fun verificationNumber(document: ByteArray?, secretKey: ByteArray, code: String): String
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
