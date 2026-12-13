package uk.hideapp.hide.contacts

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import uk.hideapp.hide.Form
import uk.hideapp.hide.FormLink
import uk.hideapp.hide.FormSection
import uk.hideapp.hide.R
import uk.hideapp.hide.TabScreen

/**
 * Contactos (ContactsView of HIDE para iPhone e iPad): «O meu código» on top. The contacts come with
 * issue #6.
 */
@Composable
fun ContactsScreen(onMyCode: () -> Unit) {
    TabScreen(R.string.contacts) { padding ->
        Form(padding) {
            FormSection {
                FormLink(stringResource(R.string.my_code), R.drawable.ic_qr_code_2, onClick = onMyCode)
            }
        }
    }
}
