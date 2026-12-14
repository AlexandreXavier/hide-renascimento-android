package uk.hideapp.hide

import android.app.Activity
import android.app.Instrumentation
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.json.JSONObject
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import uk.hideapp.hide.contacts.MY_CODE_LINK_TAG
import uk.hideapp.hide.contacts.VERIFICATION_NUMBER_TAG
import uk.hideapp.hide.core.Contacts
import uk.hideapp.hide.core.Hide
import uk.hideapp.hide.core.Identity
import uk.hideapp.hide.hide.RECIPIENTS_TAG

/**
 * The Google Play screenshots, as ScreenshotUITests makes the App Store's on the iPhone: the app walked
 * through with a screenshot of each screen the store page shows. It runs only from
 * `scripts/screenshots.sh`, which clears the app, sets its language and passes `screenshotLanguage`
 * (`en-GB`, `es-ES` or `pt-PT`); any other run skips it. The PNGs go to the app's own files, in
 * `screenshots/`, named `NN-screen.png`.
 */
@RunWith(AndroidJUnit4::class)
class ScreenshotTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val language: String? = InstrumentationRegistry.getArguments().getString("screenshotLanguage")

    /** The people and the message of the screenshots, in each language, as on the iPhone. */
    private class Script(val contacts: List<String>, val message: String, val revealed: String)

    private val scripts = mapOf(
        "en-GB" to Script(
            listOf("Anna", "Tom", "Grace"),
            "Dinner at ours on Friday at 8. The door code is 4071.",
            "The key is under the blue flowerpot by the door.",
        ),
        "es-ES" to Script(
            listOf("Lucía", "Javier", "Marta"),
            "Cena en casa el viernes a las 9. El código del portal es 4071.",
            "La llave está debajo de la maceta azul, junto a la puerta.",
        ),
        "pt-PT" to Script(
            listOf("Inês", "Rui", "Marta"),
            "Jantar cá em casa na sexta às 20h. O código da porta é 4071.",
            "A chave está debaixo do vaso azul, ao lado da porta.",
        ),
    )

    private val cover by lazy { instrumentation.context.assets.open("screenshots/serra.jpg").use { it.readBytes() } }

    @Before
    fun onlyFromTheScript() {
        assumeTrue("Google Play screenshots run only from scripts/screenshots.sh", language != null)
        Intents.init()
        val chosen = Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(served("serra.jpg", cover)))
        intending(hasAction(Intent.ACTION_OPEN_DOCUMENT)).respondWith(chosen)
    }

    @After
    fun forgetThePicker() {
        if (language != null) Intents.release()
    }

    @Test
    fun theGooglePlayScreenshots() {
        val script = checkNotNull(scripts[language]) { "no script for $language" }
        // The identity and three contacts from the HIDE web's test identities, the first two verified,
        // made through the engine: the screens that make them have their own tests.
        Identity.ofDevice(context).create()
        val contacts = Contacts.ofDevice(context)
        val codes = webTestCodes()
        script.contacts.zip(listOf("destinatario", "remetente", "terceira")).forEachIndexed { index, (name, identity) ->
            val contact = contacts.add(checkNotNull(codes[identity]), name)
            if (index < 2) contacts.setVerified(contact, true)
        }

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            // The app's own resources, in the language the script gave it.
            scenario.onActivity { resources = it.resources }
            // Ocultar: the mountains as the cover, a message for the first contact.
            waitFor(hasText(text(R.string.choose_cover_prompt)))
            compose.onNode(button(R.string.files)).pressInForm()
            waitFor(hasTestTag(uk.hideapp.hide.hide.CHOSEN_IMAGE_TAG), timeout = 30_000)
            compose.onNode(hasText(text(R.string.to)) and hasClickAction()).pressInForm()
            waitFor(hasTestTag(RECIPIENTS_TAG))
            compose.onNode(hasText(script.contacts[0]) and hasAnyAncestor(hasTestTag(RECIPIENTS_TAG))).performClick()
            compose.onNode(editor).performTextInput(script.message)
            // Through the activity's window: Espresso would need the focus a system dialog can take.
            scenario.onActivity { WindowCompat.getInsetsController(it.window, it.window.decorView).hide(WindowInsetsCompat.Type.ime()) }
            shoot(1, "hide")

            compose.onNode(button(R.string.hide_message)).pressInForm()
            waitFor(button(R.string.save_to_gallery), timeout = 120_000)
            shoot(2, "hidden")

            // Extrair: an open message in the same mountains, pasted as if copied from a chat.
            val revealed = Hide.hide(script.revealed, Hide.cover(cover)).png
            instrumentation.runOnMainSync {
                val clipboard = context.getSystemService(ClipboardManager::class.java)
                clipboard.setPrimaryClip(ClipData.newUri(context.contentResolver, "serra.png", served("serra.png", revealed)))
            }
            showTab(R.string.reveal)
            waitFor(button(R.string.paste))
            compose.onNode(button(R.string.paste)).pressInForm()
            waitFor(button(R.string.copy), timeout = 60_000)
            shoot(3, "reveal")

            // Contactos: the first contact, compared; the list on a phone; the identity's code.
            showTab(R.string.contacts)
            waitFor(button(R.string.my_code))
            compose.onNode(hasText(script.contacts[0]) and hasClickAction()).performClick()
            waitFor(hasTestTag(VERIFICATION_NUMBER_TAG))
            shoot(4, "verify")
            val twoColumns = shown(hasText(text(R.string.contacts)) and isSelectable()) && !shown(backArrow)
            if (shown(backArrow)) {
                compose.onNode(backArrow).performClick()
                waitFor(button(R.string.my_code))
                shoot(5, "contacts")
            }
            compose.onNode(button(R.string.my_code)).performClick()
            waitFor(hasTestTag(MY_CODE_LINK_TAG))
            // The QR is drawn off the main thread, after the link.
            waitFor(hasContentDescription(text(R.string.my_code_qr)), timeout = 30_000)
            shoot(if (twoColumns) 5 else 6, "my-code")
        }
    }

    /** The codes of the HIDE web's test identities, by name, from the fixtures' index. */
    private fun webTestCodes(): Map<String, String> {
        val index = JSONObject(instrumentation.context.assets.open("web/index.json").use { String(it.readBytes()) })
        val identities = index.getJSONObject("testIdentities")
        return identities.keys().asSequence().mapNotNull { name -> identities.optJSONObject(name)?.let { name to it.getString("code") } }.toMap()
    }

    private fun shoot(number: Int, name: String) {
        compose.waitForIdle()
        // Let animations and the keyboard settle before the picture.
        Thread.sleep(1500)
        val directory = File(context.getExternalFilesDir(null), "screenshots").apply { mkdirs() }
        val file = File(directory, "%02d-%s.png".format(number, name))
        val screenshot = checkNotNull(instrumentation.uiAutomation.takeScreenshot()) { "no screenshot for $name" }
        file.outputStream().use { screenshot.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun showTab(title: Int) {
        compose.onNode(hasText(text(title)) and isSelectable()).performClick()
        compose.waitForIdle()
    }

    private val backArrow: SemanticsMatcher
        get() = hasContentDescription(text(R.string.back)) and hasClickAction()

    private val editor: SemanticsMatcher
        get() = hasSetTextAction() and hasContentDescription(text(R.string.message))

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

    private fun button(id: Int) = hasText(text(id)) and hasClickAction()

    private fun waitFor(matcher: SemanticsMatcher, timeout: Long = 10_000) {
        compose.waitUntil(timeout) { shown(matcher) }
    }

    private fun shown(matcher: SemanticsMatcher): Boolean =
        compose.onAllNodes(matcher).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()

    private lateinit var resources: android.content.res.Resources

    private fun text(id: Int) = resources.getString(id)
}
