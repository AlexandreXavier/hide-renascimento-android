package uk.hideapp.hide.core

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

/** Opening a cover image through the facade, as HideTests and DestinedTests of the iPhone do. */
@RunWith(AndroidJUnit4::class)
class CoverImageTest {
    /** Each image of the HIDE web, opened as a cover, has the size and the space its index gives. */
    @Test
    fun eachImageOfTheHideWebOpensWithTheSpaceTheIndexGives() {
        val images = WebFixtures.index.getJSONObject("images")
        assertEquals(11, images.length())
        for (name in images.keys()) {
            val expected = images.getJSONObject(name)
            Hide.cover(WebFixtures.file(name)).use { cover ->
                assertEquals(name, Size(expected.getInt("width"), expected.getInt("height")), cover.size)
                assertFalse(name, cover.isReduced)
                assertEquals(name, expected.getInt("openCapacity"), cover.openCapacity)
                assertEquals(name, expected.getInt("destinedCapacity"), cover.addressedCapacity)
            }
        }
    }

    /** A file that is not an image is not a cover, and the engine says so with the web's code. */
    @Test
    fun aFileThatIsNotAnImageIsNotACover() {
        val error = assertThrows(HideError.InvalidImage::class.java) {
            Hide.cover("Isto não é uma imagem.".toByteArray())
        }
        assertEquals("INVALID_IMAGE", error.code)
    }

    /** Closing a cover image twice frees it once. */
    @Test
    fun aCoverClosedTwiceIsFreedOnce() {
        val cover = Hide.cover(WebFixtures.file("aberta.png"))
        cover.close()
        cover.close()
    }
}
