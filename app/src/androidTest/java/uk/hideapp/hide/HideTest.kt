package uk.hideapp.hide

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.content.IntentSender
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.printToLog
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import uk.hideapp.hide.hide.ShareChosenReceiver

/**
 * Ocultar from the outside, as HideUITests and StartOverUITests of the iPhone: a cover chosen in
 * Ficheiros, a message typed in, and the result screen that only appears once the image written was
 * checked; then what leaving it does, before and after the image has left the app.
 *
 * The system's document picker is answered with a file of the test, so the app reads it as it
 * reads any other app's file. The app runs in its own activity, edge to edge as it opens.
 */
@RunWith(AndroidJUnit4::class)
class HideTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    /** What HideUITests hides. */
    private val message = "Olá do Android — ação, coração"

    @Before
    fun answerThePickers() {
        Intents.init()
        // A photo larger than 1280 px, which is reduced.
        val photo = Bitmap.createBitmap(2000, 1500, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(143, 191, 180)) }
        val chosen = Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(served("capa.jpg", jpeg(photo))))
        intending(hasAction(Intent.ACTION_OPEN_DOCUMENT)).respondWith(chosen)
        // The share sheet is not opened: what it is given is checked instead.
        intending(hasAction(Intent.ACTION_CHOOSER)).respondWith(Instrumentation.ActivityResult(Activity.RESULT_OK, null))
    }

    @After
    fun forgetThePickers() {
        Intents.release()
    }

    @After
    fun removeWhatWasSaved() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        // From Android 10 the app sees only its own images in the gallery.
        val resolver = InstrumentationRegistry.getInstrumentation().targetContext.contentResolver
        resolver.delete(
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
            "${MediaStore.Images.Media.DISPLAY_NAME} LIKE ?",
            arrayOf("${text(R.string.image_file_name)}%"),
        )
    }

    @Test
    fun aMessageIsHiddenInAPhotoFromFiles() {
        openOcultar()
        assertShown(text(R.string.choose_cover_for_space))
        chooseCover()
        // Reduced, and the screen says from what size.
        assertShown(text(R.string.pixel_size, 1280, 960))
        assertShown(text(R.string.reduced_from, 2000, 1500))
        assertShown(text(R.string.write_message_capacity, roomOf(1280, 960)))

        compose.onNode(button(R.string.hide_message)).performScrollTo().assertIsNotEnabled()
        compose.onNode(editor).performTextInput(message)
        val bytes = message.toByteArray(Charsets.UTF_8).size
        assertShown(text(R.string.bytes_of_capacity, bytes, roomOf(1280, 960)))
        putTheKeyboardAway()

        compose.onNode(button(R.string.hide_message)).performScrollTo().assertIsEnabled().performClick()
        assertShown(text(R.string.save_to_gallery), timeout = 120_000)
        compose.onNode(button(R.string.share)).assertExists()
        compose.onNode(hasText(text(R.string.hidden_message))).assertExists()
        compose.onNode(button(R.string.new_message)).assertDoesNotExist()
    }

    @Test
    fun theSpaceLineSaysWhenTheMessageIsTooLong() {
        openOcultar()
        chooseCover()
        val room = roomOf(1280, 960)
        assertShown(text(R.string.write_message_capacity, room))
        compose.onNode(editor).performTextInput("ç".repeat(room / 2 + 1))
        val bytes = (room / 2 + 1) * 2
        assertShown(text(R.string.bytes_too_many, bytes, room, bytes - room))
        compose.onNode(button(R.string.hide_message)).performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun sharingSendsTheFileAloneAndAChosenDestinationAllowsANewMessage() {
        hideAMessage()
        compose.onNode(button(R.string.share)).performScrollTo().performClick()

        val chooser = Intents.getIntents().last { it.action == Intent.ACTION_CHOOSER }
        // Android 15 and later name the extra for the result of the whole choice.
        val sender =
            IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_CHOSEN_COMPONENT_INTENT_SENDER, IntentSender::class.java)
                ?: IntentCompat.getParcelableExtra(chooser, "android.intent.extra.CHOOSER_RESULT_INTENT_SENDER", IntentSender::class.java)
        assertNotNull("the share sheet is not told to say the destination", sender)
        val send = checkNotNull(IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java))
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("image/png", send.type)
        assertNull("text goes with the image", send.getStringExtra(Intent.EXTRA_TEXT))
        val uri = checkNotNull(IntentCompat.getParcelableExtra(send, Intent.EXTRA_STREAM, Uri::class.java))
        assertEquals("${text(R.string.image_file_name)}.png", uri.lastPathSegment)
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)

        // Nothing has left the app until a destination is chosen.
        compose.onNode(button(R.string.new_message)).assertDoesNotExist()
        // What the share sheet does once a destination is chosen; called here, as the broadcast
        // queue may hold a broadcast for seconds.
        assertEquals(compose.activity.packageName, sender?.creatorPackage)
        onMainThread { ShareChosenReceiver().onReceive(compose.activity, Intent()) }
        assertShown(text(R.string.new_message))
    }

    @Test
    fun novaMensagemAfterSavingStartsFromNothing() {
        hideAMessage()
        compose.onNode(button(R.string.new_message)).assertDoesNotExist()

        save()
        compose.onNode(button(R.string.new_message)).performScrollTo().performClick()

        assertOcultarIsEmpty()
    }

    @Test
    fun backBeforeTheImageLeavesKeepsTheMessageAndAfterwardsStartsOver() {
        hideAMessage()

        // Back without saving or sharing: still the work in progress.
        back()
        assertShown(text(R.string.hide_message))
        compose.onNode(editor).assertTextEquals(message)
        assertShown(text(R.string.pixel_size, 1280, 960))

        // Hidden again and saved: now back is a new message.
        compose.onNode(button(R.string.hide_message)).performScrollTo().performClick()
        assertShown(text(R.string.save_to_gallery), timeout = 120_000)
        save()
        back()

        assertOcultarIsEmpty()
    }

    @Test
    fun theMessageBeingWrittenStaysAboveTheKeyboard() {
        openOcultar()
        chooseCover()
        compose.onNode(editor).performClick()
        compose.onNode(editor).performTextInput((1..14).joinToString("\n") { "Linha $it da mensagem" })
        compose.waitForIdle()

        val view = compose.activity.window.decorView
        val keyboard = { onMainThread { ViewCompat.getRootWindowInsets(view)?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0 } }
        // A device with a hardware keyboard shows none on the screen.
        try {
            compose.waitUntil(5_000) { keyboard() > 0 }
        } catch (_: Throwable) {
            assumeTrue("no keyboard on the screen", false)
        }
        // Once the keyboard has risen, the box is moved above it.
        val covered = { view.height - keyboard() }
        val box = { compose.onNode(editor).fetchSemanticsNode().boundsInWindow }
        try {
            compose.waitUntil(5_000) { box().bottom <= covered() + 1 && box().top >= 0 }
        } catch (_: Throwable) {
            throw AssertionError("the message box ${box()} is not above the keyboard, which starts at ${covered()}")
        }
    }

    /** Ocultar with a cover from Ficheiros and an open message, up to the result's screen. */
    private fun hideAMessage() {
        openOcultar()
        chooseCover()
        compose.onNode(editor).performTextInput(message)
        putTheKeyboardAway()
        compose.onNode(button(R.string.hide_message)).performScrollTo().assertIsEnabled().performClick()
        assertShown(text(R.string.save_to_gallery), timeout = 120_000)
    }

    /** As «OK» over the iPhone's keyboard: nothing moves under the next tap. */
    private fun putTheKeyboardAway() {
        closeSoftKeyboard()
        compose.waitForIdle()
    }

    /** «Guardar na galeria», which needs no permission from Android 10. */
    private fun save() {
        assumeTrue("saving asks for a permission before Android 10", Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        compose.onNode(button(R.string.save_to_gallery)).performScrollTo().performClick()
        assertShown(text(R.string.saved_to_gallery), timeout = 20_000)
        assertShown(text(R.string.new_message))
    }

    /** Ocultar as the app opens: no cover, no message, anyone as the recipient. */
    private fun assertOcultarIsEmpty() {
        assertShown(text(R.string.choose_cover_prompt))
        compose.onNode(editor).assertTextEquals("")
        assertShown(text(R.string.anyone))
        // And no copy of the image left on the device.
        val written = File(compose.activity.cacheDir, "ocultadas")
        compose.waitUntil(5_000) { written.listFiles().isNullOrEmpty() }
    }

    /** The app as it opens, on Ocultar. */
    private fun openOcultar() {
        assertShown(text(R.string.choose_cover_prompt))
    }

    private fun chooseCover() {
        compose.onNode(button(R.string.files)).performScrollTo().performClick()
        assertShown(text(R.string.pixel_size, 1280, 960), timeout = 30_000)
    }

    private fun back() {
        compose.onNode(hasContentDescription(text(R.string.back)) and hasClickAction()).performClick()
    }

    private val editor: SemanticsMatcher
        get() = hasSetTextAction() and hasContentDescription(text(R.string.message))

    /** The open capacity of a cover of [width] × [height]: a bit a block, less the 22 bytes of headers. */
    private fun roomOf(width: Int, height: Int) = (width / 8) * (height / 8) / 8 - 22

    private fun assertShown(text: String, timeout: Long = 10_000) {
        try {
            compose.waitUntil(timeout) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
        } catch (failure: Throwable) {
            compose.onRoot().printToLog("HideTest")
            throw AssertionError("the screen never showed «$text»", failure)
        }
    }

    /** [file] as another app would lend it, from the debug build's provider. */
    private fun served(name: String, file: ByteArray): Uri {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val shared = File(context.cacheDir, "tests/$name").apply {
            checkNotNull(parentFile).mkdirs()
            writeBytes(file)
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.files", shared)
    }

    private fun jpeg(bitmap: Bitmap): ByteArray =
        ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()

    /** The text [id] with [numbers] written as the app writes them. */
    private fun text(id: Int, vararg numbers: Int): String =
        compose.activity.getString(id, *numbers.map { formatCount(it) }.toTypedArray())

    private fun button(id: Int) = hasText(text(id)) and hasClickAction()

    private fun <T> onMainThread(work: () -> T): T {
        var result: Result<T>? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync { result = runCatching(work) }
        return result!!.getOrThrow()
    }
}
