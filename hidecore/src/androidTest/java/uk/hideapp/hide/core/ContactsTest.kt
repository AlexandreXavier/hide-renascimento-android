package uk.hideapp.hide.core

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.json.JSONArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The contacts through the facade, as ContactsTests of the iPhone has them, with the web's identities. */
@RunWith(AndroidJUnit4::class)
class ContactsTest {
    private val folder = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "contactos-de-teste")

    @Before
    @After
    fun removeTheFolder() {
        folder.deleteRecursively()
    }

    /** The contacts of a device whose identity is the web's test identity [label], or none. */
    private fun contacts(label: String? = null, storage: ContactsStorage = MemoryContactsStorage()): Contacts =
        Contacts(storage, Identity(MemoryIdentityStorage(label?.let(WebFixtures::secretKey))))

    private fun code(label: String): String = WebFixtures.testIdentity(label).getString("code")

    /** A web code is saved from the whole link or from the code alone. */
    @Test
    fun aWebCodeIsSavedFromTheWholeLinkOrTheCodeAlone() {
        val mine = contacts("remetente")
        val fromLink = mine.add(Identity.link(code("destinatario")), "Rui")
        val fromCode = mine.add(code("terceira"), "Eva")
        assertEquals(code("destinatario"), fromLink.code)
        assertEquals(code("terceira"), fromCode.code)
        assertEquals(listOf("Eva", "Rui"), mine.all().map { it.name })
        assertTrue(mine.all().none { it.isVerified })
    }

    /** A code in the middle of other text is found, as when a whole message is pasted. */
    @Test
    fun aCodeInsideOtherTextIsFound() {
        val mine = contacts("remetente")
        val text = "Olá! Guarda o meu código:\n${code("destinatario").uppercase()} e depois diz-me."
        assertTrue(Contacts.containsCode(text))
        assertEquals(code("destinatario"), mine.add(text, "Rui").code)
        assertFalse(Contacts.containsCode("npub1nada"))
    }

    /** An invalid code, one already saved and one's own are each refused in their own way. */
    @Test
    fun anInvalidARepeatedAndOnesOwnCodeAreRefused() {
        val mine = contacts("remetente")
        mine.add(code("destinatario"), "Rui")
        assertThrows(HideError.InvalidCode::class.java) { mine.add("npub1nada", "Ninguém") }
        assertThrows(HideError.DuplicateContact::class.java) { mine.add(code("destinatario").uppercase(), "Outro Rui") }
        assertThrows(HideError.OwnCode::class.java) { mine.add(code("remetente"), "Eu") }
        assertEquals("Rui", mine.contactWithCode(code("destinatario"))?.name)
        assertEquals(1, mine.all().size)
    }

    /** A new code is checked before the name is asked for, with the same refusals as saving. */
    @Test
    fun aNewCodeIsCheckedBeforeTheName() {
        val mine = contacts("remetente")
        mine.add(code("destinatario"), "Rui")
        mine.checkNewCode(Identity.link(code("terceira")))
        assertThrows(HideError.InvalidCode::class.java) { mine.checkNewCode("https://app.hideapp.uk/#contacto=npub1nada") }
        assertThrows(HideError.DuplicateContact::class.java) { mine.checkNewCode(code("destinatario")) }
        assertThrows(HideError.OwnCode::class.java) { mine.checkNewCode(code("remetente")) }
        assertEquals("checking saves nothing", 1, mine.all().size)
    }

    /** The name is required, loses its extra spaces and keeps at most 60 characters. */
    @Test
    fun theNameIsRequiredCleanedAndCut() {
        val mine = contacts()
        assertThrows(HideError.NameRequired::class.java) { mine.add(code("remetente"), "  \n ") }
        assertEquals("Ana Maria Silva", mine.add(code("remetente"), "  Ana   Maria \n Silva ").name)
        assertEquals("ç".repeat(60), mine.add(code("terceira"), "ç".repeat(80)).name)
        assertEquals(60, Contacts.MAX_NAME_LENGTH)
    }

    /** The list is in order without telling accents or capitals apart. */
    @Test
    fun theListIsOrderedWithoutAccentsOrCapitals() {
        val mine = contacts()
        mine.add(code("remetente"), "zé")
        mine.add(code("destinatario"), "Ângela")
        mine.add(code("terceira"), "bruno")
        assertEquals(listOf("Ângela", "bruno", "zé"), mine.all().map { it.name })
    }

    /** A new name and the verified mark are kept. */
    @Test
    fun renamingAndVerifyingAreKept() {
        val mine = contacts("remetente")
        var rui = mine.add(code("destinatario"), "Rui")
        rui = mine.setVerified(rui, true)
        rui = mine.rename(rui, "Rui Costa")
        assertEquals(listOf(rui), mine.all())
        assertEquals("Rui Costa", rui.name)
        assertTrue(rui.isVerified)
        assertThrows(HideError.NameRequired::class.java) { mine.rename(rui, " ") }
        assertFalse(mine.setVerified(rui, false).isVerified)
    }

    /** Replacing the code keeps the name and takes the verified mark away. */
    @Test
    fun replacingTheCodeKeepsTheNameAndUnverifies() {
        val mine = contacts("remetente")
        val rui = mine.setVerified(mine.add(code("destinatario"), "Rui"), true)
        assertThrows(HideError.SameCode::class.java) { mine.replaceCode(rui, code("destinatario")) }
        assertThrows(HideError.OwnCode::class.java) { mine.replaceCode(rui, code("remetente")) }
        assertThrows(HideError.InvalidCode::class.java) { mine.replaceCode(rui, "nada") }

        val replaced = mine.replaceCode(rui, code("terceira"))
        assertEquals("Rui", replaced.name)
        assertEquals(code("terceira"), replaced.code)
        assertFalse(replaced.isVerified)
        assertEquals(listOf(replaced), mine.all())
    }

    /** A removed contact is gone. */
    @Test
    fun aRemovedContactIsGone() {
        val mine = contacts()
        val rui = mine.add(code("destinatario"), "Rui")
        mine.remove(rui)
        assertTrue(mine.all().isEmpty())
        assertThrows(HideError.UnknownContact::class.java) { mine.remove(rui) }
        assertThrows(HideError.UnknownContact::class.java) { mine.rename(rui, "Rui") }
    }

    /** The contacts stay in a file between two openings of the app, in the web's format. */
    @Test
    fun theContactsStayInAFileInTheWebsFormat() {
        val file = File(folder, "contactos.json")
        val rui = contacts(storage = FileContactsStorage(file)).add(code("destinatario"), "Rui")
        assertEquals(listOf(rui), contacts(storage = FileContactsStorage(file)).all())

        val saved = JSONArray(file.readText()).getJSONObject(0)
        assertEquals(WebFixtures.testIdentity("destinatario").getString("publicKey"), saved.getString("publicKey"))
        assertEquals("Rui", saved.getString("name"))
        assertFalse(saved.getBoolean("verified"))
    }

    /** A document the web wrote is read, and an entry that is not a contact is left out. */
    @Test
    fun aDocumentOfTheWebIsRead() {
        val key = WebFixtures.testIdentity("terceira").getString("publicKey")
        val document =
            """[{"publicKey":"$key","name":"Eva","verified":true},{"publicKey":"00","name":"Nada"},"lixo"]"""
        val mine = contacts(storage = MemoryContactsStorage(document.toByteArray()))
        assertEquals(listOf(Contact(code("terceira"), "Eva", isVerified = true)), mine.all())
        assertTrue(contacts(storage = MemoryContactsStorage("não é JSON".toByteArray())).all().isEmpty())
    }

    /** The verification number is the one the web shows for the same pair, seen from either side. */
    @Test
    fun theVerificationNumberIsTheWebsFromEitherSide() {
        val expected = WebFixtures.index.getJSONArray("verifications")
        assertEquals(3, expected.length())
        for (at in 0 until expected.length()) {
            val pair = expected.getJSONObject(at)
            val between = pair.getJSONArray("between")
            for ((own, other) in listOf(between.getString(0) to between.getString(1), between.getString(1) to between.getString(0))) {
                val mine = contacts(own)
                val contact = mine.add(code(other), other)
                assertEquals("$own → $other", pair.getString("number"), mine.verificationNumber(contact))
            }
        }
    }

    /** Without an identity on this device there is no verification number. */
    @Test
    fun withoutAnIdentityThereIsNoVerificationNumber() {
        val mine = contacts()
        assertNull(mine.verificationNumber(mine.add(code("destinatario"), "Rui")))
    }

    /** A storage that cannot be read makes the contacts unavailable, whatever its failure. */
    @Test
    fun aStorageThatFailsMakesTheContactsUnavailable() {
        val broken =
            object : ContactsStorage {
                override fun load(): ByteArray? = throw java.io.IOException("no")

                override fun save(document: ByteArray) = throw java.io.IOException("no")
            }
        assertThrows(HideError.StorageUnavailable::class.java) { contacts(storage = broken).all() }
        assertThrows(HideError.StorageUnavailable::class.java) { contacts(storage = broken).add(code("terceira"), "Eva") }
    }
}
