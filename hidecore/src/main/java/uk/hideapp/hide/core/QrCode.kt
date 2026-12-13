package uk.hideapp.hide.core

/**
 * The QR of «O meu código», drawn by the engine rather than by a library of the system, as the other
 * HIDE draw it: the iPhone's correction level (M), dark on white, with the white border readers
 * expect.
 */
object QrCode {
    /**
     * The QR code of [text] as a PNG, [scale] pixels per module, or null when the text does not fit
     * in a QR code or [scale] is not positive. Scale it up without smoothing, so the modules stay
     * sharp.
     */
    fun png(text: String, scale: Int = 1): ByteArray? = Native.qrPng(text, scale)
}
