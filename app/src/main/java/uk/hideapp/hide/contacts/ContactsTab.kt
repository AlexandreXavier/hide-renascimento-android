package uk.hideapp.hide.contacts

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import uk.hideapp.hide.R
import uk.hideapp.hide.hasTwoColumns

/** What the list's neighbour shows for «O meu código»; anything else it shows is a contact's code. */
const val MY_CODE_SELECTED = "o-meu-codigo"

/** The column beside the list of contacts, for the tests. */
const val CONTACT_DETAIL_COLUMN_TAG = "coluna-do-detalhe"

/**
 * The tab Contactos (the NavigationSplitView of ContactsView of HIDE para iPhone e iPad): the list,
 * and what was chosen in it. Side by side where the window is wide enough, both always in view; on a
 * phone, one after the other, and back to the list leaves what was chosen.
 *
 * What was chosen is kept as the window changes width, so a contact open on a phone is still open
 * beside the list once the window widens, and the other way round.
 */
@Composable
fun ContactsTab(contacts: ContactsModel, identity: IdentityModel) {
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val twoColumns = hasTwoColumns()
    val list =
        @Composable {
            ContactsScreen(
                contacts,
                onMyCode = { selected = MY_CODE_SELECTED },
                onContact = { selected = it },
                selected = selected.takeIf { twoColumns },
            )
        }
    val detail =
        @Composable { chosen: String ->
            // One screen for each choice: another contact is another screen, with its own state.
            key(chosen) {
                if (chosen == MY_CODE_SELECTED) {
                    MyCodeScreen(identity, onBack = { selected = null }, showsBack = !twoColumns)
                } else {
                    ContactDetailScreen(
                        chosen,
                        contacts,
                        identity,
                        // A removed contact leaves the column empty.
                        onBack = { if (selected == chosen) selected = null },
                        showsBack = !twoColumns,
                        // A replaced code is a new identity for the same row.
                        onCodeReplaced = { selected = it },
                    )
                }
            }
        }

    if (twoColumns) {
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(2f)) { list() }
            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Box(Modifier.weight(3f).testTag(CONTACT_DETAIL_COLUMN_TAG)) {
                selected?.let { detail(it) } ?: NothingChosen()
            }
        }
    } else {
        val chosen = selected
        if (chosen == null) {
            list()
        } else {
            BackHandler { selected = null }
            detail(chosen)
        }
    }
}

/** The column beside the list before anything is chosen in it: the iPhone's ContentUnavailableView. */
@Composable
private fun NothingChosen() {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painterResource(R.drawable.ic_group),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(48.dp),
        )
        Text(stringResource(R.string.contacts), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(R.string.choose_contact_prompt),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
