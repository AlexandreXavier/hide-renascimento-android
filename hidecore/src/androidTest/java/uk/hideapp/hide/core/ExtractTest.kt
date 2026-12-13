package uk.hideapp.hide.core

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

/** Extrair through the facade, as ExtractTests of the iPhone does. */
@RunWith(AndroidJUnit4::class)
class ExtractTest {
    /**
     * The 13 cases of the HIDE web's index: each image gives its exact text, its kind and its
     * sender, or the web's error, read with the test identity the case names.
     */
    @Test
    fun eachCaseOfTheHideWebGivesWhatTheIndexSays() {
        val cases = WebFixtures.index.getJSONArray("cases")
        assertEquals(13, cases.length())
        for (at in 0 until cases.length()) {
            val case = cases.getJSONObject(at)
            val name = case.getString("name")
            val file = WebFixtures.file(case.getString("image"))
            val reader = if (case.isNull("reader")) null else secretKey(case.getString("reader"))
            if (case.has("error")) {
                try {
                    Hide.extract(file, reader)
                    fail("$name: a message came out instead of ${case.getString("error")}")
                } catch (error: HideError) {
                    assertEquals(name, case.getString("error"), error.code)
                }
                continue
            }
            val message = Hide.extract(file, reader)
            assertEquals(name, case.getString("text"), message.text)
            assertEquals(name, case.getInt("textBytes"), message.textBytes)
            if (case.getString("kind") == "destinada") {
                assertEquals(name, ExtractedMessage.Kind.Addressed, message.kind)
                assertEquals(name, code(case.getString("sender")), message.senderCode)
            } else {
                assertEquals(name, ExtractedMessage.Kind.Open, message.kind)
                assertNull(name, message.senderCode)
            }
        }
    }

    /** With no identity on the device, which is how the app extracts for now. */
    @Test
    fun anOpenMessageNeedsNoIdentityAndAnAddressedOneIsNotForYou() {
        assertEquals(
            "Mensagem aberta — ação, coração 🌿\nsegunda linha",
            Hide.extract(WebFixtures.file("aberta.png")).text,
        )
        assertThrows(HideError.NotForYou::class.java) { Hide.extract(WebFixtures.file("destinada.png")) }
    }

    /** A GIF, or anything else that is neither a PNG nor a JPEG, is not read. */
    @Test
    fun aFileThatIsNeitherPngNorJpegIsUnsupported() {
        val gif = "GIF89a".toByteArray() + ByteArray(64)
        assertEquals("UNSUPPORTED_IMAGE", assertThrows(HideError::class.java) { Hide.extract(gif) }.code)
    }

    /** A JPEG that cannot be opened says so. */
    @Test
    fun aDamagedJpegIsInvalid() {
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()) + ByteArray(64)
        assertEquals("INVALID_IMAGE", assertThrows(HideError::class.java) { Hide.extract(jpeg) }.code)
    }

    /** A file one byte over 20 MB is too large, whatever it holds. */
    @Test
    fun aFileOverTwentyMegabytesIsTooLarge() {
        val file = WebFixtures.file("aberta.png").copyOf(Hide.EXTRACT_FILE_LIMIT + 1)
        assertEquals("IMAGE_TOO_LARGE", assertThrows(HideError::class.java) { Hide.extract(file) }.code)
    }

    private fun identity(label: String) = WebFixtures.index.getJSONObject("testIdentities").getJSONObject(label)

    private fun code(label: String) = identity(label).getString("code")

    private fun secretKey(label: String): ByteArray =
        identity(label).getString("secretKey").chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
