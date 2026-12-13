package uk.hideapp.hide.core

/** What Extrair gives back ([Hide.extract]). */
data class ExtractedMessage(
    val text: String,
    val kind: Kind,
    /** The code of whoever addressed the message; null for an open one, which names nobody. */
    val senderCode: String?,
) {
    /** Whether anyone with the image extracts the message, or only its recipient. */
    enum class Kind {
        /** A mensagem aberta: anyone with the image extracts it. */
        Open,

        /** A mensagem destinada: only its recipient extracts it. */
        Addressed,
    }

    /** The length of the text in UTF-8, the unit the capacity is counted in. */
    val textBytes
        get() = text.toByteArray(Charsets.UTF_8).size
}
