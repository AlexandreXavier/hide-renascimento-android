package uk.hideapp.hide.hide

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.hideapp.hide.Form
import uk.hideapp.hide.FormButton
import uk.hideapp.hide.FormDivider
import uk.hideapp.hide.FormFooter
import uk.hideapp.hide.FormSection
import uk.hideapp.hide.R

/**
 * Lives as long as the result's screen is on the back stack: it is cleared when the screen is left
 * for good, and not when another tab is shown or a back gesture is cancelled.
 */
class ResultScreenLeaving : ViewModel() {
    var left: () -> Unit = {}

    override fun onCleared() = left()
}

/** Where saving to the gallery stands. */
private enum class Saving { Idle, Saving, Saved, Denied, Failed }

/**
 * What Ocultar ends in (HiddenResultView of HIDE para iPhone e iPad): the image that carries the
 * message, to share or to keep. Nothing reaches this screen that was not reopened and checked
 * first. [onBack] goes back to Ocultar, as «Nova mensagem» does: leaving this screen is
 * [HideModel.resultClosed], which empties Ocultar once the image has left the app.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HiddenResultScreen(model: HideModel, onBack: () -> Unit) {
    val result by model.result.collectAsStateWithLifecycle()
    val delivered by model.resultDelivered.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var saving by rememberSaveable { mutableStateOf(Saving.Idle) }
    val hidden = result

    val save: () -> Unit = {
        val file = hidden?.file
        if (file != null) {
            saving = Saving.Saving
            scope.launch {
                saving =
                    try {
                        withContext(Dispatchers.IO) { saveToGallery(context.applicationContext, file) }
                        model.delivered()
                        Saving.Saved
                    } catch (_: IOException) {
                        Saving.Failed
                    } catch (_: SecurityException) {
                        Saving.Denied
                    }
            }
        }
    }
    // Android 8 and 9 only: the gallery takes the image without a permission from Android 10.
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) save() else saving = Saving.Denied
        }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.hidden_message)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        if (hidden == null) return@Scaffold
        Form(padding) {
            FormSection(
                footer = { FormFooter(pixelSize(R.string.hidden_size_send_as_photo, hidden.image.size)) },
            ) {
                val image by produceState<ImageBitmap?>(null, hidden) {
                    value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(hidden.file.path)?.asImageBitmap() }
                }
                image?.let {
                    Image(
                        it,
                        contentDescription = stringResource(R.string.hidden_image_description),
                        contentScale = ContentScale.Fit,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp)
                                .padding(16.dp)
                                .clip(RoundedCornerShape(8.dp)),
                    )
                }
            }
            FormSection(
                footer =
                    when (saving) {
                        Saving.Denied -> ({ FormFooter(stringResource(R.string.gallery_denied), error = true) })
                        Saving.Failed -> ({ FormFooter(stringResource(R.string.save_to_gallery_failed), error = true) })
                        else -> null
                    },
            ) {
                FormButton(stringResource(R.string.share), R.drawable.ic_share) { shareImage(context, hidden.file) }
                FormDivider()
                val saved = saving == Saving.Saved
                FormButton(
                    stringResource(if (saved) R.string.saved_to_gallery else R.string.save_to_gallery),
                    if (saved) R.drawable.ic_check else R.drawable.ic_download,
                    enabled = saving != Saving.Saving && !saved,
                ) {
                    val granted =
                        !galleryNeedsPermission ||
                            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                            PackageManager.PERMISSION_GRANTED
                    if (granted) save() else permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }
                // Once the image has left the app, the message is done with.
                if (delivered) {
                    FormDivider()
                    FormButton(stringResource(R.string.new_message), R.drawable.ic_edit_square, onClick = onBack)
                }
            }
        }
    }
}
