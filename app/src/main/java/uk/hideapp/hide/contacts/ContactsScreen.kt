package uk.hideapp.hide.contacts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uk.hideapp.hide.Form
import uk.hideapp.hide.FormButton
import uk.hideapp.hide.FormDivider
import uk.hideapp.hide.FormFooter
import uk.hideapp.hide.FormLink
import uk.hideapp.hide.FormSection
import uk.hideapp.hide.R
import uk.hideapp.hide.TabScreen
import uk.hideapp.hide.core.Contact
import uk.hideapp.hide.explanation
import uk.hideapp.hide.selectedRow
import uk.hideapp.hide.selectedRowColor

/**
 * Contactos (ContactsView of HIDE para iPhone e iPad): «O meu código» on top, then the contacts by
 * name, and «Adicionar contacto», which opens in a bottom sheet. [onContact] opens a contact by its
 * code. [selected] is what the column beside the list shows, when there is one: [MY_CODE_SELECTED]
 * or a contact's code.
 */
@Composable
fun ContactsScreen(contacts: ContactsModel, onMyCode: () -> Unit, onContact: (String) -> Unit, selected: String? = null) {
    val all by contacts.all.collectAsStateWithLifecycle()
    val failure by contacts.failure.collectAsStateWithLifecycle()
    var adding by rememberSaveable { mutableStateOf(false) }
    TabScreen(R.string.contacts) { padding ->
        Form(padding) {
            FormSection {
                FormLink(stringResource(R.string.my_code), R.drawable.ic_qr_code_2, selected = selected == MY_CODE_SELECTED, onClick = onMyCode)
            }
            FormSection(
                header = stringResource(R.string.contacts),
                footer = {
                    val error = failure
                    if (error != null) {
                        FormFooter(stringResource(error.explanation), error = true)
                    } else if (all?.isEmpty() == true) {
                        FormFooter(stringResource(R.string.contacts_empty))
                    }
                },
            ) {
                all.orEmpty().forEach { contact ->
                    ContactRow(contact, selected = selected == contact.code) { onContact(contact.code) }
                    FormDivider(start = 16.dp)
                }
                FormButton(stringResource(R.string.add_contact), R.drawable.ic_add) { adding = true }
            }
        }
    }
    if (adding) AddContactSheet(contacts, onClose = { adding = false })
}

/** A contact in the list: its name, and the seal when it is verified. */
@Composable
private fun ContactRow(contact: Contact, selected: Boolean, onClick: () -> Unit) {
    ListItem(
        // The seal right after the name, as on the iPhone.
        headlineContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(contact.name, modifier = Modifier.weight(1f, fill = false))
                if (contact.isVerified) {
                    Icon(
                        painterResource(R.drawable.ic_verified_filled),
                        contentDescription = stringResource(R.string.verified),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = selectedRowColor(selected)),
        modifier = Modifier.clickable(onClick = onClick).selectedRow(selected),
    )
}
