package uk.hideapp.hide

import android.content.ClipboardManager
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import uk.hideapp.hide.contacts.MY_CODE_LINK_TAG

/**
 * The identity from the outside, as IdentityUITests of the iPhone: created once in Contactos, shown
 * as a link to the HIDE web and as its QR, and still the same after the app is closed and opened
 * again.
 */
@RunWith(AndroidJUnit4::class)
class IdentityTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun theIdentityIsCreatedOnceAndSurvivesClosingTheApp() {
        val link =
            ActivityScenario.launch(MainActivity::class.java).use {
                openMyCode()
                // The tests' app data outlives a test, so a device used before may have an identity.
                // With large text the button is below the fold: a tap off the window is lost.
                if (whenShown() == Shown.Create) {
                    compose.onNodeWithText(text(R.string.identity_belongs_to_device), substring = true).assertExists()
                    compose.onNodeWithText(text(R.string.uninstall_deletes_identity), substring = true).assertExists()
                    compose.onNode(hasText(text(R.string.create_identity)) and hasClickAction()).performScrollTo().performClick()
                    // Created off the main thread: the code comes when the Keystore has kept it.
                    compose.waitUntil(10_000) { compose.onAllNodes(hasTestTag(MY_CODE_LINK_TAG)).fetchSemanticsNodes().isNotEmpty() }
                }
                val link = linkShown()
                assertTrue(link, link.startsWith("https://app.hideapp.uk/#contacto=npub1"))
                assertEquals("https://app.hideapp.uk/#contacto=".length + 63, link.length)
                compose.onNodeWithText(text(R.string.create_identity)).assertDoesNotExist()
                compose.onNodeWithText(text(R.string.share_link)).assertExists()

                // The QR on screen, read by a reader other than the engine that drew it, is the link.
                val qr = compose.onNodeWithContentDescription(text(R.string.my_code_qr)).captureToImage().asAndroidBitmap()
                val pixels = IntArray(qr.width * qr.height)
                qr.getPixels(pixels, 0, qr.width, 0, 0, qr.width, qr.height)
                val source = RGBLuminanceSource(qr.width, qr.height, pixels)
                assertEquals(link, QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source))).text)

                // «Copiar ligação» copies the link, and says so.
                compose.onNodeWithText(text(R.string.copy_link)).performScrollTo().performClick()
                compose.onNodeWithText(text(R.string.link_copied)).assertExists()
                val clip = context.getSystemService(ClipboardManager::class.java).primaryClip
                assertEquals(link, clip?.getItemAt(0)?.text?.toString())
                link
            }

        ActivityScenario.launch(MainActivity::class.java).use {
            openMyCode()
            assertEquals(Shown.Code, whenShown())
            assertEquals("the identity changed after closing the app", link, linkShown())
        }
    }

    private enum class Shown { Create, Code }

    /** What «O meu código» shows once the identity has been read. */
    private fun whenShown(): Shown {
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasTestTag(MY_CODE_LINK_TAG)).fetchSemanticsNodes().isNotEmpty() ||
                compose.onAllNodes(hasText(text(R.string.create_identity))).fetchSemanticsNodes().isNotEmpty()
        }
        return if (compose.onAllNodes(hasTestTag(MY_CODE_LINK_TAG)).fetchSemanticsNodes().isNotEmpty()) Shown.Code else Shown.Create
    }

    private fun openMyCode() {
        compose.onNode(hasText(text(R.string.contacts)) and isSelectable()).performClick()
        compose.onNode(hasText(text(R.string.my_code)) and hasClickAction()).performClick()
    }

    private fun linkShown(): String =
        compose.onNodeWithTag(MY_CODE_LINK_TAG).fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)
            ?.joinToString("") { it.text }
            .orEmpty()

    private fun text(id: Int) = context.getString(id)
}
