package uk.hideapp.hide.core

/** A cover image with a message hidden in it ([Hide.hide]), checked before it was handed over. */
class HiddenImage(
    /** The file to share: a PNG, the only form in which every pixel stays as written. */
    val png: ByteArray,
    /** Its width and height, those of the cover it was written in. */
    val size: Size,
    /** How many bytes of UTF-8 the message it carries has. */
    val textBytes: Int,
)
