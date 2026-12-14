package uk.hideapp.hide

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.core.content.ContextCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import uk.hideapp.hide.contacts.CODE_PROBLEM_TAG
import uk.hideapp.hide.contacts.CONTACT_CODE_TAG
import uk.hideapp.hide.contacts.SCANNER_MESSAGE_TAG
import uk.hideapp.hide.contacts.canScanQr

/**
 * «Ler QR» from the outside: the camera asked for only when it is tapped, the iPhone's text when it
 * is refused, and the scanner closed by «Cancelar» and by the system's back without changing the
 * field. What the camera reads is the engine's, tested in `:hidecore` (QrReaderTest): an emulator's
 * camera shows no QR.
 */
@RunWith(AndroidJUnit4::class)
class QrScannerTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test
    fun theCameraIsAskedForOnlyWhenReadingAQr() {
        assumeTrue("This device has no camera.", canScanQr(context))
        // Taking the camera away kills the app, the test with it: this runs on a fresh install.
        assumeTrue("The camera was already given.", !cameraGiven())
        ActivityScenario.launch(MainActivity::class.java).use {
            openAddContact()
            compose.onNode(hasText(text(R.string.add_contact_hint_with_qr))).assertExists()
            compose.onNodeWithTag(CONTACT_CODE_TAG).performTextInput("npub1")

            // Refused once and for all: the system asks no more, and the iPhone's text explains. The
            // shell sets that refusal from Android 12; before, it takes a person at the system's prompt.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                shell("pm set-permission-flags ${context.packageName} ${Manifest.permission.CAMERA} user-set user-fixed")
                try {
                    press(R.string.scan_qr)
                    waitFor(hasTestTag(CODE_PROBLEM_TAG) and hasText(text(R.string.camera_denied)))
                } finally {
                    shell("pm clear-permission-flags ${context.packageName} ${Manifest.permission.CAMERA} user-set user-fixed")
                }
            }

            // Given: the scanner opens over the sheet, and «Cancelar» closes it with the field as it was.
            shell("pm grant ${context.packageName} ${Manifest.permission.CAMERA}")
            press(R.string.scan_qr)
            waitFor(hasTestTag(SCANNER_MESSAGE_TAG))
            compose.onNode(hasText(text(R.string.scan_qr)) and !hasClickAction()).assertExists()
            compose.onNodeWithTag(SCANNER_MESSAGE_TAG).assertTextIs(R.string.scan_qr_hint, R.string.camera_unavailable)
            // Compose's test cannot inject a touch into the scanner's window: «Cancelar» by its action.
            compose.onNode(button(R.string.cancel) and hasAnyAncestor(hasAnyDescendant(hasTestTag(SCANNER_MESSAGE_TAG))))
                .performSemanticsAction(SemanticsActions.OnClick)
            compose.waitUntil(10_000) { !shown(hasTestTag(SCANNER_MESSAGE_TAG)) }
            compose.onNode(hasTestTag(CONTACT_CODE_TAG) and hasText("npub1")).assertExists()

            // The system's back closes it too, and leaves the sheet open.
            press(R.string.scan_qr)
            waitFor(hasTestTag(SCANNER_MESSAGE_TAG))
            Espresso.pressBack()
            compose.waitUntil(10_000) { !shown(hasTestTag(SCANNER_MESSAGE_TAG)) }
            compose.onNode(hasTestTag(CONTACT_CODE_TAG) and hasText("npub1")).assertExists()
        }
    }

    private fun cameraGiven() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun openAddContact() {
        compose.onNode(hasText(text(R.string.contacts)) and isSelectable()).performClick()
        waitFor(button(R.string.add_contact))
        press(R.string.add_contact)
        waitFor(hasTestTag(CONTACT_CODE_TAG))
    }

    /** Presses a row of a form by its click action: scrolled to an edge, it may be under a bar. */
    private fun press(id: Int) {
        compose.onNode(button(id)).performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
    }

    /** The scanner's message is its hint, or, on a device whose camera cannot be opened now, why. */
    private fun SemanticsNodeInteraction.assertTextIs(vararg ids: Int) {
        val shown = fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }
        check(ids.any { text(it) == shown }) { "The scanner says «$shown»." }
    }

    private fun button(id: Int) = hasText(text(id)) and hasClickAction()

    private fun waitFor(matcher: SemanticsMatcher) {
        compose.waitUntil(10_000) { shown(matcher) }
    }

    private fun shown(matcher: SemanticsMatcher): Boolean =
        try {
            compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        } catch (_: IllegalStateException) {
            false
        }

    /** Runs [command] as the shell, and waits until it is done. */
    private fun shell(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes() }
    }

    private fun text(id: Int) = context.getString(id)
}
