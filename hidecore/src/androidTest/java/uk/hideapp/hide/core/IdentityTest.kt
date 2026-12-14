package uk.hideapp.hide.core

import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.io.File
import java.io.IOException
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The identity through the facade, as IdentityTests of the iPhone does, and the Keystore's storage. */
@RunWith(AndroidJUnit4::class)
class IdentityTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val file = File(context.cacheDir, "identidade-de-teste")

    @Before
    @After
    fun removeTheFile() {
        file.delete()
    }

    /** Each test identity of the HIDE web has the web's code, and the web's link for it. */
    @Test
    fun eachTestIdentityHasTheCodeAndTheLinkOfTheHideWeb() {
        assertEquals(listOf("remetente", "destinatario", "terceira"), WebFixtures.testIdentities)
        for (label in WebFixtures.testIdentities) {
            val identity = Identity(MemoryIdentityStorage(WebFixtures.secretKey(label)))
            val code = WebFixtures.testIdentity(label).getString("code")
            assertEquals(label, code, identity.code())
            assertEquals(label, "https://app.hideapp.uk/#contacto=$code", Identity.link(code))
        }
    }

    /**
     * A contact link is https on app.hideapp.uk with a fragment that starts with `contacto=`,
     * even with a broken code; every other link of the HIDE web is not one.
     */
    @Test
    fun aContactLinkIsKnownByItsFragment() {
        val code = WebFixtures.testIdentity("destinatario").getString("code")
        for (link in listOf(
            Identity.link(code),
            "https://app.hideapp.uk/#contacto=npub1nada",
            "HTTPS://APP.HIDEAPP.UK/#contacto=$code",
            "https://app.hideapp.uk/#contacto%3D$code",
        )) {
            assertTrue(link, Identity.isContactLink(link))
        }
        for (link in listOf(
            "https://app.hideapp.uk/",
            "https://app.hideapp.uk/#ocultar",
            "https://app.hideapp.uk/?contacto=$code",
            "http://app.hideapp.uk/#contacto=$code",
            "https://hideapp.uk/#contacto=$code",
            code,
        )) {
            assertFalse(link, Identity.isContactLink(link))
        }
    }

    /** No identity until one is created; creating it again keeps the first. */
    @Test
    fun theIdentityIsCreatedOnceAndNeverReplaced() {
        val storage = MemoryIdentityStorage()
        val identity = Identity(storage)
        assertNull(identity.code())
        val code = identity.create()
        assertTrue(code, Regex("npub1[02-9ac-hj-np-z]{58}").matches(code))
        assertEquals(code, identity.code())
        assertEquals(code, identity.create())
        assertEquals(code, Identity(storage).code())
    }

    /** Two identities made on one device are two different ones. */
    @Test
    fun twoNewIdentitiesDiffer() {
        assertFalse(Identity(MemoryIdentityStorage()).create() == Identity(MemoryIdentityStorage()).create())
    }

    /** Bytes that are not a secret key, or a storage that fails, make the identity unavailable. */
    @Test
    fun anUnreadableIdentityIsUnavailable() {
        val notAKey = Identity(MemoryIdentityStorage(ByteArray(32)))
        assertThrows(HideError.IdentityUnavailable::class.java) { notAKey.code() }
        val failing =
            object : IdentityStorage {
                override fun secretKey(): ByteArray? = throw IOException("no")

                override fun keep(secretKey: ByteArray): ByteArray = throw IOException("no")
            }
        assertThrows(HideError.IdentityUnavailable::class.java) { Identity(failing).code() }
        assertThrows(HideError.IdentityUnavailable::class.java) { Identity(failing).create() }
    }

    /**
     * The Keystore's storage keeps the first key, gives it back to another instance as the app does
     * after closing, and never writes it in the clear.
     */
    @Test
    fun theKeystoreKeepsTheFirstKeyEncrypted() {
        val first = WebFixtures.secretKey("remetente")
        val storage = KeystoreIdentityStorage(file)
        assertNull(storage.secretKey())
        assertArrayEquals(first, storage.keep(first))
        assertArrayEquals(first, storage.keep(WebFixtures.secretKey("terceira")))
        assertArrayEquals(first, KeystoreIdentityStorage(file).secretKey())

        val stored = file.readBytes()
        assertEquals(1 + 12 + 32 + 16, stored.size)
        assertFalse(stored.toList().windowed(first.size).any { it == first.toList() })
        assertEquals(
            WebFixtures.testIdentity("remetente").getString("code"),
            Identity(KeystoreIdentityStorage(file)).code(),
        )
    }

    /** A file that was changed does not open: the identity is unavailable rather than another. */
    @Test
    fun aChangedFileIsUnavailable() {
        KeystoreIdentityStorage(file).keep(WebFixtures.secretKey("remetente"))
        val stored = file.readBytes()
        stored[stored.size - 1] = (stored[stored.size - 1].toInt() xor 1).toByte()
        file.writeBytes(stored)
        assertThrows(HideError.IdentityUnavailable::class.java) { Identity(KeystoreIdentityStorage(file)).code() }
    }

    /** The QR of a link, read by a reader other than the engine, gives the link back. */
    @Test
    fun theQrOfALinkReadsAsTheLink() {
        val link = Identity.link(WebFixtures.testIdentity("destinatario").getString("code"))
        val png = checkNotNull(QrCode.png(link, scale = 4))
        val bitmap = BitmapFactory.decodeByteArray(png, 0, png.size)
        assertEquals(bitmap.width, bitmap.height)
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val source = RGBLuminanceSource(bitmap.width, bitmap.height, pixels)
        assertEquals(link, QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source))).text)

        // One pixel per module: the 4v + 17 modules of a version v code, and a border of 4 each side.
        val one = checkNotNull(QrCode.png(link))
        val modules = BitmapFactory.decodeByteArray(one, 0, one.size).width - 8
        assertEquals(bitmap.width, modules * 4 + 8 * 4)
        assertEquals(1, (modules - 17) % 4 + 1)
    }

    /** A text too long for a QR code has none. */
    @Test
    fun aTextTooLongHasNoQr() {
        assertNull(QrCode.png("x".repeat(3000)))
        assertNull(QrCode.png("x", scale = 0))
    }
}
