package uk.hideapp.hide

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import uk.hideapp.hide.contacts.CODE_PROBLEM_TAG
import uk.hideapp.hide.contacts.CONTACT_CODE_TAG
import uk.hideapp.hide.contacts.CONTACT_NAME_TAG
import uk.hideapp.hide.contacts.VERIFICATION_NUMBER_TAG
import uk.hideapp.hide.core.Contacts
import uk.hideapp.hide.core.Identity

/**
 * Contactos from the outside, as ContactsUITests of the iPhone, with codes the HIDE web generated:
 * saved, refused when repeated, invalid or one's own, kept after the app is closed, verified,
 * renamed, given a new code and removed.
 */
@RunWith(AndroidJUnit4::class)
class ContactsTest {
    // The v2 rule dispatches the screens' effects on the test's own dispatcher. The first rule ran
    // them unconfined: an effect waiting on the engine off the main thread then went on, and
    // recomposed, on that thread.
    @get:Rule val compose = createEmptyComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    /**
     * The contacts outlive the app, so an earlier run that stopped half-way may have left one: only
     * the web's test identities are removed, never anybody else.
     */
    @Before
    @After
    fun removeTheTestContacts() {
        val contacts = Contacts.ofDevice(context)
        for (label in listOf("remetente", "destinatario", "terceira")) {
            contacts.contactWithCode(code(label))?.let(contacts::remove)
        }
    }

    @Test
    fun aContactIsSavedKeptVerifiedRenamedAndRemoved() {
        ActivityScenario.launch(MainActivity::class.java).use {
            openContacts()
            // Saved from the whole link, as it arrives from the HIDE web.
            addContact(Identity.link(code("terceira")), NAME)
            waitFor(contactRow(NAME))

            // The same code again is refused at once, and says under which name it is.
            openAddContact()
            compose.onNodeWithTag(CONTACT_CODE_TAG).performTextInput(code("terceira"))
            waitFor(hasTestTag(CODE_PROBLEM_TAG) and hasText(context.getString(R.string.duplicate_contact_named, NAME)))
            compose.onNode(button(R.string.cancel)).performClick()

            openAddContact()
            compose.onNodeWithTag(CONTACT_CODE_TAG).performTextInput("npub1nada")
            waitFor(hasTestTag(CODE_PROBLEM_TAG) and hasText(text(R.string.error_invalid_code)))
            compose.onNode(button(R.string.cancel)).performClick()
        }

        // Still there after the app is closed.
        ActivityScenario.launch(MainActivity::class.java).use {
            openContacts()
            waitFor(contactRow(NAME))
            compose.onNode(contactRow(NAME)).performClick()

            // The verification needs an identity; without one it offers to create it, with the warning.
            waitFor(hasTestTag(VERIFICATION_NUMBER_TAG) or hasText(text(R.string.verification_needs_identity)))
            if (shown(hasText(text(R.string.verification_needs_identity)))) {
                compose.onNodeWithText(text(R.string.identity_belongs_to_device), substring = true).assertExists()
                compose.onNode(button(R.string.create_identity)).pressInForm()
            }
            waitFor(hasTestTag(VERIFICATION_NUMBER_TAG))
            val number = textOf(hasTestTag(VERIFICATION_NUMBER_TAG))
            assertTrue(number, Regex("""\d{5}( \d{5}){5}""").matches(number))

            val verified = hasText(text(R.string.verified)) and isToggleable()
            compose.onNode(verified).performScrollTo().assertIsOff().pressInForm()
            waitFor(verified and isOn())

            compose.onNode(button(R.string.rename)).pressInForm()
            typeInDialog().performTextReplacement(NEW_NAME)
            compose.onNode(button(R.string.save) and hasAnyAncestor(isDialog())).performClick()
            waitFor(hasText(NEW_NAME) and !hasClickAction())

            // Back in the list it carries its new name and the mark.
            backToTheList()
            waitFor(contactRow(NEW_NAME) and hasContentDescription(text(R.string.verified)))

            // Removing asks first.
            compose.onNode(contactRow(NEW_NAME)).performClick()
            compose.onNode(button(R.string.delete_contact)).pressInForm()
            waitFor(hasText(text(R.string.delete_contact_question)))
            compose.onNodeWithText(text(R.string.delete_contact_consequence)).assertExists()
            compose.onNode(button(R.string.delete) and hasAnyAncestor(isDialog())).performClick()
            waitFor(button(R.string.add_contact))
            compose.waitUntil(5_000) { !shown(contactRow(NEW_NAME)) }
        }
        assertEquals(null, Contacts.ofDevice(context).contactWithCode(code("terceira")))
    }

