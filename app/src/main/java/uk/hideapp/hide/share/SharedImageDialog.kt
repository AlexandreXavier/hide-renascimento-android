package uk.hideapp.hide.share

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import uk.hideapp.hide.FormNote
import uk.hideapp.hide.R
import uk.hideapp.hide.core.Contact
import uk.hideapp.hide.core.ExtractedMessage
import uk.hideapp.hide.explanation
import uk.hideapp.hide.extract.ActionLabel
import uk.hideapp.hide.extract.ExtractModel
import uk.hideapp.hide.extract.copySensitive

/** The extracted message's text, as the iPhone's accessibility identifier names it. */
const val SHARED_MESSAGE_TAG = "mensagem-extraida"

/**
 * The dialog «HIDE» over the app that shared the image: what it carries, and «Fechar». [contacts]
 * name the sender of a destined message, when it is saved.
 */
@Composable
fun SharedImageDialog(outcome: ExtractModel.Outcome, contacts: List<Contact>?, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.close)) } },
        title = { Text(stringResource(R.string.app_name)) },
        text = {
            // A long message scrolls inside the dialog, under its title and above «Fechar».
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SharedOutcome(outcome, contacts)
            }
        },
    )
}

@Composable
private fun SharedOutcome(outcome: ExtractModel.Outcome, contacts: List<Contact>?) {
    when (outcome) {
        // The image is read as soon as the dialog opens, so there is nothing to wait for.
        ExtractModel.Outcome.Waiting, ExtractModel.Outcome.Extracting ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.revealing), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        is ExtractModel.Outcome.Message -> SharedMessage(outcome.message, contacts)
        is ExtractModel.Outcome.Failed ->
            FormNote(stringResource(outcome.error.explanation), R.drawable.ic_warning, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun SharedMessage(message: ExtractedMessage, contacts: List<Contact>?) {
    val context = LocalContext.current
    var copied by rememberSaveable(message) { mutableStateOf(false) }
    // A destined message names its sender: by name when saved, or as unknown, with the iPhone's hint
    // to save it from the app.
    val sender = message.senderCode?.let { code -> contacts?.firstOrNull { it.code == code } }
    val unknown = message.senderCode != null && sender == null
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (sender != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.from_sender, sender.name), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (sender.isVerified) {
                    Icon(
                        painterResource(R.drawable.ic_verified_filled),
                        contentDescription = stringResource(R.string.verified),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        } else if (unknown) {
            Text(stringResource(R.string.unknown_sender), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
        SelectionContainer {
            Text(message.text, modifier = Modifier.fillMaxWidth().testTag(SHARED_MESSAGE_TAG))
        }
        TextButton(
            onClick = {
                copySensitive(context, message.text)
                copied = true
            },
            contentPadding = ButtonDefaults.TextButtonWithIconContentPadding,
        ) {
            ActionLabel(
                if (copied) R.string.copied else R.string.copy,
                if (copied) R.drawable.ic_check else R.drawable.ic_content_copy,
            )
        }
        if (unknown) {
            Text(
                stringResource(R.string.save_sender_in_app),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
