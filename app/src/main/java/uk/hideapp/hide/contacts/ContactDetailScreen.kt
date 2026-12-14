package uk.hideapp.hide.contacts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import uk.hideapp.hide.Form
import uk.hideapp.hide.FormButton
import uk.hideapp.hide.FormDivider
import uk.hideapp.hide.FormFooter
import uk.hideapp.hide.FormSection
import uk.hideapp.hide.R
import uk.hideapp.hide.core.Contact
import uk.hideapp.hide.core.HideError
import uk.hideapp.hide.explanation

/** The tag of the verification number, as the iPhone's accessibility identifier names it. */
const val VERIFICATION_NUMBER_TAG = "numero-da-verificacao"

/** A dialog of the contact's screen, open or not. */
private enum class Asking { Nothing, Rename, Replace, Remove }

/**
 * One contact (ContactDetailView of HIDE para iPhone e iPad): its name, its code, the verification,
 * and removing it. [code] is the contact's code when the screen opened; [onBack] leaves the screen,
 * which also happens once the contact is removed, and [onCodeReplaced] is given the code that
 * replaced it. Next to the list, the screen has no arrow back: [showsBack] is false.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactDetailScreen(
    code: String,
    contacts: ContactsModel,
    identity: IdentityModel,
    onBack: () -> Unit,
    showsBack: Boolean = true,
    onCodeReplaced: (String) -> Unit = {},
) {
    val all by contacts.all.collectAsStateWithLifecycle()
    // A replaced code is a new identity for the same person: the screen follows it.
    var shownCode by rememberSaveable { mutableStateOf(code) }
    val contact = all?.firstOrNull { it.code == shownCode }
    // While a change is made, the list may already have the new code and the screen not yet.
    var changing by remember { mutableStateOf(false) }
    // Removed, here or anywhere else: nothing is left to show.
    LaunchedEffect(all, contact, changing) { if (all != null && contact == null && !changing) onBack() }
    // The changes come back on the main thread, which alone may change what is shown, whatever
    // thread the composition's own context would resume them on.
    val scope = rememberCoroutineScope { Dispatchers.Main.immediate }
    var asking by rememberSaveable { mutableStateOf(Asking.Nothing) }
    var draft by rememberSaveable { mutableStateOf("") }
    // Why the last change was refused, and the name the code is saved under when it is a repeat.
    var failure by remember { mutableStateOf<Pair<HideError, String?>?>(null) }

    // Applies a change to the contact, or says why it was refused.
    fun change(apply: suspend () -> Contact) {
        val text = draft
        changing = true
        scope.launch {
            try {
                val changed = apply().code
                val replaced = changed != shownCode
                shownCode = changed
                failure = null
                if (replaced) onCodeReplaced(changed)
            } catch (error: HideError) {
                failure = error to (if (error is HideError.DuplicateContact) contacts.nameOfContact(text) else null)
            } finally {
                changing = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(contact?.name.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    if (showsBack) {
                        IconButton(onClick = onBack) {
                            Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.back))
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (contact == null) return@Scaffold
        Form(padding) {
            FormSection(
                footer =
                    failure?.let { (error, existing) ->
                        {
                            val text =
                                existing?.let { stringResource(R.string.duplicate_contact_named, it) }
                                    ?: stringResource(error.explanation)
                            FormFooter(text, error = true)
                        }
                    },
            ) {
                // The iPhone's `LabeledContent`: the label, and the name after it.
                ListItem(
                    headlineContent = { Text(stringResource(R.string.name)) },
                    trailingContent = { Text(contact.name, style = MaterialTheme.typography.bodyLarge) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                FormDivider(start = 16.dp)
                FormButton(stringResource(R.string.rename), icon = null) {
                    draft = contact.name
                    asking = Asking.Rename
                }
            }

            FormSection(
                header = stringResource(R.string.code),
                footer = { FormFooter(stringResource(R.string.replace_code_explanation)) },
            ) {
                SelectionContainer {
                    Text(
                        contact.code,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                    )
                }
                FormDivider(start = 16.dp)
                FormButton(stringResource(R.string.replace_code), icon = null) {
                    draft = ""
                    asking = Asking.Replace
                }
            }

            Verification(contact, contacts, identity) { verified -> change { contacts.setVerified(contact, verified) } }

            FormSection {
                FormButton(stringResource(R.string.delete_contact), icon = null, destructive = true) {
                    asking = Asking.Remove
                }
            }
        }

        when (asking) {
            Asking.Nothing -> {}
            Asking.Rename ->
                TextDialog(
                    title = stringResource(R.string.rename),
                    message = null,
                    label = stringResource(R.string.name),
                    value = draft,
                    onValueChange = { draft = it },
                    capitalization = KeyboardCapitalization.Words,
                    confirm = stringResource(R.string.save),
                    onConfirm = {
                        asking = Asking.Nothing
                        change { contacts.rename(contact, draft) }
                    },
                    onDismiss = { asking = Asking.Nothing },
                )
            Asking.Replace ->
                TextDialog(
                    title = stringResource(R.string.replace_code),
                    message = stringResource(R.string.replace_code_hint),
                    label = stringResource(R.string.link_or_code),
                    value = draft,
                    onValueChange = { draft = it },
                    capitalization = KeyboardCapitalization.None,
                    confirm = stringResource(R.string.replace),
                    onConfirm = {
                        asking = Asking.Nothing
                        change { contacts.replaceCode(contact, draft) }
                    },
                    onDismiss = { asking = Asking.Nothing },
                )
            Asking.Remove ->
                AlertDialog(
                    onDismissRequest = { asking = Asking.Nothing },
                    title = { Text(stringResource(R.string.delete_contact_question)) },
                    text = { Text(stringResource(R.string.delete_contact_consequence)) },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                asking = Asking.Nothing
                                scope.launch {
                                    try {
                                        contacts.remove(contact)
                                    } catch (error: HideError) {
                                        failure = error to null
                                    }
                                }
                            },
                        ) {
                            Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { asking = Asking.Nothing }) { Text(stringResource(R.string.cancel)) }
                    },
                )
        }
    }
}

/**
 * The verification: the number the two people compare and the «Verificado» switch, once this
 * device has an identity; before that, what the identity is for here and the button that creates
 * it. [onVerified] marks the contact as verified, or not.
 */