    /** One's own code is refused at once; a code pasted inside other text is found, and the name cleaned. */
    @Test
    fun ownCodeIsRefusedAndAPastedCodeIsFoundInsideText() {
        val own = Identity.ofDevice(context).create()
        ActivityScenario.launch(MainActivity::class.java).use {
            openContacts()
            openAddContact()
            compose.onNodeWithTag(CONTACT_CODE_TAG).performTextInput(Identity.link(own))
            waitFor(hasTestTag(CODE_PROBLEM_TAG) and hasText(text(R.string.error_own_code)))
            compose.onNode(button(R.string.cancel)).performClick()

            // «Colar» takes the whole text on the clipboard, and the code in it is checked at once.
            val pasted = "Olá! O meu código HIDE é ${code("destinatario")}, guarda-o."
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", pasted))
            }
            openAddContact()
            compose.onNode(button(android.R.string.paste)).performClick()
            waitFor(hasTestTag(CONTACT_CODE_TAG) and hasText(pasted))
            compose.onNodeWithTag(CODE_PROBLEM_TAG).assertDoesNotExist()
            compose.onNodeWithTag(CONTACT_NAME_TAG).performTextInput("  Rui   de \n ensaio ")
            compose.onNode(button(R.string.save)).performClick()
            waitFor(contactRow("Rui de ensaio"))
        }
        assertEquals("Rui de ensaio", Contacts.ofDevice(context).contactWithCode(code("destinatario"))?.name)
    }

    /** Replacing the code keeps the name and takes «Verificado» away; the same code again is refused. */
    @Test
    fun replacingTheCodeKeepsTheNameAndUnverifies() {
        Identity.ofDevice(context).create()
        val contacts = Contacts.ofDevice(context)
        contacts.setVerified(contacts.add(code("destinatario"), NAME), true)
        ActivityScenario.launch(MainActivity::class.java).use {
            openContacts()
            waitFor(contactRow(NAME) and hasContentDescription(text(R.string.verified)))
            compose.onNode(contactRow(NAME)).performClick()
            waitFor(hasText(text(R.string.verified)) and isToggleable())
            compose.onNode(hasText(text(R.string.verified)) and isToggleable()).performScrollTo().assertIsOn()

            compose.onNode(button(R.string.replace_code)).pressInForm()
            waitFor(hasText(text(R.string.replace_code_hint)))
            typeInDialog().performTextInput(code("destinatario"))
            compose.onNode(button(R.string.replace) and hasAnyAncestor(isDialog())).performClick()
            waitFor(hasText(text(R.string.error_same_code)))

            compose.onNode(button(R.string.replace_code)).pressInForm()
            typeInDialog().performTextInput(Identity.link(code("terceira")))
            compose.onNode(button(R.string.replace) and hasAnyAncestor(isDialog())).performClick()
            waitFor(hasText(code("terceira")))
            compose.onNode(hasText(text(R.string.name)) and hasText(NAME)).assertExists()
            // The number for the new code takes a moment, and the switch comes with it.
            waitFor(hasText(text(R.string.verified)) and isToggleable())
            compose.onNode(hasText(text(R.string.verified)) and isToggleable()).performScrollTo().assertIsOff()
            compose.onNodeWithText(text(R.string.error_same_code)).assertDoesNotExist()
        }
        val replaced = Contacts.ofDevice(context).contactWithCode(code("terceira"))
        assertEquals(NAME, replaced?.name)
        assertEquals(false, replaced?.isVerified)
    }

    private fun openContacts() {
        compose.onNode(hasText(text(R.string.contacts)) and isSelectable()).performClick()
        waitFor(button(R.string.add_contact))
    }

    private fun openAddContact() {
        compose.onNode(button(R.string.add_contact)).pressInForm()
        waitFor(hasTestTag(CONTACT_CODE_TAG))
    }

    /** Saves [code] under [name] in the sheet, as the iPhone's tests do. */
    private fun addContact(code: String, name: String) {
        openAddContact()
        compose.onNodeWithTag(CONTACT_CODE_TAG).performTextInput(code)
        compose.onNodeWithTag(CONTACT_NAME_TAG).performTextInput(name)
        compose.onNode(button(R.string.save)).performClick()
        compose.waitUntil(10_000) { !shown(hasTestTag(CONTACT_CODE_TAG)) }
    }

    /** The row of the contact named [name] in the list. */
    private fun contactRow(name: String) = hasText(name) and hasClickAction()

    /** The text field of the dialog in view, once the dialog has opened: on a slow device it takes a moment. */
    private fun typeInDialog(): SemanticsNodeInteraction {
        val field = hasSetTextAction() and hasAnyAncestor(isDialog())
        waitFor(field)
        return compose.onNode(field)
    }

    /**
     * Presses a row of a form, scrolled into view first. The form scrolls under the top and bottom
     * bars, so on a small screen a row scrolled to an edge of the view is still under a bar, and a
     * tap there would land on the bar: the row's own click action is used instead.
     */
    private fun SemanticsNodeInteraction.pressInForm(): SemanticsNodeInteraction =
        performScrollTo().performSemanticsAction(SemanticsActions.OnClick)

    private fun button(id: Int) = hasText(text(id)) and hasClickAction()

    /** Back to the list from a contact: on a phone, by the arrow; beside the list, it is already in view. */
    private fun backToTheList() {
        val back = hasContentDescription(text(R.string.back)) and hasClickAction()
        if (compose.onAllNodes(back).fetchSemanticsNodes().isNotEmpty()) compose.onNode(back).performClick()
    }

    private fun waitFor(matcher: SemanticsMatcher) {
        compose.waitUntil(10_000) { shown(matcher) }
    }

    /** Whether a node [matcher] finds is in view now; false while no screen is, between two. */
    private fun shown(matcher: SemanticsMatcher): Boolean =
        try {
            compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        } catch (_: IllegalStateException) {
            false
        }

    private fun textOf(matcher: SemanticsMatcher): String =
        compose.onNode(matcher).fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }.orEmpty()

    private fun text(id: Int) = context.getString(id)

    private fun code(label: String): String = index.getJSONObject("testIdentities").getJSONObject(label).getString("code")

    private val index: JSONObject by lazy {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        JSONObject(assets.open("web/index.json").use { String(it.readBytes(), Charsets.UTF_8) })
    }

    private companion object {
        const val NAME = "Rui de ensaio"
        const val NEW_NAME = "Rui Costa de ensaio"
    }
}
