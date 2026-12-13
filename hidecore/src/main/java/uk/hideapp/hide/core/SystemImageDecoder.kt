package uk.hideapp.hide.core

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.exifinterface.media.ExifInterface
import java.io.InputStream
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.roundToInt

/** An image the system decoded: 8-bit RGBA in sRGB, alpha not premultiplied, rows from the top. */
internal class DecodedImage(
    @JvmField val width: Int,
    @JvmField val height: Int,
    @JvmField val rgba: ByteArray,
)

/**
 * The system's image decoder (ADR-0005), which the engine calls back for every image its own PNG
 * reader does not open: JPEG, HEIC where the system opens it, and the rarer PNGs. ImageDecoder from
 * Android 9, BitmapFactory before. Either way the image comes in sRGB, upright by its EXIF
 * orientation, with its alpha not premultiplied as HIDE para iPhone e iPad unpremultiplies it.
 *
 * The engine lends the file as a direct ByteBuffer, which is only read, and only during the call.
 * Nothing here throws: an image the system cannot open is `-1` or `null`, which the engine reports.
 */
internal class SystemImageDecoder(
    /** Whether to use ImageDecoder where the system has it; tests turn it off to try BitmapFactory. */
    private val platform: Boolean = true,
) {
    /** The size as seen, the width in the high 32 bits and the height in the low ones; or -1. */
    fun size(file: ByteBuffer): Long {
        val size =
            opening {
                if (platform && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    Platform.size(file)
                } else {
                    Legacy.size(file)
                }
            } ?: return -1
        return (size.width.toLong() shl 32) or size.height.toLong()
    }

    /**
     * The image as it is seen. With a [longestSide] above 0, an image whose longest side is larger
     * comes back with that longest side.
     */
    fun decode(file: ByteBuffer, longestSide: Int): DecodedImage? =
        opening {
            if (platform && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                Platform.decode(file, longestSide)
            } else {
                Legacy.decode(file, longestSide)
            }
        }

    private inline fun <T> opening(open: () -> T?): T? =
        try {
            open()
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
}

/** ImageDecoder, which turns the image upright by itself. */
@RequiresApi(Build.VERSION_CODES.P)
private object Platform {
    /** Thrown to stop at the header, once the size is known. */
    private class HeaderRead : RuntimeException() {
        override fun fillInStackTrace() = this
    }

    fun size(file: ByteBuffer): Size? {
        var size: Size? = null
        try {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { _, info, _ ->
                size = Size(info.size.width, info.size.height)
                throw HeaderRead()
            }
        } catch (_: HeaderRead) {
        }
        return size
    }

    fun decode(file: ByteBuffer, longestSide: Int): DecodedImage {
        val bitmap =
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
                reduced(info.size.width, info.size.height, longestSide)?.let { decoder.setTargetSize(it.width, it.height) }
            }
        return pixels(bitmap)
    }

    /** The size with [longestSide] as its longest side, when the image is larger than that. */
    private fun reduced(width: Int, height: Int, longestSide: Int): Size? {
        val longest = max(width, height)
        if (longestSide <= 0 || longest <= longestSide) return null
        val scale = longestSide.toDouble() / longest
        return Size(max(1, (width * scale).roundToInt()), max(1, (height * scale).roundToInt()))
    }
}

/** BitmapFactory, before Android 9, and the EXIF orientation applied by hand. */
private object Legacy {
    fun size(file: ByteBuffer): Size? {
        val stored = bounds(file) ?: return null
        return if (orientation(file) >= ExifInterface.ORIENTATION_TRANSPOSE) {
            Size(stored.height, stored.width)
        } else {
            stored
        }
    }

    fun decode(file: ByteBuffer, longestSide: Int): DecodedImage? {
        val stored = bounds(file) ?: return null
        val options =
            BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
                // Halved while it stays at least longestSide: never below it, at most twice it.
                var sample = 1
                if (longestSide > 0) {
                    while (max(stored.width, stored.height) / (sample * 2) >= longestSide) sample *= 2
                }
                inSampleSize = sample
            }
        val bitmap = BitmapFactory.decodeStream(stream(file), null, options) ?: return null
        return upright(pixels(bitmap), orientation(file))
    }

    private fun bounds(file: ByteBuffer): Size? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeStream(stream(file), null, options)
        return if (options.outWidth > 0 && options.outHeight > 0) Size(options.outWidth, options.outHeight) else null
    }

    private fun orientation(file: ByteBuffer): Int =
        ExifInterface(stream(file))
            .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            .takeIf { it in 1..8 } ?: ExifInterface.ORIENTATION_NORMAL

    /** The image stored as [image] as it is seen with the EXIF [orientation] (2 to 8). */
    private fun upright(image: DecodedImage, orientation: Int): DecodedImage {
        if (orientation == ExifInterface.ORIENTATION_NORMAL) return image
        val (w, h) = image.width to image.height
        val turned = orientation >= ExifInterface.ORIENTATION_TRANSPOSE
        val (seenWidth, seenHeight) = if (turned) h to w else w to h
        val rgba = ByteArray(image.rgba.size)
        for (y in 0 until seenHeight) {
            for (x in 0 until seenWidth) {
                // Where the pixel seen at (x, y) is stored.
                val (sx, sy) =
                    when (orientation) {
                        2 -> w - 1 - x to y
                        3 -> w - 1 - x to h - 1 - y
                        4 -> x to h - 1 - y
                        5 -> y to x
                        6 -> y to h - 1 - x
                        7 -> w - 1 - y to h - 1 - x
                        else -> w - 1 - y to x
                    }
                System.arraycopy(image.rgba, (sy * w + sx) * 4, rgba, (y * seenWidth + x) * 4, 4)
            }
        }
        return DecodedImage(seenWidth, seenHeight, rgba)
    }

    private fun stream(file: ByteBuffer): InputStream = ByteBufferStream(file.duplicate())
}

/** The pixels of [bitmap] as RGBA, unpremultiplied as HIDE para iPhone e iPad unpremultiplies them. */
private fun pixels(bitmap: Bitmap): DecodedImage {
    val image = if (bitmap.config == Bitmap.Config.ARGB_8888) bitmap else bitmap.copy(Bitmap.Config.ARGB_8888, false)
    val (width, height) = image.width to image.height
    val rgba = ByteArray(width * height * 4)
    if (image.rowBytes == width * 4) {
        image.copyPixelsToBuffer(ByteBuffer.wrap(rgba))
    } else {
        val stored = ByteBuffer.allocate(image.rowBytes * height)
        image.copyPixelsToBuffer(stored)
        for (y in 0 until height) {
            System.arraycopy(stored.array(), y * image.rowBytes, rgba, y * width * 4, width * 4)
        }
    }
    if (image.hasAlpha() && image.isPremultiplied) {
        for (at in rgba.indices step 4) {
            val alpha = rgba[at + 3].toInt() and 0xFF
            if (alpha == 0 || alpha == 255) continue
            for (c in at until at + 3) {
                val value = rgba[c].toInt() and 0xFF
                rgba[c] = minOf(255, (value * 255 + alpha / 2) / alpha).toByte()
            }
        }
    }
    return DecodedImage(width, height, rgba)
}

/** Reads a ByteBuffer from its position to its limit. */
private class ByteBufferStream(private val buffer: ByteBuffer) : InputStream() {
    override fun read(): Int = if (buffer.hasRemaining()) buffer.get().toInt() and 0xFF else -1

    override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (!buffer.hasRemaining()) return -1
        val count = minOf(length, buffer.remaining())
        buffer.get(bytes, offset, count)
        return count
    }

    override fun available(): Int = buffer.remaining()
}
