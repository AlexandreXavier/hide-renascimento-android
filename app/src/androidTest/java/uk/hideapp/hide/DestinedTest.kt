package uk.hideapp.hide

import android.app.Activity
import android.app.Instrumentation
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.core.content.FileProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.io.File
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import uk.hideapp.hide.contacts.CONTACT_CODE_TAG
import uk.hideapp.hide.contacts.CONTACT_NAME_TAG
import uk.hideapp.hide.core.Contact
import uk.hideapp.hide.core.Contacts
import uk.hideapp.hide.core.ExtractedMessage
import uk.hideapp.hide.core.Hide
import uk.hideapp.hide.core.Identity
import uk.hideapp.hide.core.MemoryIdentityStorage
import uk.hideapp.hide.hide.RECIPIENTS_TAG

/**
 * Destined messages from the outside, as DestinedUITests of the iPhone, with the identities the HIDE
 * web generated for its tests: a contact chosen in «Para», less space than an open message, the
 * identity created by the first one, the recipient followed through Contactos, and Extrair naming
 * the sender of a message destined to this device.
 */
@RunWith(AndroidJUnit4::class)
class DestinedTest {
    // The v2 rule, as in ContactsTest: effects resume on the test's dispatcher, not on the engine's thread.
    @get:Rule val compose = createEmptyComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    /** A photo larger than 1280 px, from Ficheiros, as HideTest chooses it. */
    private val photo by lazy {
        jpeg(Bitmap.createBitmap(2000, 1500, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(143, 191, 180)) })
    }

    @Before
    fun answerThePicker() {
        Intents.init()
        val chosen = Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(served("capa.jpg", photo)))
        intending(hasAction(Intent.ACTION_OPEN_DOCUMENT)).respondWith(chosen)
    }

    @After
    fun forgetThePicker() {
        Intents.release()
    }

    /** Only the web's test identities are removed from the contacts, never anybody else. */
    @Before
    @After
    fun removeTheTestContacts() {
        val contacts = Contacts.ofDevice(context)
        for (label in listOf("remetente", "destinatario", "terceira")) {
            contacts.contactWithCode(code(label))?.let(contacts::remove)
        }
    }

    @Test
    fun aMessageIsDestinedToAContactAddedFromOcultar() {
        val (open, destined) = Hide.cover(photo).use { it.openCapacity to it.addressedCapacity }
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor(hasText(text(R.string.choose_cover_prompt)))
            compose.onNode(button(R.string.files)).pressInForm()
            waitFor(hasText(text(R.string.write_message_capacity, formatCount(open))), timeout = 30_000)
            assertShown(text(R.string.anyone_can_reveal))

            // «Adicionar contacto…» opens over the screen; the image chosen is still there afterwards.
            compose.onNode(button(R.string.add_contact_ellipsis)).pressInForm()
            waitFor(hasTestTag(CONTACT_CODE_TAG))
            compose.onNodeWithTag(CONTACT_CODE_TAG).performTextInput(code("destinatario"))
            compose.onNodeWithTag(CONTACT_NAME_TAG).performTextInput(NAME)
            compose.onNode(button(R.string.save)).performClick()

            // The new contact becomes the recipient, the space shrinks, and the person is told they
            // cannot read it again.
            waitFor(hasText(text(R.string.addressed_only_recipient, NAME)))
            assertTrue(destined in 1 until open)
            assertShown(text(R.string.write_message_capacity, formatCount(destined)))
            assertShown(text(R.string.pixel_size, formatCount(1280), formatCount(960)))

            compose.onNode(editor).performTextInput(MESSAGE)
            closeSoftKeyboard()
            compose.onNode(button(R.string.hide_message)).pressInForm()

            // The first destined message creates the sender's identity, after the warning.
            waitFor(hasText(text(R.string.create_identity_question)) or button(R.string.save_to_gallery), timeout = 120_000)
            if (shown(hasText(text(R.string.create_identity_question)))) {
                assertShown(text(R.string.addressed_creates_identity))
                compose.onNode(button(R.string.create_identity_and_hide) and hasAnyAncestor(isDialog())).performClick()
            }
            waitFor(button(R.string.save_to_gallery), timeout = 120_000)
            assertShown(text(R.string.share))
        }

        // The image opens for the recipient alone, and names this device as its sender.
        val png = File(context.cacheDir, "ocultadas").walk().single { it.isFile }.readBytes()
        val extracted = Hide.extract(png, Identity(MemoryIdentityStorage(secretKey("destinatario"))))
        assertEquals(MESSAGE, extracted.text)
        assertEquals(ExtractedMessage.Kind.Addressed, extracted.kind)
        assertEquals(Identity.ofDevice(context).code(), extracted.senderCode)
    }

    /** «Para» follows its contact through a new name and a new code, and is anyone again once it is removed. */
    @Test
    fun theRecipientFollowsItsContactUntilItIsRemoved() {
        Identity.ofDevice(context).create()
        Contacts.ofDevice(context).add(code("destinatario"), NAME)
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor(hasText(text(R.string.choose_cover_prompt)))
            assertShown(text(R.string.anyone_can_reveal))
            compose.onNode(hasText(text(R.string.to)) and hasClickAction()).pressInForm()
            waitFor(hasTestTag(RECIPIENTS_TAG))
            compose.onNode(hasText(NAME) and hasAnyAncestor(hasTestTag(RECIPIENTS_TAG))).performClick()
            waitFor(hasText(text(R.string.addressed_only_recipient, NAME)))

            openContact(NAME)
            compose.onNode(button(R.string.rename)).pressInForm()
            typeInDialog().performTextReplacement(NEW_NAME)
            compose.onNode(button(R.string.save) and hasAnyAncestor(isDialog())).performClick()
            waitFor(hasText(NEW_NAME) and !hasClickAction())
            compose.onNode(button(R.string.replace_code)).pressInForm()
            typeInDialog().performTextInput(code("terceira"))
            compose.onNode(button(R.string.replace) and hasAnyAncestor(isDialog())).performClick()
            waitFor(hasText(code("terceira")))
            openOcultar()
            waitFor(hasText(text(R.string.addressed_only_recipient, NEW_NAME)))

            openContact(NEW_NAME)
            compose.onNode(button(R.string.delete_contact)).pressInForm()
            waitFor(hasText(text(R.string.delete_contact_question)))
            compose.onNode(button(R.string.delete) and hasAnyAncestor(isDialog())).performClick()
            waitFor(button(R.string.add_contact))
            openOcultar()
            waitFor(hasText(text(R.string.anyone_can_reveal)))
            assertShown(text(R.string.anyone))
        }
    }

    /**
     * A message destined to this device opens without a question and names its sender: unknown at
     * first, with «Guardar como contacto», which opens «Adicionar contacto» with the sender's code;
     * then by name, with the seal once verified.
     */
    @Test
    fun aMessageDestinedHereOpensAndNamesItsSender() {
        val own = Identity.ofDevice(context).create()
        val png =
            Hide.cover(fixture("sem-mensagem.png")).use { cover ->
                val me = Contact(code = own, name = "eu", isVerified = false)
                Hide.hide(MESSAGE, cover, me, Identity(MemoryIdentityStorage(secretKey("remetente")))).png
            }
        ActivityScenario.launch(MainActivity::class.java).use {
            pasteIntoExtrair("destinada-aqui.png", png)
            waitFor(hasText(MESSAGE))
            assertShown(text(R.string.unknown_sender))

            compose.onNode(button(R.string.save_as_contact)).pressInForm()
            waitFor(hasTestTag(CONTACT_CODE_TAG) and hasText(code("remetente")))
            compose.onNodeWithTag(CONTACT_NAME_TAG).performTextInput(NAME)
            compose.onNode(button(R.string.save)).performClick()
            waitFor(hasText(context.getString(R.string.from_sender, NAME)))
            compose.onNode(hasText(text(R.string.unknown_sender))).assertDoesNotExist()
        }
        val contacts = Contacts.ofDevice(context)
        contacts.setVerified(assertNotNullOf(contacts.contactWithCode(code("remetente"))), true)
        ActivityScenario.launch(MainActivity::class.java).use {
            pasteIntoExtrair("destinada-aqui.png", png)
            waitFor(hasText(context.getString(R.string.from_sender, NAME)))
            assertTrue(shown(hasContentDescription(text(R.string.verified))))
        }
    }

    /** A message destined to another identity is not for this device, with the iPhone's explanation. */
    @Test
    fun aMessageDestinedElsewhereIsNotForYou() {
        Identity.ofDevice(context).create()
        ActivityScenario.launch(MainActivity::class.java).use {
            pasteIntoExtrair("destinada.png", fixture("destinada.png"))
            waitFor(hasText(text(R.string.error_not_for_you)))
        }
    }

    private fun openOcultar() {
        compose.onNode(hasText(text(R.string.hide)) and isSelectable()).performClick()
        waitFor(button(R.string.add_contact_ellipsis))
    }

    /** The contact named [name] in Contactos; the tab comes back to it if it was left open there. */
    private fun openContact(name: String) {
        compose.onNode(hasText(text(R.string.contacts)) and isSelectable()).performClick()
        waitFor((hasText(name) and hasClickAction()) or button(R.string.rename))
        if (!shown(button(R.string.rename))) compose.onNode(hasText(name) and hasClickAction()).performClick()
        waitFor(button(R.string.rename) and !hasAnyAncestor(isDialog()))
        waitFor(hasText(name) and !hasClickAction())
    }

    /** Puts [file] on the clipboard as [name] and pastes it into Extrair. */
    private fun pasteIntoExtrair(name: String, file: ByteArray) {
        val clip = ClipData.newUri(context.contentResolver, name, served(name, file))
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
        }
        compose.onNode(hasText(text(R.string.reveal)) and isSelectable()).performClick()
        waitFor(button(R.string.paste))
        compose.waitUntil(5_000) { shown(button(R.string.paste) and SemanticsMatcher.keyNotDefined(SemanticsProperties.Disabled)) }
        compose.onNode(button(R.string.paste)).pressInForm()
    }

    /** The text field of the dialog in view, once it has opened. */
    private fun typeInDialog(): SemanticsNodeInteraction {
        val field = hasSetTextAction() and hasAnyAncestor(isDialog())
        waitFor(field)
        return compose.onNode(field)
    }

    /** Presses a row of a form by its action, as ContactsTest does: on a small screen a row may sit under a bar. */
    private fun SemanticsNodeInteraction.pressInForm(): SemanticsNodeInteraction =
        performScrollTo().performSemanticsAction(SemanticsActions.OnClick)

    /** [file] as another app would lend it, from the debug build's provider. */
    private fun served(name: String, file: ByteArray): Uri {
        val shared = File(context.cacheDir, "tests/$name").apply {
            checkNotNull(parentFile).mkdirs()
            writeBytes(file)
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.files", shared)
    }

    private fun jpeg(bitmap: Bitmap): ByteArray =
        ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()

    private val editor: SemanticsMatcher
        get() = hasSetTextAction() and hasContentDescription(text(R.string.message))

    private fun button(id: Int) = hasText(text(id)) and hasClickAction()

    private fun waitFor(matcher: SemanticsMatcher, timeout: Long = 10_000) {
        compose.waitUntil(timeout) { shown(matcher) }
    }

    private fun assertShown(text: String) {
        assertTrue("the screen does not show «$text»", shown(hasText(text)))
    }

    /** Whether a node [matcher] finds is in view now; false while no screen is, between two. */
    private fun shown(matcher: SemanticsMatcher): Boolean =
        try {
            compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        } catch (_: IllegalStateException) {
            false
        }

    private fun <T : Any> assertNotNullOf(value: T?): T {
        assertNotNull(value)
        return value!!
    }

    private fun text(id: Int, vararg arguments: Any) = context.getString(id, *arguments)

    private fun fixture(name: String): ByteArray =
        InstrumentationRegistry.getInstrumentation().context.assets.open("web/$name").use { it.readBytes() }

    private fun code(label: String): String = testIdentity(label).getString("code")

    private fun secretKey(label: String): ByteArray =
        testIdentity(label).getString("secretKey").chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    private fun testIdentity(label: String): JSONObject =
        JSONObject(String(fixture("index.json"), Charsets.UTF_8)).getJSONObject("testIdentities").getJSONObject(label)

    private companion object {
        const val NAME = "Destinatário de ensaio"
        const val NEW_NAME = "Destinatária de ensaio"
        const val MESSAGE = "Só para ti — ação, coração"
    }
}
