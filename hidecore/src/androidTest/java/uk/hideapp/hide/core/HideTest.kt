package uk.hideapp.hide.core

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.zip.CRC32
import java.util.zip.DeflaterOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Ocultar through the facade, as HideTests of the iPhone: what goes in comes back out. */
@RunWith(AndroidJUnit4::class)
class HideTest {
    /** The message HideUITests of the iPhone hides, with an emoji. */
    private val message = "Olá do Android — ação, coração 🌿"

    /**
     * An open message hidden in a cover comes back, exact, from the PNG; the cover's file is the
     * same afterwards. The PNG is left in the test package's external files, `ocultada.png`, for
     * the other HIDE to read it (`adb pull /sdcard/Android/data/uk.hideapp.hide.core.test/files/`).
     */
    @Test
    fun anOpenMessageComesBackFromTheImageItWasHiddenIn() {
        val file = WebFixtures.file("sem-mensagem.png")
        val before = file.copyOf()
        val hidden = Hide.cover(file).use { cover -> Hide.hide(message, cover).also { assertEquals(cover.size, it.size) } }

        assertArrayEquals(before, file)
        assertArrayEquals(PNG_SIGNATURE, hidden.png.copyOf(PNG_SIGNATURE.size))
        assertEquals(message.toByteArray(Charsets.UTF_8).size, hidden.textBytes)
        val extracted = Hide.extract(hidden.png)
        assertEquals(message, extracted.text)
        assertEquals(ExtractedMessage.Kind.Open, extracted.kind)
        InstrumentationRegistry.getInstrumentation().context.getExternalFilesDir(null)?.let { folder ->
            java.io.File(folder, "ocultada.png").writeBytes(hidden.png)
        }
    }

    /** The capacity counts bytes of UTF-8: a message of exactly that many fits, one byte more does not. */
    @Test
    fun theCapacityIsInBytesOfUtf8() {
        Hide.cover(WebFixtures.file("aberta-lados-nao-multiplos-de-8.png")).use { cover ->
            val capacity = cover.openCapacity
            // «ç» is two bytes, so the longest message of «ç» and one «a» fills it.
            val full = "ç".repeat(capacity / 2) + "a".repeat(capacity % 2)
            assertEquals(capacity, full.toByteArray(Charsets.UTF_8).size)
            assertEquals(full, Hide.extract(Hide.hide(full, cover).png).text)

            assertThrows(HideError.CapacityExceeded::class.java) { Hide.hide(full + "a", cover) }
            assertThrows(HideError.EmptyMessage::class.java) { Hide.hide("", cover) }
        }
    }

    /**
     * A photo larger than 2 560 px is opened smaller by the system, then reduced by the engine to
     * 1 280 px on its longest side, and still carries the message.
     */
    @Test
    fun aLargePhotoIsReducedTo1280Px() {
        val photo = jpeg(Bitmap.createBitmap(4000, 3000, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(40, 90, 80)) })
        Hide.cover(photo).use { cover ->
            assertEquals(Size(4000, 3000), cover.originalSize)
            assertEquals(Size(1280, 960), cover.size)
            assertTrue(cover.isReduced)
            assertEquals(message, Hide.extract(Hide.hide(message, cover).png).text)
        }
    }

    /** A JPEG in Display P3 is opened in sRGB: the colour seen is the colour written (ADR-0005). */
    @Test
    fun aCoverInDisplayP3IsOpenedInSrgb() {
        val p3 = ColorSpace.get(ColorSpace.Named.DISPLAY_P3)
        val srgb = ColorSpace.get(ColorSpace.Named.SRGB)
        // An sRGB colour, written with the numbers Display P3 gives it.
        val inP3 = ColorSpace.connect(srgb, p3).transform(200 / 255f, 100 / 255f, 50 / 255f)
        val bitmap = Bitmap.createBitmap(203, 64, Bitmap.Config.ARGB_8888, false, p3)
        bitmap.eraseColor(Color.pack(inP3[0], inP3[1], inP3[2], 1f, p3))

        val hidden = Hide.cover(jpeg(bitmap)).use { Hide.hide("a", it) }
        // The last three columns are past the last block of 8: the engine leaves them as it read them.
        val pixel = BitmapFactory.decodeByteArray(hidden.png, 0, hidden.png.size).getPixel(202, 63)
        assertEquals(200f, Color.red(pixel).toFloat(), 4f)
        assertEquals(100f, Color.green(pixel).toFloat(), 4f)
        assertEquals(50f, Color.blue(pixel).toFloat(), 4f)
    }

    /** A file above 64 MiB is too large to be a cover, whatever it holds. */
    @Test
    fun aFileAbove64MibIsTooLarge() {
        val file = WebFixtures.file("aberta-recomprimida.jpg").copyOf(Hide.COVER_FILE_LIMIT + 1)
        assertThrows(HideError.ImageTooLarge::class.java) { Hide.cover(file) }
    }

    /** An image of more than 128 Mi pixels (134 217 728) is too large to be a cover, however small its file. */
    @Test
    fun anImageAbove128MillionPixelsIsTooLarge() {
        assertThrows(HideError.ImageTooLarge::class.java) { Hide.cover(blankPng(12_000, 12_000)) }
    }

    /**
     * A HEIC photo is a cover where the system opens HEIC; where it does not, it is an image that
     * could not be opened.
     */
    @Test
    fun aHeicPhotoIsACoverWhereTheSystemOpensIt() {
        val file = InstrumentationRegistry.getInstrumentation().context.assets.open("android/capa.heic").use { it.readBytes() }
        if (systemOpens(file)) {
            Hide.cover(file).use { cover ->
                assertEquals(Size(640, 640), cover.size)
                assertFalse(cover.isReduced)
                assertEquals(message, Hide.extract(Hide.hide(message, cover).png).text)
            }
        } else {
            assertThrows(HideError.InvalidImage::class.java) { Hide.cover(file) }
        }
    }

    private fun jpeg(bitmap: Bitmap): ByteArray =
        ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it) }.toByteArray()

    private fun systemOpens(file: ByteArray): Boolean =
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(file)))
                true
            } else {
                BitmapFactory.decodeByteArray(file, 0, file.size) != null
            }
        } catch (_: Exception) {
            false
        }

    /** A grey PNG of [width] × [height] pixels, all 0, which deflate makes small. */
    private fun blankPng(width: Int, height: Int): ByteArray {
        val png = ByteArrayOutputStream()
        png.write(PNG_SIGNATURE)
        val header = ByteBuffer.allocate(13).putInt(width).putInt(height).put(byteArrayOf(8, 0, 0, 0, 0)).array()
        png.chunk("IHDR", header)
        val rows = ByteArrayOutputStream()
        DeflaterOutputStream(rows).use { deflate ->
            // Each row: filter 0, then its pixels.
            val row = ByteArray(width + 1)
            repeat(height) { deflate.write(row) }
        }
        png.chunk("IDAT", rows.toByteArray())
        png.chunk("IEND", ByteArray(0))
        return png.toByteArray()
    }

    private fun ByteArrayOutputStream.chunk(type: String, data: ByteArray) {
        write(ByteBuffer.allocate(4).putInt(data.size).array())
        val typed = type.toByteArray(Charsets.US_ASCII) + data
        write(typed)
        val crc = CRC32().apply { update(typed) }.value
        write(ByteBuffer.allocate(4).putInt(crc.toInt()).array())
    }

    private companion object {
        val PNG_SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    }
}
