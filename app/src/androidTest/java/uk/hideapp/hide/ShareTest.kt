package uk.hideapp.hide

import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.printToLog
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import uk.hideapp.hide.core.Contact
import uk.hideapp.hide.core.ExtractedMessage
import uk.hideapp.hide.extract.ExtractModel
import uk.hideapp.hide.share.SHARED_MESSAGE_TAG
import uk.hideapp.hide.share.ShareActivity
import uk.hideapp.hide.share.SharedImageDialog
import uk.hideapp.hide.theme.HideTheme

/**
 * «Partilhar → HIDE» from the outside, as ShareExtensionUITests of the iPhone: an image lent to HIDE
 * the way the system's share sheet lends it, by another app that stays underneath, and the dialog
 * that shows what the image carries. The share sheet itself is the system's, so the intent it would
 * deliver is sent straight to the dialog; what the share sheet offers HIDE for is asked of Android.
 */
@RunWith(AndroidJUnit4::class)
class ShareTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val scenarios = mutableListOf<ActivityScenario<*>>()

    @After
    fun closeTheApps() {
        scenarios.forEach { it.close() }
    }

    @Test
    fun anImageSharedToHideShowsItsMessageAndFecharGoesBack() {
        // The app that shares: the app itself, as on the iPhone, which stays underneath the dialog.
        val underneath = launch(Intent(context, MainActivity::class.java))
        assertShown(text(R.string.choose_cover_prompt))
        val before = writtenFiles()

        // Started from the app underneath, as the share sheet starts it from the app sharing.
        val shared = shareIntent(served("aberta.png", fixture("aberta.png")))
        underneath.onActivity { activity -> activity.startActivity(shared) }
        val message = "Mensagem aberta — ação, coração 🌿\nsegunda linha"
        assertShownTagged(message)
        compose.onNode(hasText(text(R.string.app_name))).assertExists()

        compose.onNode(button(R.string.copy)).performClick()
        assertShown(text(R.string.copied))
        val clip = context.getSystemService(ClipboardManager::class.java).primaryClip
        assertEquals(message, clip?.getItemAt(0)?.text?.toString())
        assertEquals("the dialog wrote a file", before, writtenFiles())

        compose.onNode(button(R.string.close)).performClick()
        compose.waitUntil(10_000) { shownNow { compose.onAllNodesWithTag(SHARED_MESSAGE_TAG, useUnmergedTree = true).fetchSemanticsNodes().isEmpty() } }
        compose.waitUntil(10_000) { underneath.state == Lifecycle.State.RESUMED }
        assertShown(text(R.string.choose_cover_prompt))
    }

    @Test
    fun anImageWithNoMessageSaysSo() {
        launch(shareIntent(served("sem-mensagem.png", fixture("sem-mensagem.png"))))
        assertShown(text(R.string.error_no_payload))
        compose.onNode(button(R.string.copy)).assertDoesNotExist()
    }

    @Test
    fun aShareWithNoImageSaysItCouldNotBeRead() {
        launch(Intent(Intent.ACTION_SEND).setType("image/png").setClass(context, ShareActivity::class.java))
        assertShown(text(R.string.error_invalid_image))
    }

    @Test
    fun aFilePathIsNotReadEvenWhenItIsTheAppsOwn() {
        val own = File(context.cacheDir, "tests/aberta.png").apply {
            checkNotNull(parentFile).mkdirs()
            writeBytes(fixture("aberta.png"))
        }
        launch(shareIntent(Uri.fromFile(own)))
        assertShown(text(R.string.error_invalid_image))
    }

    @Test
    fun hideIsOfferedForOneImageAndNotForTwo() {
        val packages = context.packageManager
        val one = Intent(Intent.ACTION_SEND).setType("image/jpeg").setPackage(context.packageName)
        val ours = packages.queryIntentActivities(one, PackageManager.MATCH_DEFAULT_ONLY).map { it.activityInfo.name }
        assertEquals(listOf(ShareActivity::class.java.name), ours)

        val two = Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/jpeg").setPackage(context.packageName)
        assertTrue(packages.queryIntentActivities(two, PackageManager.MATCH_DEFAULT_ONLY).isEmpty())
        // Nor for text, which is not an image.
        val text = Intent(Intent.ACTION_SEND).setType("text/plain").setPackage(context.packageName)
        assertTrue(packages.queryIntentActivities(text, PackageManager.MATCH_DEFAULT_ONLY).isEmpty())
    }

    @Test
    fun aDestinedMessageNamesItsSenderAsUnknownWithTheHintToSaveIt() {
        // The sender is not among the contacts.
        show(ExtractedMessage("Só para ti", ExtractedMessage.Kind.Addressed, senderCode = "npub1remetente"))
        assertShownTagged("Só para ti")
        assertShown(text(R.string.unknown_sender))
        assertShown(text(R.string.save_sender_in_app))
    }

    @Test
    fun aDestinedMessageFromAContactNamesItsSender() {
        val sender = Contact(code = "npub1remetente", name = "Ana", isVerified = true)
        show(ExtractedMessage("Só para ti", ExtractedMessage.Kind.Addressed, senderCode = sender.code), listOf(sender))
        assertShownTagged("Só para ti")
        assertShown(context.getString(R.string.from_sender, "Ana"))
        assertTrue(compose.onAllNodes(hasContentDescription(text(R.string.verified))).fetchSemanticsNodes().isNotEmpty())
        compose.onNode(hasText(text(R.string.unknown_sender))).assertDoesNotExist()
        compose.onNode(hasText(text(R.string.save_sender_in_app))).assertDoesNotExist()
    }

    @Test
    fun anOpenMessageNamesNobody() {
        show(ExtractedMessage("Para todos", ExtractedMessage.Kind.Open, senderCode = null))
        assertShownTagged("Para todos")
        compose.onNode(hasText(text(R.string.unknown_sender))).assertDoesNotExist()
        compose.onNode(hasText(text(R.string.save_sender_in_app))).assertDoesNotExist()
    }

    /** What the share sheet hands HIDE once chosen: the image alone, lent for reading. */
    private fun shareIntent(image: Uri): Intent =
        Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, image)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .setComponent(ComponentName(context, ShareActivity::class.java))

    private fun show(message: ExtractedMessage, contacts: List<Contact> = emptyList()) {
        val host = launch(Intent(context, ComponentActivity::class.java))
        host.onActivity { activity ->
            (activity as ComponentActivity).setContent {
                HideTheme { SharedImageDialog(ExtractModel.Outcome.Message(message), contacts, onClose = {}) }
            }
        }
    }

    private fun launch(intent: Intent): ActivityScenario<*> =
        ActivityScenario.launch<ComponentActivity>(intent).also(scenarios::add)

    /** Every file the app keeps, but the tests' own. */
    private fun writtenFiles(): Set<String> =
        listOf(context.filesDir, context.cacheDir, context.noBackupFilesDir)
            .flatMap { root -> root.walk().filter { it.isFile }.map { it.path } }
            .filterNot { "/tests/" in it }
            .toSet()

    private fun assertShownTagged(message: String) {
        compose.waitUntil(30_000) { shownNow { compose.onAllNodes(hasText(message)).fetchSemanticsNodes().isNotEmpty() } }
        compose.onNodeWithTag(SHARED_MESSAGE_TAG, useUnmergedTree = true).assertTextEquals(message)
    }

    private fun assertShown(text: String, timeout: Long = 30_000) {
        try {
            compose.waitUntil(timeout) { shownNow { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() } }
        } catch (failure: Throwable) {
            runCatching { compose.onAllNodes(hasText("", substring = true)).printToLog("ShareTest") }
            throw AssertionError("the screen never showed «$text»", failure)
        }
    }

    /**
     * [check] of what is on screen now. While one activity hands over to the other, neither is
     * resumed and there is nothing to look at: not yet, rather than a failure.
     */
    private fun shownNow(check: () -> Boolean): Boolean =
        try {
            check()
        } catch (_: IllegalStateException) {
            false
        }

    /** [file] as another app would lend it, from the debug build's provider. */
    private fun served(name: String, file: ByteArray): Uri {
        val shared = File(context.cacheDir, "tests/$name").apply {
            checkNotNull(parentFile).mkdirs()
            writeBytes(file)
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.files", shared)
    }

    private fun fixture(name: String): ByteArray =
        InstrumentationRegistry.getInstrumentation().context.assets.open("web/$name").use { it.readBytes() }

    private fun text(id: Int) = context.getString(id)

    private fun button(id: Int) = hasText(text(id)) and hasClickAction()
}
