package uk.hideapp.hide.core

import java.util.concurrent.atomic.AtomicLong

/** The size of an image, in pixels. */
data class Size(val width: Int, val height: Int)

/**
 * An image opened to carry a message ([Hide.cover]), already at the size it will be written at.
 * Opening it is the slow part; what fits in it is then known at once, while the person writes.
 *
 * It holds the engine's copy of the image until [close].
 */
class CoverImage internal constructor(address: Long, facts: IntArray) : AutoCloseable {
    private val address = AtomicLong(address)

    /** The size of the image as it was chosen, as it is seen. */
    val originalSize = Size(facts[0], facts[1])

    /** The size it is written at: the longest side is never above 1280 px. */
    val size = Size(facts[2], facts[3])

    /** How many bytes of UTF-8 an open message can have in this image. */
    val openCapacity = facts[4]

    /**
     * How many bytes of UTF-8 an addressed message can have: fewer, because its envelope and the
     * padding that hides its length take part of the space.
     */
    val addressedCapacity = facts[5]

    /** Whether the image was made smaller to be written. */
    val isReduced
        get() = size != originalSize

    /** Frees the engine's copy of the image. Closing it again does nothing. */
    override fun close() {
        val open = address.getAndSet(0)
        if (open != 0L) Native.closeCover(open)
    }
}
