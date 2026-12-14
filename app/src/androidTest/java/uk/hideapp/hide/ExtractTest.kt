package uk.hideapp.hide

import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.printToLog
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertEquals
import androidx.lifecycle.viewmodel.compose.viewModel
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import uk.hideapp.hide.extract.ExtractScreen
import uk.hideapp.hide.theme.HideTheme

/**
 * Extrair from the outside, as ExtractUITests of the iPhone: an image written by the HIDE web is put
 * on the clipboard, pasted into the app, and the screen must show what the web hid.
 */
@RunWith(AndroidJUnit4::class)
class ExtractTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val clipboard
        get() = compose.activity.getSystemService(ClipboardManager::class.java)

    @Test
    fun anOpenMessageFromTheWebIsShownExactly() {
        pasteIntoExtrair("aberta.png")
        assertShown("Mensagem aberta — ação, coração 🌿\nsegunda linha")
        compose.onNode(button(R.string.copy)).assertExists()
        compose.onNode(button(R.string.share_text)).assertExists()
    }

    @Test
    fun anImageReencodedAsJpegStillGivesItsMessage() {
        pasteIntoExtrair("aberta-recomprimida.jpg")
        assertShown("Sobrevive ao JPEG — ação 🌿")
    }

    @Test
    fun aJpegTurnedByItsExifIsReadAsItIsSeen() {
        pasteIntoExtrair("aberta-orientacao-exif.jpg")
        assertShown("Lida como é vista — ação 🌿")
    }

    @Test
    fun anImageWithNoMessageSaysSo() {
        pasteIntoExtrair("sem-mensagem.png")
        assertShown(text(R.string.error_no_payload))
    }

    @Test
    fun aChangedImageSaysItsMessageIsDamaged() {
        pasteIntoExtrair("aberta-alterada.png")
        assertShown(text(R.string.error_corrupt_payload))
    }

    @Test
    fun aMessageDestinedToSomeoneElseSaysItIsNotForYou() {
        // Destined to one of the web's test identities, which no device has.
        pasteIntoExtrair("destinada.png")
        // The whole text, which also explains the case of an identity created anew.
        assertShown(text(R.string.error_not_for_you))
        compose.onNode(button(R.string.copy)).assertDoesNotExist()
    }

    @Test
    fun aPasswordProtectedImageExplainsWhereItOpens() {
        pasteIntoExtrair("palavra-passe-dct-v1.png")
        assertShown(text(R.string.error_password_required))
    }

    @Test
    fun aFileThatIsNeitherPngNorJpegAsksForOne() {
        pasteIntoExtrair("imagem.png", "GIF89a".toByteArray() + ByteArray(64))
        assertShown(text(R.string.error_unsupported_image))
    }

    @Test
    fun anImageOverTwentyMegabytesIsTooLarge() {
        pasteIntoExtrair("grande.png", fixture("aberta.png").copyOf(20 * 1024 * 1024 + 1))
        assertShown(text(R.string.error_image_too_large))
    }

    @Test
    fun pasteIsOnlyEnabledWithAnImageOnTheClipboard() {
        onMainThread { clipboard.setPrimaryClip(ClipData.newPlainText("", "Um texto, não uma imagem")) }
        compose.setContent { HideTheme { ExtractScreen(viewModel()) } }
        compose.onNode(button(R.string.paste)).assertIsNotEnabled()
        onMainThread { clipboard.setPrimaryClip(imageClip("aberta.png", fixture("aberta.png"))) }
        // The system tells the app of the new clip a moment later.
        compose.waitUntil(5_000) { compose.onAllNodes(button(R.string.paste) and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun copyingTheMessageSaysCopiedAndMarksItSensitive() {
        pasteIntoExtrair("aberta.png")
        assertShown("Mensagem aberta — ação, coração 🌿\nsegunda linha")
        compose.onNode(button(R.string.copy)).performClick()
        compose.onNode(button(R.string.copied)).assertExists()
        val (copied, sensitive) =
            onMainThread {
                val clip = clipboard.primaryClip!!
                clip.getItemAt(0).text.toString() to clip.description.extras?.getBoolean("android.content.extra.IS_SENSITIVE")
            }
        assertEquals("Mensagem aberta — ação, coração 🌿\nsegunda linha", copied)
        assertEquals(true, sensitive)
    }

    /** Puts [file] on the clipboard as [name] and pastes it into Extrair. */
    private fun pasteIntoExtrair(name: String, file: ByteArray = fixture(name)) {
        onMainThread { clipboard.setPrimaryClip(imageClip(name, file)) }
        compose.setContent { HideTheme { ExtractScreen(viewModel()) } }
        compose.onNode(button(R.string.paste)).assertIsEnabled().performClick()
    }

    /** A clip with [file] as [name], served by the debug build's provider as another app's would be. */
    private fun imageClip(name: String, file: ByteArray): ClipData {
        val context = compose.activity
        val shared = File(context.cacheDir, "tests/$name").apply {
            parentFile!!.mkdirs()
            writeBytes(file)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", shared)
        return ClipData.newUri(context.contentResolver, name, uri)
    }

    private fun assertShown(text: String) {
        try {
            compose.waitUntil(10_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
        } catch (timeout: Throwable) {
            compose.onRoot().printToLog("ExtractTest")
            throw AssertionError("the screen never showed «$text»", timeout)
        }
    }

    private fun fixture(name: String): ByteArray =
        InstrumentationRegistry.getInstrumentation().context.assets.open("web/$name").use { it.readBytes() }

    private fun text(id: Int) = compose.activity.getString(id)

    private fun button(id: Int) = hasText(text(id)) and hasClickAction()

    private fun <T> onMainThread(work: () -> T): T {
        var result: Result<T>? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync { result = runCatching(work) }
        return result!!.getOrThrow()
    }
}
