package uk.hideapp.hide.core

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.ByteBuffer

/**
 * The system decoder of Android 8 (BitmapFactory, the EXIF orientation applied by hand) sees the
 * JPEGs of the HIDE web as the one of Android 9 and later (ImageDecoder) does, so the devices the
 * tests do not run on open them the same way.
 */
@RunWith(AndroidJUnit4::class)
class SystemImageDecoderTest {
    private val legacy = SystemImageDecoder(platform = false)
    private val current = SystemImageDecoder()

    @Test
    fun bothDecodersSeeTheSameUprightJpeg() {
        for (name in listOf("aberta-recomprimida.jpg", "aberta-orientacao-exif.jpg")) {
            val file = WebFixtures.file(name)
            val seen = (640L shl 32) or 480L
            assertEquals(name, seen, legacy.size(buffer(file)))
            assertEquals(name, seen, current.size(buffer(file)))
            val old = legacy.decode(buffer(file), 0)!!
            val new = current.decode(buffer(file), 0)!!
            assertEquals(name, 640 to 480, old.width to old.height)
            assertEquals(name, 640 to 480, new.width to new.height)
            assertArrayEquals(name, new.rgba, old.rgba)
        }
    }

    @Test
    fun aLargeImageComesBackWithTheLongestSideAskedFor() {
        val file = WebFixtures.file("aberta-orientacao-exif.jpg")
        val image = current.decode(buffer(file), 320)!!
        assertEquals(320 to 240, image.width to image.height)
        assertEquals(320 * 240 * 4, image.rgba.size)
    }

    @Test
    fun whatTheSystemCannotOpenIsNoImage() {
        val file = "Isto não é uma imagem.".toByteArray()
        assertEquals(-1L, legacy.size(buffer(file)))
        assertEquals(-1L, current.size(buffer(file)))
        assertEquals(null, current.decode(buffer(file), 0))
    }

    /** The file as the engine lends it: a direct buffer. */
    private fun buffer(file: ByteArray): ByteBuffer = ByteBuffer.allocateDirect(file.size).put(file).apply { flip() }
}
