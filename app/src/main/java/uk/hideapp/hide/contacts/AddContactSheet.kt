package uk.hideapp.hide.contacts

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import uk.hideapp.hide.FormButton
import uk.hideapp.hide.FormDivider
import uk.hideapp.hide.FormFooter
import uk.hideapp.hide.FormSection
import uk.hideapp.hide.R
import uk.hideapp.hide.core.Contact
import uk.hideapp.hide.core.HideError
import uk.hideapp.hide.explanation
import uk.hideapp.hide.formTextFieldColors

/** The tags of the code, its problem and the name, as the iPhone's accessibility identifiers name them. */
const val CONTACT_CODE_TAG = "codigo-do-contacto"
const val CODE_PROBLEM_TAG = "problema-do-codigo"
const val CONTACT_NAME_TAG = "nome-do-contacto"

/**
 * What is wrong with a code, or with reading one: its [explanation], the name the code is already
 * saved under when it is a repeat, and the [code] it was said of. Editing the code makes it no
 * longer apply.
 */
private data class CodeProblem(@param:StringRes val explanation: Int, val existingName: String?, val code: String)

/**
 * Adicionar contacto (AddContactView of HIDE para iPhone e iPad), in a bottom sheet: another person's
 * code saved under a name. The code comes as a link, alone, or inside any text that was pasted.
 *
 * A pasted code, or one read in a QR, is checked at once, so that one that cannot be saved is
 * explained before a name is asked for, and so is [initialCode], the code the sheet opens with: a
 * sender's, from Extrair. The camera is asked for when «Ler QR» is tapped, and never before.
 * [onSaved] is given the contact saved, as Ocultar makes it the recipient.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddContactSheet(
    contacts: ContactsModel,
    onClose: () -> Unit,
    initialCode: String? = null,
    onSaved: (Contact) -> Unit = {},
) {
    val context = LocalContext.current
    // The changes come back on the main thread, which alone may change what is shown, whatever
    // thread the composition's own context would resume them on.
    val scope = rememberCoroutineScope { Dispatchers.Main.immediate }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var code by rememberSaveable { mutableStateOf(initialCode.orEmpty()) }
    var name by rememberSaveable { mutableStateOf("") }
    var codeProblem by remember { mutableStateOf<CodeProblem?>(null) }
    var failure by remember { mutableStateOf<HideError?>(null) }
    val canScan = remember(context) { canScanQr(context) }
    var scanning by rememberSaveable { mutableStateOf(false) }

    val close: () -> Unit = { scope.launch { sheet.hide() }.invokeOnCompletion { onClose() } }

    suspend fun problem(error: HideError, text: String) =
        CodeProblem(error.explanation, if (error is HideError.DuplicateContact) contacts.nameOfContact(text) else null, text)

    fun check(text: String) {
        scope.launch {
            codeProblem =
                try {
                    contacts.checkNewCode(text)
                    null
                } catch (error: HideError) {
                    problem(error, text)
                }
        }
    }

    LaunchedEffect(Unit) { if (initialCode != null) check(initialCode) }

    fun fill(text: String) {
        code = text
        check(text)
    }

    val askForCamera =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) scanning = true else codeProblem = CodeProblem(R.string.camera_denied, null, code)
        }

    fun scan() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            scanning = true
        } else {
            askForCamera.launch(Manifest.permission.CAMERA)
        }
    }

    val canSave = code.isNotEmpty() && name.isNotEmpty()
    fun save() {
        if (!canSave) return
        val text = code
        scope.launch {
            try {
                onSaved(contacts.add(text, name))
                close()
            } catch (error: HideError) {
                when (error) {
                    is HideError.InvalidCode, is HideError.DuplicateContact, is HideError.OwnCode -> {
                        codeProblem = problem(error, text)
                        failure = null
                    }
                    else -> failure = error
                }
            }
        }
    }

    // The screen's colour behind the sections, so that they stand out as groups, as on the iPhone.
    ModalBottomSheet(onDismissRequest = onClose, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surface) {
        // The iPhone's toolbar: «Cancelar» to the left, «Guardar» to the right, the title between.
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = close) { Text(stringResource(R.string.cancel)) }
            Text(
                stringResource(R.string.add_contact),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            TextButton(onClick = ::save, enabled = canSave) { Text(stringResource(R.string.save)) }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            val codeLabel = stringResource(R.string.link_or_code)
            FormSection(
                header = stringResource(R.string.code),
                footer = {
                    val problem = codeProblem?.takeIf { it.code == code }
                    if (problem != null) {
                        val text =
                            problem.existingName?.let { stringResource(R.string.duplicate_contact_named, it) }
                                ?: stringResource(problem.explanation)
                        Text(text, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag(CODE_PROBLEM_TAG))
                    } else {
                        FormFooter(stringResource(if (canScan) R.string.add_contact_hint_with_qr else R.string.add_contact_hint))
                    }
                },
            ) {
                TextField(
                    value = code,
                    onValueChange = { text ->
                        // More than one character at once is a paste from the keyboard.
                        val pasted = text.length - code.length > 1
                        code = text
                        if (pasted) check(text)
                    },
                    placeholder = { Text(codeLabel) },
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    minLines = 1,
                    maxLines = 4,
                    keyboardOptions =
                        KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            imeAction = ImeAction.Next,
                        ),
                    colors = formTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag(CONTACT_CODE_TAG).semantics { contentDescription = codeLabel },
                )
                FormDivider(start = 16.dp)
                FormButton(stringResource(android.R.string.paste), R.drawable.ic_content_paste) {
                    clipboardText(context)?.let(::fill)
                }
                if (canScan) {
                    FormDivider(start = 16.dp)
                    FormButton(stringResource(R.string.scan_qr), R.drawable.ic_qr_code_scanner, onClick = ::scan)
                }
            }
            val nameLabel = stringResource(R.string.name)
            FormSection(
                header = nameLabel,
                footer = failure?.let { { FormFooter(stringResource(it.explanation), error = true) } },
            ) {
                TextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text(nameLabel) },
                    singleLine = true,
                    keyboardOptions =
                        KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                    colors = formTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag(CONTACT_NAME_TAG).semantics { contentDescription = nameLabel },
                )
            }
        }
    }
    if (scanning) {
        QrScanner(
            onRead = { text ->
                scanning = false
                fill(text)
            },
            onCancel = { scanning = false },
        )
    }
}

/** The text on the clipboard, if it holds any: the system says the app read it. */
private fun clipboardText(context: Context): String? {
    val clip = context.getSystemService(ClipboardManager::class.java).primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()?.takeIf { it.isNotEmpty() }
}