@Composable
private fun Verification(contact: Contact, contacts: ContactsModel, identity: IdentityModel, onVerified: (Boolean) -> Unit) {
    val state by identity.state.collectAsStateWithLifecycle()
    // Read again when the identity is created here, or the contact's code is replaced.
    val number by produceState<String?>(null, state, contact.code) {
        value = if (state is IdentityModel.State.Ready) contacts.verificationNumber(contact) else null
    }
    when {
        // A moment, while the Keystore opens the identity: nothing yet rather than a flash.
        state == IdentityModel.State.Reading -> {}
        state is IdentityModel.State.Ready && number == null -> {}
        state is IdentityModel.State.Ready ->
            FormSection(
                header = stringResource(R.string.verification),
                footer = { FormFooter(stringResource(R.string.verification_compare, contact.name)) },
            ) {
                SelectionContainer {
                    Text(
                        number.orEmpty(),
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(16.dp).testTag(VERIFICATION_NUMBER_TAG),
                    )
                }
                FormDivider(start = 16.dp)
                ListItem(
                    headlineContent = { Text(stringResource(R.string.verified)) },
                    trailingContent = { Switch(checked = contact.isVerified, onCheckedChange = null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier =
                        Modifier.toggleable(value = contact.isVerified, role = Role.Switch, onValueChange = onVerified),
                )
            }
        else -> CreateIdentitySection(identity, reason = R.string.verification_needs_identity)
    }
}

/** The iPhone's alert with a text field: a [title], an optional [message], the field and two buttons. */
@Composable
private fun TextDialog(
    title: String,
    message: String?,
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    capitalization: KeyboardCapitalization,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                message?.let { Text(it) }
                OutlinedTextField(
                    value = value,
                    onValueChange = onValueChange,
                    label = { Text(label) },
                    keyboardOptions = KeyboardOptions(capitalization = capitalization, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
