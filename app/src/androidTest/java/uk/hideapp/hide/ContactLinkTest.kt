package uk.hideapp.hide

import android.app.Activity
import android.app.Instrumentation
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.core.content.FileProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import uk.hideapp.hide.contacts.CODE_PROBLEM_TAG
import uk.hideapp.hide.contacts.CONTACT_CODE_TAG
import uk.hideapp.hide.contacts.CONTACT_NAME_TAG
import uk.hideapp.hide.core.Contacts

/**
 * A contact link, as ContactLinkUITests of the iPhone: Contactos opens with the code filled in and
 * asks only for a name, while Ocultar keeps what it had; a broken code is explained. And, as the
 * system routes a tapped link, only contact links come to the app, and only from Android 15.
 */
@RunWith(AndroidJUnit4::class)
class ContactLinkTest {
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

    /** Only the link's contact is removed, never anybody else. */
    @Before
    @After
    fun removeTheLinksContact() {
        val contacts = Contacts.ofDevice(context)
        contacts.contactWithCode(CODE)?.let(contacts::remove)
    }

    @Test
    fun aLinkOpensContactosWithTheCodeAndKeepsWhatOcultarHad() {
        ActivityScenario.launch(MainActivity::class.java).use {
            // Half-way through Ocultar: a cover open and a message being written.
            waitFor(hasText(text(R.string.choose_cover_prompt)))
            compose.onNode(button(R.string.files)).pressInForm()
            val size = text(R.string.pixel_size, formatCount(1280), formatCount(960))
            waitFor(hasText(size), timeout = 30_000)
            compose.onNode(editor).performTextInput(DRAFT)

            // Tapped in another app, the link comes to the app already open.
            val link = "https://app.hideapp.uk/#contacto=$CODE"
            context.startActivity(opening(link))
            waitFor(hasTestTag(CONTACT_CODE_TAG) and hasText(link), timeout = 20_000)
            assertFalse("a valid code was refused", shown(hasTestTag(CODE_PROBLEM_TAG)))

            compose.onNodeWithTag(CONTACT_NAME_TAG).performTextInput(NAME)
            compose.onNode(button(R.string.save)).performClick()
            waitFor(hasText(NAME) and hasClickAction())
            assertEquals(NAME, Contacts.ofDevice(context).contactWithCode(CODE)?.name)

            // Back in Ocultar, the cover and the message are where they were.
            compose.onNode(hasText(text(R.string.hide)) and isSelectable()).performClick()
            waitFor(editor and hasText(DRAFT))
            assertTrue("the cover was lost", shown(hasText(size)))
        }
    }

    @Test
    fun aLinkWithoutAValidCodeIsExplained() {
        // Opening the app afresh: what is checked here is the explanation.
        ActivityScenario.launch<MainActivity>(opening("https://app.hideapp.uk/#contacto=npub1nada")).use {
            waitFor(hasTestTag(CODE_PROBLEM_TAG), timeout = 20_000)
            assertTrue(shown(hasTestTag(CODE_PROBLEM_TAG) and hasText(text(R.string.error_invalid_code))))
            assertTrue("there is no name yet", shown(button(R.string.save) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Disabled)))
            compose.onNode(button(R.string.cancel)).performClick()
            compose.waitUntil(10_000) { !shown(hasTestTag(CONTACT_CODE_TAG)) }
            assertTrue("Contactos is not in view", shown(button(R.string.add_contact)))
        }
    }

    /**
     * As the system routes a link tapped in a browser: from Android 15 a contact link comes to the
     * app, broken code or not, and no other link of the HIDE web does; before it, none does, and the
     * HIDE web opens them all (ADR-0004).
     */
    @Test
    fun onlyContactLinksComeToTheAppAndOnlyFromAndroid15() {
        val fromAndroid15 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM
        for (link in listOf("https://app.hideapp.uk/#contacto=$CODE", "https://app.hideapp.uk/#contacto=npub1nada")) {
            assertEquals(link, fromAndroid15, comesToTheApp(link))
        }
        for (link in listOf(
            "https://app.hideapp.uk/",
            "https://app.hideapp.uk/#ocultar",
            "https://app.hideapp.uk/?contacto=$CODE",
            "http://app.hideapp.uk/#contacto=$CODE",
            "https://hideapp.uk/#contacto=$CODE",
        )) {
            assertFalse(link, comesToTheApp(link))
        }
    }

    /** Whether a browser handing [link] on would find an activity of the app for it. */
    private fun comesToTheApp(link: String): Boolean =
        Intent(Intent.ACTION_VIEW, Uri.parse(link))
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .setPackage(context.packageName)
            .let { context.packageManager.queryIntentActivities(it, 0).isNotEmpty() }

    /** [link] handed to the app as the system hands it a link that was tapped. */
    private fun opening(link: String): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(link))
            .setComponent(ComponentName(context, MainActivity::class.java))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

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

    /** Whether a node [matcher] finds is in view now; false while no screen is, between two. */
    private fun shown(matcher: SemanticsMatcher): Boolean =
        try {
            compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        } catch (_: IllegalStateException) {
            false
        }

    private fun text(id: Int, vararg arguments: Any) = context.getString(id, *arguments)

    private companion object {
        /** The example code of NIP-19, which none of the HIDE web's test identities uses, as on the iPhone. */
        const val CODE = "npub10elfcs4fr0l0r8af98jlmgdh9c8tcxjvz9qkw038js35mp4dma8qzvjptg"
        const val NAME = "Contacto da ligação"
        const val DRAFT = "Ainda a escrever"
    }
}
