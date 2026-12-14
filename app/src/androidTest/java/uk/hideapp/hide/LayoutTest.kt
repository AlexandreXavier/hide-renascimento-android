package uk.hideapp.hide

import android.app.Activity
import android.app.Instrumentation
import android.app.UiAutomation
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.Display
import android.view.Surface
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.toSize
import androidx.core.content.FileProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import uk.hideapp.hide.core.Contacts
import uk.hideapp.hide.hide.CHOSEN_IMAGE_TAG
import uk.hideapp.hide.hide.RECIPIENTS_TAG

/**
 * The same screens on the width they have, as LayoutUITests of the iPhone: two columns and a rail
 * from 600 dp, as on an iPad, and one column and the bar below it, as on a phone; and nothing lost
 * when the device is turned, or a foldable folded or opened, half-way through Ocultar.
 *
 * A phone turned on its side is wider than 600 dp, so it has the two columns too: each test turns
 * the device both ways, and checks what the width of the window calls for.
 */
@RunWith(AndroidJUnit4::class)
class LayoutTest {
    // The v2 rule, as in ContactsTest: effects resume on the test's dispatcher, not on the engine's thread.
    @get:Rule val compose = createEmptyComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val density = context.resources.displayMetrics.density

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

    /** The device as it was: upright, and turning by itself again. */
    @After
    fun standUp() {
        instrumentation.uiAutomation.setRotation(UiAutomation.ROTATION_FREEZE_0)
        instrumentation.uiAutomation.setRotation(UiAutomation.ROTATION_UNFREEZE)
    }

    /** Only the test's contact is removed, never anybody else. */
    @Before
    @After
    fun removeTheTestContact() {
        val contacts = Contacts.ofDevice(context)
        contacts.contactWithCode(CODE)?.let(contacts::remove)
    }

    @Test
    fun everyScreenUsesTheWidthItHas() {
        ActivityScenario.launch(MainActivity::class.java).use {
            for (rotation in listOf(UiAutomation.ROTATION_FREEZE_0, UiAutomation.ROTATION_FREEZE_90)) {
                turn(rotation)
                val twoColumns = windowWidth() >= 600

                showTab(R.string.hide)
                waitFor(editor)
                assertPlaced(button(R.string.photos), before = editor, twoColumns)
                // The rail at the side, before the screen; the bar under it. The form's first row, as the
                // rest of the form may scroll under the bar on a small screen.
                val tab = hasText(text(R.string.hide)) and isSelectable()
                if (twoColumns) assertPlaced(tab, before = button(R.string.photos), true) else assertPlaced(button(R.string.photos), before = tab, false)

                showTab(R.string.reveal)
                val prompt = hasText(text(R.string.choose_image_to_reveal))
                waitFor(prompt)
                if (twoColumns) assertPlaced(button(R.string.photos), before = prompt, true) else assertPlaced(prompt, before = button(R.string.photos), false)

                showTab(R.string.contacts)
                waitFor(button(R.string.add_contact))
                val nothingChosen = hasText(text(R.string.choose_contact_prompt))
                if (twoColumns) {
                    assertPlaced(button(R.string.add_contact), before = nothingChosen, true)
                } else {
                    assertFalse("a phone has no second column", shown(nothingChosen))
                }
            }
        }
    }

    @Test
    fun turningTheDeviceInOcultarKeepsTheImageTheTextAndTheRecipient() {
        Contacts.ofDevice(context).add(CODE, NAME)
        ActivityScenario.launch(MainActivity::class.java).use {
            writeToTheTestContact()
            for (rotation in listOf(UiAutomation.ROTATION_FREEZE_90, UiAutomation.ROTATION_FREEZE_0)) {
                turn(rotation)
                assertOcultarKept("turning to $rotation")
            }
        }
    }

    /**
     * Folding and unfolding a foldable, as the window sees it: the screen of a Pixel Fold, open
     * (wider than 600 dp) and closed (narrower), half-way through Ocultar.
     */
    @Test
    fun foldingAndUnfoldingInOcultarKeepsTheImageTheTextAndTheRecipient() {
        Contacts.ofDevice(context).add(CODE, NAME)
        turn(UiAutomation.ROTATION_FREEZE_0)
        ActivityScenario.launch(MainActivity::class.java).use {
            writeToTheTestContact()
            for ((screen, open) in listOf(UNFOLDED to true, FOLDED to false, UNFOLDED to true)) {
                resize(screen)
                assertEquals("the window of the ${if (open) "open" else "closed"} fold, ${windowSize()} dp", open, windowWidth() >= 600)
                assertOcultarKept(if (open) "unfolding" else "folding")
            }
        }
    }

    /** The test's cover, a text and the test's contact as recipient, chosen in Ocultar. */
    private fun writeToTheTestContact() {
        waitFor(hasText(text(R.string.choose_cover_prompt)))
        compose.onNode(button(R.string.files)).pressInForm()
        waitFor(coverSize, timeout = 30_000)
        compose.onNode(editor).performTextInput(TEXT)
        compose.onNode(hasText(text(R.string.to)) and hasClickAction()).pressInForm()
        waitFor(hasTestTag(RECIPIENTS_TAG))
        compose.onNode(hasText(NAME) and hasAnyAncestor(hasTestTag(RECIPIENTS_TAG))).performClick()
        waitFor(addressed)
    }

    /** What [writeToTheTestContact] chose is all still there after [change], at the size the width calls for. */
    private fun assertOcultarKept(change: String) {
        waitFor(coverSize)
        assertTrue("the text was lost on $change", shown(editor and hasText(TEXT)))
        assertTrue("the recipient was lost on $change", shown(addressed))
        assertTrue(
            "«Ocultar mensagem» is off after $change",
            shown(button(R.string.hide_message) and SemanticsMatcher.keyNotDefined(SemanticsProperties.Disabled)),
        )
        assertChosenImageSize(twoColumns = windowWidth() >= 600)
    }

