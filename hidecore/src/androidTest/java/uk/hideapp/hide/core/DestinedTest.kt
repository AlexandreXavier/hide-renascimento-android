package uk.hideapp.hide.core

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Destined messages through the facade, as DestinedTests of the iPhone: only the recipient extracts
 * one, and sees who sent it.
 */
@RunWith(AndroidJUnit4::class)
class DestinedTest {
    private val message = "Só para ti — ação, coração 🌿"

    /**
     * The recipient extracts the message and its sender; nobody else does, not even the sender. The
     * PNG is left in the test package's external files, `destinada.png`, for the other HIDE to read
     * it as «destinatario» (`adb pull /sdcard/Android/data/uk.hideapp.hide.core.test/files/`).
     */
    @Test
    fun aDestinedMessageOpensOnlyForItsRecipient() {
        val png = hidden(message, to = "destinatario", from = identity("remetente"))

        val extracted = Hide.extract(png, identity("destinatario"))
        assertEquals(message, extracted.text)
        assertEquals(ExtractedMessage.Kind.Addressed, extracted.kind)
        assertEquals(code("remetente"), extracted.senderCode)
        for (other in listOf(identity("terceira"), identity("remetente"), Identity(MemoryIdentityStorage()))) {
            assertThrows(HideError.NotForYou::class.java) { Hide.extract(png, other) }
        }
        assertThrows(HideError.NotForYou::class.java) { Hide.extract(png) }
        InstrumentationRegistry.getInstrumentation().context.getExternalFilesDir(null)?.let { folder ->
            File(folder, "destinada.png").writeBytes(png)
        }
    }

    /** A device with no identity gets one with its first destined message, and is named as the sender. */
    @Test
    fun theFirstDestinedMessageCreatesTheSendersIdentity() {
        val sender = Identity(MemoryIdentityStorage())
        val png = hidden(message, to = "destinatario", from = sender)

        val code = sender.code()
        assertNotNull(code)
        assertEquals(code, Hide.extract(png, identity("destinatario")).senderCode)
    }

    @Test
    fun aMessageToOneselfOpens() {
        val png = hidden(message, to = "destinatario", from = identity("destinatario"))

        val extracted = Hide.extract(png, identity("destinatario"))
        assertEquals(message, extracted.text)
        assertEquals(code("destinatario"), extracted.senderCode)
    }

    /**
     * The space of a destined message is its own, smaller than an open one's: a message of exactly
     * that many bytes fits, one byte more does not, and neither an empty one nor a too long one
     * creates an identity.
     */
    @Test
    fun theDestinedSpaceIsTheLimitAndARefusalCreatesNoIdentity() {
        // 320 bytes against 578 for an open message, as the index of the web's images says.
        Hide.cover(WebFixtures.file("sem-mensagem.png")).use { cover ->
            val room = cover.addressedCapacity
            assertEquals(320, room)
            assertTrue(room < cover.openCapacity)
            val sender = Identity(MemoryIdentityStorage())
            assertThrows(HideError.CapacityExceeded::class.java) {
                Hide.hide("a".repeat(room + 1), cover, contact("destinatario"), sender)
            }
            assertThrows(HideError.EmptyMessage::class.java) { Hide.hide("", cover, contact("destinatario"), sender) }
            assertNull(sender.code())

            val png = Hide.hide("a".repeat(room), cover, contact("destinatario"), sender).png
            assertEquals("a".repeat(room), Hide.extract(png, identity("destinatario")).text)
        }
    }

    /** Each envelope is sealed with a new key, so the same message twice gives two different images. */
    @Test
    fun theSameMessageTwiceGivesTwoImages() {
        val first = hidden(message, to = "destinatario", from = identity("remetente"))
        val second = hidden(message, to = "destinatario", from = identity("remetente"))

        assertFalse(first.contentEquals(second))
    }

    private fun hidden(text: String, to: String, from: Identity): ByteArray =
        Hide.cover(WebFixtures.file("sem-mensagem.png")).use { cover -> Hide.hide(text, cover, contact(to), from).png }

    private fun identity(label: String) = Identity(MemoryIdentityStorage(WebFixtures.secretKey(label)))

    private fun code(label: String): String = WebFixtures.testIdentity(label).getString("code")

    private fun contact(label: String) = Contact(code = code(label), name = label, isVerified = false)
}
