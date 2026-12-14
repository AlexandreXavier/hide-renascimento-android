package uk.hideapp.hide.share

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.FileNotFoundException
import uk.hideapp.hide.core.Hide
import uk.hideapp.hide.contacts.ContactsModel
import uk.hideapp.hide.extract.ExtractModel
import uk.hideapp.hide.read
import uk.hideapp.hide.theme.HideTheme

/**
 * «Partilhar → HIDE» (the share extension of HIDE para iPhone e iPad): one image from another
 * app's share sheet, extracted in a dialog over that app. It reads only the image it is lent, and the
 * identity and contacts of this device to open a destined message and name its sender; it asks for
 * no permission and saves nothing. «Fechar» goes back to the app that shared it.
 */
class ShareActivity : ComponentActivity() {
    private val model: ExtractModel by viewModels()
    private val contacts: ContactsModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Once per image: turning the device keeps the model, and with it what was extracted.
        if (model.outcome.value == ExtractModel.Outcome.Waiting) {
            // With no image to read, the dialog says the image could not be read.
            val shared = intent
            model.extract { contentResolver.read(sharedImage(shared), Hide.EXTRACT_FILE_LIMIT) }
        }
        setContent {
            HideTheme {
                val outcome by model.outcome.collectAsStateWithLifecycle()
                val all by contacts.all.collectAsStateWithLifecycle()
                SharedImageDialog(outcome, all, onClose = ::finish)
            }
        }
    }
}

/**
 * The image an ACTION_SEND lends, as the sharing app wrote it: a copy converted on the way would not
 * carry the message. Only a content URI, which the sharing app grants; a file path would be read
 * with this app's rights instead.
 */
private fun sharedImage(intent: Intent): Uri {
    val image =
        IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
    if (image?.scheme != ContentResolver.SCHEME_CONTENT) throw FileNotFoundException(image.toString())
    return image
}
