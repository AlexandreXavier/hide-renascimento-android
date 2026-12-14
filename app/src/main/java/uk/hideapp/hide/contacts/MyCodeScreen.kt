package uk.hideapp.hide.contacts

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uk.hideapp.hide.Form
import uk.hideapp.hide.FormButton
import uk.hideapp.hide.FormDivider
import uk.hideapp.hide.FormFooter
import uk.hideapp.hide.FormNote
import uk.hideapp.hide.FormSection
import uk.hideapp.hide.R
import uk.hideapp.hide.core.QrCode
import uk.hideapp.hide.explanation

/** The tag of the link's text, as the iPhone's accessibility identifier names it. */
const val MY_CODE_LINK_TAG = "ligacao-do-meu-codigo"

/**
 * O meu código (MyCodeView of HIDE para iPhone e iPad): what creating the identity of this device
 * means, and the code to share once it exists, as a QR and as a link. Next to the list of contacts,
 * the screen has no arrow back: [showsBack] is false.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyCodeScreen(model: IdentityModel, onBack: () -> Unit, showsBack: Boolean = true) {
    val state by model.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.my_code)) },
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
        Form(padding) {
            when (val identity = state) {
                // A moment, while the Keystore opens the identity: nothing yet rather than a flash.
                IdentityModel.State.Reading -> {}
                IdentityModel.State.None -> CreateIdentitySection(model)
                is IdentityModel.State.Ready -> MyCodeSection(identity.link)
            }
        }
    }
}

/**
 * What a person reads before there is an identity, and the one button that creates it. [reason] says
 * what the identity is for here.
 */
@Composable
fun CreateIdentitySection(model: IdentityModel, @StringRes reason: Int = R.string.create_identity_hint) {
    val failure by model.failure.collectAsStateWithLifecycle()
    FormSection(
        header = stringResource(R.string.my_identity),
        footer = {
            val error = failure
            if (error != null) {
                FormFooter(stringResource(error.explanation), error = true)
            } else {
                FormFooter(stringResource(R.string.open_messages_need_no_identity))
            }
        },
    ) {
        Text(stringResource(reason), modifier = Modifier.padding(16.dp))
        FormDivider(start = 16.dp)
        // Android adds what the iPhone does not lose: uninstalling deletes the identity (ADR-0003).
        FormNote(
            stringResource(R.string.identity_belongs_to_device) + " " + stringResource(R.string.uninstall_deletes_identity),
            R.drawable.ic_smartphone,
            Modifier.padding(16.dp),
        )
        FormDivider(start = 16.dp)
        FormButton(stringResource(R.string.create_identity), icon = null, onClick = model::create)
    }
}

/** The code of this device: its QR, its link, and how to share the link. */
@Composable
private fun MyCodeSection(link: String) {
    val context = LocalContext.current
    // Copied again for another link only.
    var copied by rememberSaveable(link) { mutableStateOf(false) }
    FormSection(footer = { FormFooter(stringResource(R.string.my_code_link_hint)) }) {
        LinkQr(link)
        FormDivider(start = 16.dp)
        SelectionContainer {
            Text(
                link,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.fillMaxWidth().padding(16.dp).testTag(MY_CODE_LINK_TAG),
            )
        }
        FormDivider(start = 16.dp)
        FormButton(stringResource(R.string.share_link), R.drawable.ic_share) { shareLink(context, link) }
        FormDivider()
        FormButton(
            stringResource(if (copied) R.string.link_copied else R.string.copy_link),
            if (copied) R.drawable.ic_check else R.drawable.ic_content_copy,
        ) {
            copyLink(context, link)
            copied = true
        }
    }
}

/**
 * The QR of [link], drawn by the engine one pixel per module and scaled up without smoothing: dark
 * on white whatever the theme, so any camera reads it, at most 260 dp wide as on the iPhone.
 */
@Composable
private fun LinkQr(link: String) {
    val qr by produceState<ImageBitmap?>(null, link) {
        value =
            withContext(Dispatchers.Default) {
                QrCode.png(link)?.let { png -> BitmapFactory.decodeByteArray(png, 0, png.size)?.asImageBitmap() }
            }
    }
    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        qr?.let {
            Image(
                it,
                contentDescription = stringResource(R.string.my_code_qr),
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.None,
                modifier =
                    Modifier
                        .widthIn(max = 260.dp)
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .background(Color.White, RoundedCornerShape(12.dp))
                        .padding(12.dp),
            )
        }
    }
}

/** Opens the system's share sheet with [link] alone. */
private fun shareLink(context: Context, link: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link)
    context.startActivity(Intent.createChooser(send, null))
}

/** Copies [link]. It is made to be shared, so it is not marked as sensitive. */
private fun copyLink(context: Context, link: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", link))
}
