package uk.hideapp.hide.core

/**
 * The QR of «O meu código», drawn by the engine rather than by a library of the system, as the other
 * HIDE draw it: the iPhone's correction level (M), dark on white, with the white border readers
 * expect. The engine also reads it back, in what the camera sees.
 */
object QrCode {
    /**
     * The QR code of [text] as a PNG, [scale] pixels per module, or null when the text does not fit
     * in a QR code or [scale] is not positive. Scale it up without smoothing, so the modules stay
     * sharp.
     */
    fun png(text: String, scale: Int = 1): ByteArray? = Native.qrPng(text, scale)

    /**
     * The text of the QR code with a code in a camera frame: a link from an app or the HIDE web, or
     * a code alone, as a pasted text holds one. [luma] is the frame's brightness, one byte a pixel,
     * [width] × [height] from the top row: the Y plane of a YUV frame, without its row padding. A
     * frame may show more than one QR; the one with a code is read.
     *
     * @throws HideError.QrWithoutCode when the QR read holds no code.
     * @throws HideError.NoQrCode when no QR is read.
     */
    fun codeInFrame(luma: ByteArray, width: Int, height: Int): String =
        engine { Native.codeInFrame(luma, width, height) }
}