    private val coverSize get() = hasText(text(R.string.pixel_size, formatCount(1280), formatCount(960)))

    private val addressed get() = hasText(text(R.string.addressed_only_recipient, NAME))

    /** The cover is 64 dp square in a row, or as wide as it can be in its own column, at most 360 dp high. */
    private fun assertChosenImageSize(twoColumns: Boolean) {
        // Its own size, not what the screen shows of it: in a short window it may be scrolled part-way off.
        val image = compose.onNode(hasTestTag(CHOSEN_IMAGE_TAG)).fetchSemanticsNode().size
        val (width, height) = image.width / density to image.height / density
        if (twoColumns) {
            assertTrue("the image is $height dp high", height in 64.5f..360.5f)
            assertEquals("the image is not whole: $width × $height dp", 4f / 3, width / height, 0.02f)
        } else {
            assertEquals(64f, width, 0.5f)
            assertEquals(64f, height, 0.5f)
        }
    }

    /** Turns the device, and waits for the window to have turned with it, if it was not that way already. */
    private fun turn(rotation: Int) {
        val wanted = if (rotation == UiAutomation.ROTATION_FREEZE_90) Surface.ROTATION_90 else Surface.ROTATION_0
        val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val turned = display.rotation != wanted
        val before = windowSize()
        instrumentation.uiAutomation.setRotation(rotation)
        // The screen first, without waiting on the app: a turn the system never makes fails here, and
        // does not leave the test waiting for a frame that will not come.
        val deadline = SystemClock.uptimeMillis() + 10_000
        while (display.rotation != wanted) {
            assertTrue("the screen did not turn to $wanted", SystemClock.uptimeMillis() < deadline)
            SystemClock.sleep(100)
        }
        if (turned) compose.waitUntil(10_000) { windowSize().let { it != before && it.first > 0 } }
        compose.waitForIdle()
    }

    /**
     * Gives the screen the size [dp] has at this device's density, as a foldable's screen changes when it
     * folds, and waits for the window to follow. In dp, not pixels: the emulators differ in density.
     */
    private fun resize(dp: Pair<Int, Int>) {
        shell("wm size ${(dp.first * density).roundToInt()}x${(dp.second * density).roundToInt()}")
        // A screen that changes shape may turn with it, frozen or not, as the CI's emulator does: held
        // upright again, as a foldable is held when it opens or closes.
        val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        shell("wm user-rotation lock ${Surface.ROTATION_0}")
        instrumentation.uiAutomation.setRotation(UiAutomation.ROTATION_FREEZE_0)
        // Until the window has the new width, not only another one: on a slow emulator it passes through
        // other sizes on the way. Its window covers the screen, edge to edge.
        try {
            compose.waitUntil(30_000) { display.rotation == Surface.ROTATION_0 && abs(windowWidth() - dp.first) < 2 }
        } catch (_: ComposeTimeoutException) {
            throw AssertionError(
                "the window is ${windowSize()} dp at rotation ${display.rotation}, not ${dp.first} dp wide, " +
                    "after wm size ${dp.first}x${dp.second} dp",
            )
        }
        compose.waitForIdle()
    }

    /** The screen as it was. */
    @After
    fun unfoldTheScreen() {
        shell("wm size reset")
    }

    private fun shell(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes() }
    }

    /** The window's size in dp, as the app's root has it; nothing yet while it is made again. */
    private fun windowSize(): Pair<Float, Float> =
        try {
            val root = compose.onNode(isRoot()).fetchSemanticsNode().size
            root.width / density to root.height / density
        } catch (_: AssertionError) {
            0f to 0f
        } catch (_: IllegalStateException) {
            0f to 0f
        }

    private fun windowWidth(): Float = windowSize().first

    private fun showTab(title: Int) {
        compose.onNode(hasText(text(title)) and isSelectable()).performClick()
        compose.waitForIdle()
    }

    /** Side by side where there are two columns, one under the other where there is one. */
    private fun assertPlaced(first: SemanticsMatcher, before: SemanticsMatcher, twoColumns: Boolean) {
        waitFor(first)
        waitFor(before)
        val (a, b) = bounds(first) to bounds(before)
        if (twoColumns) {
            assertTrue("expected two columns: $a and $b", a.right <= b.left)
        } else {
            assertTrue("expected one column: $a and $b", a.bottom <= b.top)
        }
    }

    /** Where it is laid out, not what the window shows of it: on a small screen it may be below the fold. */
    private fun bounds(matcher: SemanticsMatcher): Rect =
        compose.onNode(matcher).fetchSemanticsNode().let { Rect(it.positionInWindow, it.size.toSize()) }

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

    /** Whether exactly one node [matcher] finds is in view now; false while no screen is, between two. */
    private fun shown(matcher: SemanticsMatcher): Boolean =
        try {
            compose.onAllNodes(matcher).fetchSemanticsNodes().size == 1
        } catch (_: IllegalStateException) {
            false
        }

    private fun text(id: Int, vararg arguments: Any) = context.getString(id, *arguments)

    private companion object {
        /** The example code of NIP-19, which none of the HIDE web's test identities uses, as on the iPhone. */
        const val CODE = "npub10elfcs4fr0l0r8af98jlmgdh9c8tcxjvz9qkw038js35mp4dma8qzvjptg"
        const val NAME = "Pessoa de ensaio ao rodar"
        const val TEXT = "Não se perde ao rodar"

        /** The screen of a Pixel Fold, open and closed, in dp: 2208×1840 and 1080×2092 pixels at 420 dpi. */
        val UNFOLDED = 841 to 701
        val FOLDED = 411 to 797
    }
}
