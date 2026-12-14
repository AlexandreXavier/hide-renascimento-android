package uk.hideapp.hide.extract

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PersistableBundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import uk.hideapp.hide.Columns
import uk.hideapp.hide.FormButton
import uk.hideapp.hide.FormDivider
import uk.hideapp.hide.FormNote
import uk.hideapp.hide.FormSection
import uk.hideapp.hide.R
import uk.hideapp.hide.TabScreen
import uk.hideapp.hide.contacts.AddContactSheet
import uk.hideapp.hide.contacts.ContactsModel
import uk.hideapp.hide.core.ExtractedMessage
import uk.hideapp.hide.core.Hide
import uk.hideapp.hide.explanation
import uk.hideapp.hide.hasTwoColumns
import uk.hideapp.hide.hide.ChosenImage
import uk.hideapp.hide.read

/** The types Extrair takes, from Ficheiros and from the clipboard: the only two that carry a message. */
private val imageTypes = arrayOf("image/png", "image/jpeg")

/**
 * Extrair (ExtractView of HIDE para iPhone e iPad). On a phone the outcome is on top and the choice
 * of image below it, as on the iPhone; where the screen is wide enough, the choice is on the left,
 * with the image chosen, and the outcome on the right, as on an iPad.
 */
@Composable
fun ExtractScreen(contacts: ContactsModel, model: ExtractModel = viewModel()) {
    val outcome by model.outcome.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // The application's, which outlives the screen while a file is still being read.
    val files = remember(context) { context.applicationContext.contentResolver }
    val clipboard = remember(context) { context.getSystemService(ClipboardManager::class.java) }
    val extract = { uri: Uri? -> model.extract { files.read(uri, Hide.EXTRACT_FILE_LIMIT) } }

    // The photo picker hands over the file as it is: a converted copy would not carry the message.
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) extract(uri)
    }
    val documents = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) extract(uri)
    }
    val canPaste = clipboardHasImage(clipboard)
    val preview by model.preview.collectAsStateWithLifecycle()
    val twoColumns = hasTwoColumns()

    TabScreen(R.string.reveal) { padding ->
        // The image on one side and what it carries on the other, where the screen is wide enough.
        Columns(padding, trailingFirstWhenNarrow = true, leading = {
            FormSection(header = stringResource(R.string.choose_image)) {
                // Only where the image has a column to itself: on a phone, the outcome is enough.
                preview?.takeIf { twoColumns }?.let {
                    ChosenImage(it, Modifier.padding(16.dp))
                    FormDivider()
                }
                FormButton(stringResource(R.string.photos), R.drawable.ic_photo_library) {
                    photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                FormDivider()
                FormButton(stringResource(R.string.files), R.drawable.ic_folder) {
                    documents.launch(imageTypes)
                }
                FormDivider()
                FormButton(stringResource(R.string.paste), R.drawable.ic_content_paste, enabled = canPaste) {
                    // Reading the clip, not only its description, is what the system tells the person.
                    extract(clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri)
                }
            }
        }, trailing = {
            FormSection {
                Outcome(outcome, contacts, Modifier.padding(16.dp))
            }
        })
    }
}

@Composable
private fun Outcome(outcome: ExtractModel.Outcome, contacts: ContactsModel, modifier: Modifier = Modifier) {
    when (outcome) {
        ExtractModel.Outcome.Waiting ->
            FormNote(stringResource(R.string.choose_image_to_reveal), R.drawable.ic_visibility, modifier)
        ExtractModel.Outcome.Extracting ->
            Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.revealing), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        is ExtractModel.Outcome.Message -> MessageView(outcome.message, contacts, modifier)
        is ExtractModel.Outcome.Failed ->
            FormNote(
                stringResource(outcome.error.explanation),
                R.drawable.ic_warning,
                modifier,
                color = MaterialTheme.colorScheme.error,
            )
    }
}

@Composable
private fun MessageView(message: ExtractedMessage, contacts: ContactsModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    // A new message is not copied yet.
    var copied by rememberSaveable(message) { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        message.senderCode?.let { Sender(it, contacts) }
        SelectionContainer {
            Text(message.text, modifier = Modifier.fillMaxWidth())
        }
        // Side by side while they fit; one under the other with the largest text sizes.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val padding = ButtonDefaults.TextButtonWithIconContentPadding
            TextButton(
                onClick = {
                    copySensitive(context, message.text)
                    copied = true
                },
                contentPadding = padding,
            ) {
                ActionLabel(
                    if (copied) R.string.copied else R.string.copy,
                    if (copied) R.drawable.ic_check else R.drawable.ic_content_copy,
                )
            }
            TextButton(onClick = { shareText(context, message.text) }, contentPadding = padding) {
                ActionLabel(R.string.share_text, R.drawable.ic_share)
            }
        }
    }
}

/** Who destined the message: a contact by name, or somebody not saved yet, with «Guardar como contacto». */
@Composable
private fun Sender(code: String, contacts: ContactsModel) {
    // Looked up each time the list changes, so saving the sender names them at once.
    val all = contacts.all.collectAsStateWithLifecycle().value ?: return
    val contact = all.firstOrNull { it.code == code }
    var saving by rememberSaveable(code) { mutableStateOf(false) }
    if (contact != null) {
        Row(
            Modifier.padding(bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.from_sender, contact.name), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            if (contact.isVerified) {
                Icon(
                    painterResource(R.drawable.ic_verified_filled),
                    contentDescription = stringResource(R.string.verified),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    } else {
        Column {
            Text(stringResource(R.string.unknown_sender), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = { saving = true }, contentPadding = ButtonDefaults.TextButtonWithIconContentPadding) {
                Text(stringResource(R.string.save_as_contact))
            }
        }
        if (saving) AddContactSheet(contacts, onClose = { saving = false }, initialCode = code)
    }
}

@Composable
internal fun ActionLabel(title: Int, icon: Int) {
    Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
    Text(stringResource(title), modifier = Modifier.padding(start = ButtonDefaults.IconSpacing))
}

/**
 * Whether the clipboard holds a PNG or a JPEG. Only its description is read, which the system does
 * not announce. It can be read only while the app has the focus, so it is read again on regaining
 * it, and kept as it was while a picker or another app has it.
 */
@Composable
private fun clipboardHasImage(clipboard: ClipboardManager): Boolean {
    val focused = LocalWindowInfo.current.isWindowFocused
    var hasImage by remember { mutableStateOf(false) }
    DisposableEffect(clipboard, focused) {
        val check = {
            hasImage = clipboard.primaryClipDescription?.let { description -> imageTypes.any(description::hasMimeType) } == true
        }
        if (focused) check()
        val listener = ClipboardManager.OnPrimaryClipChangedListener { check() }
        clipboard.addPrimaryClipChangedListener(listener)
        onDispose { clipboard.removePrimaryClipChangedListener(listener) }
    }
    return hasImage
}

/**
 * Copies [text], marked as sensitive: Android 13 and later then do not show it in the clipboard's
 * preview. The key is ClipDescription.EXTRA_IS_SENSITIVE, written out because the constant is from
 * Android 13; earlier versions ignore it.
 */
internal fun copySensitive(context: Context, text: String) {
    val clip = ClipData.newPlainText("", text)
    clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
}

/** Opens the system's share sheet with [text] alone. */
private fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, null))
}
