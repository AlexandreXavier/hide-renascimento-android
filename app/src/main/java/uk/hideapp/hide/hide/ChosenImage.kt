package uk.hideapp.hide.hide

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import uk.hideapp.hide.hasTwoColumns
import androidx.exifinterface.media.ExifInterface
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.roundToInt

/** The longest side of a preview, as the iPhone makes them. */
private const val PREVIEW_SIDE = 720

/** Where a chosen image is shown, for the tests. */
const val CHOSEN_IMAGE_TAG = "imagem-escolhida"

/**
 * A chosen image as the screen shows it (ChosenImage of HIDE para iPhone e iPad): large where it has
 * a column to itself, as wide as the column and at most 360 dp high, whole; small in a row of one
 * column, a 64 dp square filled with it. Its corners are rounded either way.
 */
@Composable
fun ChosenImage(image: ImageBitmap, modifier: Modifier = Modifier) {
    if (hasTwoColumns()) {
        Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Image(
                image,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier =
                    Modifier
                        .heightIn(max = 360.dp)
                        .aspectRatio(image.width.toFloat() / image.height)
                        .clip(RoundedCornerShape(8.dp))
                        .testTag(CHOSEN_IMAGE_TAG),
            )
        }
    } else {
        Image(
            image,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.size(64.dp).clip(RoundedCornerShape(8.dp)).testTag(CHOSEN_IMAGE_TAG),
        )
    }
}

/**
 * A small copy of the image in [file] to show on the screen, upright by its EXIF orientation; null
 * when the system does not open it. It is only shown: the engine opens the file itself.
 */
fun preview(file: ByteArray): ImageBitmap? =
    try {
        val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) decoded(file) else legacy(file)
        bitmap?.asImageBitmap()
    } catch (_: Exception) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }

/**
 * Whether [file] is a HEIF image, HEIC among them: an ISO box file whose `ftyp` names one of
 * HEIF's brands.
 */
fun isHeif(file: ByteArray): Boolean {
    if (file.size < 12 || String(file, 4, 4, Charsets.US_ASCII) != "ftyp") return false
    return String(file, 8, 4, Charsets.US_ASCII) in setOf("heic", "heix", "heim", "heis", "hevc", "hevx", "hevm", "hevs", "mif1", "msf1")
}

/** ImageDecoder, which turns the image upright by itself. */
@RequiresApi(Build.VERSION_CODES.P)
private fun decoded(file: ByteArray): Bitmap =
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(file))) { decoder, info, _ ->
        val (width, height) = info.size.width to info.size.height
        val scale = PREVIEW_SIDE.toDouble() / max(width, height)
        if (scale < 1) decoder.setTargetSize(max(1, (width * scale).roundToInt()), max(1, (height * scale).roundToInt()))
    }

/** BitmapFactory before Android 9, which does not turn the image upright by itself. */
private fun legacy(file: ByteArray): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(file, 0, file.size, bounds)
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= PREVIEW_SIDE) sample *= 2
    val bitmap = BitmapFactory.decodeByteArray(file, 0, file.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    val turn = Matrix()
    when (ExifInterface(file.inputStream()).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> turn.setScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> turn.setRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> turn.setScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> turn.apply { setRotate(90f) }.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_90 -> turn.setRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE -> turn.apply { setRotate(-90f) }.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_270 -> turn.setRotate(-90f)
        else -> return bitmap
    }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, turn, true)
}
