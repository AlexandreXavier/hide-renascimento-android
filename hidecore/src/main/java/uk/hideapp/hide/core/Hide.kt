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
}
