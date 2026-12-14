package uk.hideapp.hide.hide

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uk.hideapp.hide.Columns
import uk.hideapp.hide.FormButton
import uk.hideapp.hide.FormDivider
import uk.hideapp.hide.FormFooter
import uk.hideapp.hide.FormNote
import uk.hideapp.hide.FormSection
import uk.hideapp.hide.R
import uk.hideapp.hide.TabScreen
import uk.hideapp.hide.contacts.AddContactSheet
import uk.hideapp.hide.contacts.ContactsModel
import uk.hideapp.hide.contacts.IdentityModel
import uk.hideapp.hide.core.Contact
import uk.hideapp.hide.core.Hide
import uk.hideapp.hide.core.Size
import uk.hideapp.hide.explanation
import uk.hideapp.hide.formatCount
import uk.hideapp.hide.hasTwoColumns
import uk.hideapp.hide.read

/**
 * Ocultar (HideView of HIDE para iPhone e iPad): the cover image, who the message is for, the
 * message, and «Ocultar mensagem». [onHidden] shows the image once it is hidden.
 */
@Composable
fun HideScreen(model: HideModel, contacts: ContactsModel, identity: IdentityModel, onHidden: () -> Unit) {
    val cover by model.cover.collectAsStateWithLifecycle()
    val recipient by model.recipient.collectAsStateWithLifecycle()
    val all by contacts.all.collectAsStateWithLifecycle()
    val identityState by identity.state.collectAsStateWithLifecycle()
    var addingContact by rememberSaveable { mutableStateOf(false) }
    var confirmingIdentity by rememberSaveable { mutableStateOf(false) }
    val isHiding by model.isHiding.collectAsStateWithLifecycle()
    val failure by model.failure.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    // The application's, which outlives the screen while a file is still being read.
    val files = remember(context) { context.applicationContext.contentResolver }
    val choose = { uri: Uri? -> if (uri != null) model.chooseCover { files.read(uri, Hide.COVER_FILE_LIMIT) } }

    LaunchedEffect(model) { model.hidden.collect { onHidden() } }
    // A contact renamed or given another code stays the recipient; one removed no longer can be.
    LaunchedEffect(all) { all?.let { list -> model.followRecipient { contacts.current(it, list) } } }

    // A cover may come converted from the picker: nothing is hidden in it yet.
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia(), choose)
    val documents = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), choose)

    val capacity = model.capacity(cover, recipient)
    val textBytes = textBytes(model.text.text)
    val blocker = blocker(capacity, textBytes)

    TabScreen(R.string.hide) { padding ->
        // The cover in a column of its own, where the screen is wide enough, as on an iPad.
        Columns(padding, leading = {
            FormSection(header = stringResource(R.string.cover_image)) {
                CoverRow(cover, Modifier.padding(16.dp))
                FormDivider()
                FormButton(stringResource(R.string.photos), R.drawable.ic_photo_library) {
                    photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                FormDivider()
                FormButton(stringResource(R.string.files), R.drawable.ic_folder) {
                    documents.launch(arrayOf("image/*"))
                }
            }
        }, trailing = {
            FormSection(
                footer = {
                    FormFooter(
                        recipient?.let { stringResource(R.string.addressed_only_recipient, it.name) }
                            ?: stringResource(R.string.anyone_can_reveal),
                    )
                },
            ) {
                RecipientPicker(recipient, all.orEmpty(), onChoose = model::chooseRecipient)
                FormDivider(start = 16.dp)
                FormButton(stringResource(R.string.add_contact_ellipsis), icon = null) { addingContact = true }
            }
            val messageLabel = stringResource(R.string.message)
            // The whole box above the keyboard, not only the line being written, while writing.
            val wholeBox = remember { BringIntoViewRequester() }
            var writing by remember { mutableStateOf(false) }
            val keyboard = WindowInsets.ime.getBottom(LocalDensity.current)
            LaunchedEffect(writing, keyboard) { if (writing && keyboard > 0) wholeBox.bringIntoView() }
            FormSection(header = messageLabel, footer = { Space(blocker, textBytes, capacity) }) {
                // About six lines at any text size, with the text scrolling inside: the box stays
                // whole above the keyboard, and the line being written stays in it.
                TextField(
                    state = model.text,
                    lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 6, maxHeightInLines = 6),
                    colors =
                        TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .bringIntoViewRequester(wholeBox)
                            .onFocusChanged { writing = it.isFocused }
                            .semantics { contentDescription = messageLabel },
                )
            }
            FormSection(footer = failure?.let { { FormFooter(stringResource(it.explanation), error = true) } }) {
                HideButton(enabled = blocker == null && !isHiding, hiding = isHiding) {
                    focus.clearFocus()
                    // A destined message names its sender, so the first one needs the identity created.
                    if (recipient != null && identityState == IdentityModel.State.None) confirmingIdentity = true else model.hide()
                }
            }
        })
    }

    if (addingContact) {
        // Over the screen, so the image and the text are still there afterwards.
        AddContactSheet(contacts, onClose = { addingContact = false }, onSaved = model::chooseRecipient)
    }
    if (confirmingIdentity) {
        AlertDialog(
            onDismissRequest = { confirmingIdentity = false },
            title = { Text(stringResource(R.string.create_identity_question)) },
            text = { Text(stringResource(R.string.addressed_creates_identity)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmingIdentity = false
                        // Ocultar creates it too, should it still be on its way: the same one.
                        identity.create()
                        model.hide()
                    },
                ) { Text(stringResource(R.string.create_identity_and_hide)) }
            },
            dismissButton = { TextButton(onClick = { confirmingIdentity = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/**
 * «Para» (the iPhone's menu picker): «Qualquer pessoa», then every contact by name, with a tick on
 * the one chosen.
 */
@Composable
private fun RecipientPicker(recipient: Contact?, all: List<Contact>, onChoose: (Contact?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val anyone = stringResource(R.string.anyone)
    Box {
        ListItem(
            headlineContent = { Text(stringResource(R.string.to)) },
            trailingContent = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        recipient?.name ?: anyone,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Icon(
                        painterResource(R.drawable.ic_unfold_more),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.clickable(role = Role.DropdownList) { open = true },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.testTag(RECIPIENTS_TAG)) {
            (listOf(null) + all).forEach { contact ->
                DropdownMenuItem(
                    text = { Text(contact?.name ?: anyone) },
                    onClick = {
                        open = false
                        onChoose(contact)
                    },
                    trailingIcon =
                        if (contact?.code == recipient?.code) {
                            { Icon(painterResource(R.drawable.ic_check), contentDescription = null) }
                        } else {
                            null
                        },
                )
            }
        }
    }
}

/** The menu of «Para», for the tests. */
const val RECIPIENTS_TAG = "destinatarios"

/** The cover as it stands: none yet, opening, ready with its size, or why it could not be opened. */
@Composable
private fun CoverRow(cover: HideModel.Cover, modifier: Modifier = Modifier) {
    when (cover) {
        HideModel.Cover.None -> FormNote(stringResource(R.string.choose_cover_prompt), R.drawable.ic_image, modifier)
        HideModel.Cover.Opening ->
            Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.opening_image), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        is HideModel.Cover.Ready -> {
            val size = @Composable {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(pixelSize(R.string.pixel_size, cover.image.size))
                    if (cover.image.isReduced) {
                        Text(
                            pixelSize(R.string.reduced_from, cover.image.originalSize),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            // Side by side in a row; one over the other where the image has a column to itself.
            if (hasTwoColumns()) {
                Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    cover.preview?.let { ChosenImage(it) }
                    size()
                }
            } else {
                Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    cover.preview?.let { ChosenImage(it) }
                    size()
                }
            }
        }
        is HideModel.Cover.Failed ->
            FormNote(stringResource(cover.explanation), R.drawable.ic_warning, modifier, color = MaterialTheme.colorScheme.error)
    }
}

/** The space line under the message: what is missing, or how much of the room it takes. */
@Composable
private fun Space(blocker: Blocker?, textBytes: Int, capacity: Int?) {
    val room = formatCount(capacity ?: 0)
    when (blocker) {
        Blocker.NoCover -> FormFooter(stringResource(R.string.choose_cover_for_space))
        Blocker.CoverTooSmall -> FormFooter(stringResource(R.string.cover_too_small), error = true)
        Blocker.EmptyMessage -> FormFooter(stringResource(R.string.write_message_capacity, room))
        is Blocker.TooLong ->
            FormFooter(stringResource(R.string.bytes_too_many, formatCount(textBytes), room, formatCount(blocker.by)), error = true)
        null -> FormFooter(stringResource(R.string.bytes_of_capacity, formatCount(textBytes), room))
    }
}

/** «Ocultar mensagem»: a row of its own, with the title in the middle and a spinner while hiding. */
@Composable
private fun HideButton(enabled: Boolean, hiding: Boolean, onClick: () -> Unit) {
    val color = MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else 0.38f)
    Box(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        Text(
            stringResource(R.string.hide_message),
            color = color,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.align(Alignment.Center),
        )
        if (hiding) {
            CircularProgressIndicator(Modifier.size(20.dp).align(Alignment.CenterEnd), strokeWidth = 2.dp)
        }
    }
}

/** «1280 × 960 px», with the numbers written as the language writes them. */
@Composable
fun pixelSize(text: Int, size: Size): String = stringResource(text, formatCount(size.width), formatCount(size.height))
