package uk.hideapp.hide.core

/**
 * The engine of HIDE, the hide-core of HIDE para Mac, Windows e Linux (ADR-0001). The app talks only
 * to this facade, which mirrors the HideCore of HIDE para iPhone e iPad: `Hide`, [CoverImage],
 * [HideError].
 *
 * Every call is blocking and some are slow: make them off the main thread.
 */
object Hide {
    private val decoder = SystemImageDecoder()

    /**
     * Opens [file] as a cover image: any format the system opens, reduced so that its longest side is
     * at most 1280 px. The file itself is never changed. Close the cover image when it is no longer
     * needed.
     *
     * @throws HideError when the file is not an image the engine can hide a message in.
     */
    fun cover(file: ByteArray): CoverImage {
        val address = engine { Native.openCover(file, decoder) }
        val facts =
            try {
                Native.coverFacts(address)
            } catch (failure: Throwable) {
                Native.closeCover(address)
                throw failure
            }
        return CoverImage(address, facts)
    }

    /**
     * The largest file opened as a cover image: a larger one is [HideError.ImageTooLarge] without
     * being opened, so whoever reads the file needs to read no more than one byte past it.
     */
    const val COVER_FILE_LIMIT = 64 * 1024 * 1024

    /**
     * Hides [text] in [cover] as an open message, which anyone with the image extracts.
     *
     * The image returned was reopened and gave the same text back; one that does not is never
     * returned, and the error is [HideError.VerificationFailed]. The cover is not changed, and can
     * carry another message.
     *
     * @throws HideError when the text is empty or does not fit.
     */
    fun hide(text: String, cover: CoverImage): HiddenImage {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val png = cover.withAddress { address -> engine { Native.hide(address, bytes, decoder) } }
        return HiddenImage(png = png, size = cover.size, textBytes = bytes.size)
    }

    /**
     * Hides [text] in [cover] as a message addressed to [recipient]: only they extract it, and they
     * see it came from [sender]. The first addressed message creates that identity.
     *
     * Not even the sender extracts the result again, so the check before it is returned is that the
     * image gives back, byte for byte, the envelope that was sealed; when it does not, the error is
     * [HideError.VerificationFailed]. The cover is not changed.
     *
     * @throws HideError when the text is empty or does not fit, or the identity cannot be read or
     *   created.
     */
    fun hide(text: String, cover: CoverImage, recipient: Contact, sender: Identity): HiddenImage {
        val bytes = text.toByteArray(Charsets.UTF_8)
        // An empty or too long text is refused before an identity is created for it.
        if (bytes.isEmpty()) throw HideError.EmptyMessage()
        if (bytes.size > cover.addressedCapacity) throw HideError.CapacityExceeded()
        if (sender.code() == null) sender.create()
        val secretKey = sender.secretKey() ?: throw HideError.IdentityUnavailable()
        val png =
            cover.withAddress { address ->
                engine { Native.hideFor(address, bytes, recipient.code, secretKey, decoder) }
            }
        return HiddenImage(png = png, size = cover.size, textBytes = bytes.size)
    }

    /**
     * The most bytes Extrair reads: a larger file is [HideError.ImageTooLarge] without being opened,
     * so whoever reads the file needs to read no more than one byte past it.
     */
    const val EXTRACT_FILE_LIMIT = 20 * 1024 * 1024

    /**
     * Extracts the message hidden in [file], a PNG or a JPEG read as it is, without any conversion:
     * a converted copy no longer carries the message. Every text returned passed its integrity
     * check.
     *
     * Until this device has an identity, an addressed message is [HideError.NotForYou].
     *
     * @throws HideError when there is no message to give.
     */
    fun extract(file: ByteArray): ExtractedMessage = extract(file, secretKey = null)

    /**
     * Extracts as [identity]: an addressed message opens only as the identity it was addressed to,
     * and with any other, or with none yet, it is [HideError.NotForYou]. Nothing is created.
     *
     * @throws HideError when there is no message to give, or the identity cannot be read.
     */
    fun extract(file: ByteArray, identity: Identity): ExtractedMessage = extract(file, identity.secretKey())

    /** Extracts as the identity whose secret key is [secretKey], or as none when it is null. */
    internal fun extract(file: ByteArray, secretKey: ByteArray?): ExtractedMessage {
        val (text, kind, sender) = engine { Native.extract(file, decoder, secretKey) }
        return ExtractedMessage(
            text = checkNotNull(text),
            kind = if (kind == "addressed") ExtractedMessage.Kind.Addressed else ExtractedMessage.Kind.Open,
            senderCode = sender,
        )
    }
}
