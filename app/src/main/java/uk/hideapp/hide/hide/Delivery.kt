package uk.hideapp.hide.hide

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Opens the system's share sheet with the PNG [file] alone: no caption and no text from the app goes
 * with it. When a destination is chosen, [ShareChosenReceiver] says so.
 */
fun shareImage(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send =
        Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // The clip is what grants the destination the file, and what the sheet previews.
    send.clipData = ClipData.newRawUri(null, uri)
    // Mutable, so that the share sheet can add the destination chosen; the intent is explicit.
    val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
    val chosen =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, ShareChosenReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or mutable,
        )
    context.startActivity(Intent.createChooser(send, null, chosen.intentSender))
}

/**
 * Told by the share sheet that a destination was chosen for the image. The Android share sheet says
 * which destination was chosen, not whether the sharing finished there.
 */
class ShareChosenReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        chosen.tryEmit(Unit)
    }

    companion object {
        private val chosen = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

        /** Each time a destination is chosen in the share sheet. */
        val destinations: SharedFlow<Unit> = chosen.asSharedFlow()
    }
}

/** Whether saving to the gallery needs the storage permission: on Android 8 and 9. */
val galleryNeedsPermission: Boolean
    get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q

/**
 * Adds the PNG [file] to the gallery as it is, under its own name. Writing it as a picture would
 * encode it again and lose the message. Blocking: call it off the main thread.
 *
 * @throws IOException when it could not be saved.
 */
fun saveToGallery(context: Context, file: File) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val resolver = context.contentResolver
        val values =
            ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, file.name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: throw IOException("The gallery took no new image.")
        try {
            (resolver.openOutputStream(uri) ?: throw IOException("The gallery gave nowhere to write.")).use { file.inputStream().use { input -> input.copyTo(it) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        } catch (failure: IOException) {
            resolver.delete(uri, null, null)
            throw failure
        }
    } else {
        @Suppress("DEPRECATION")
        val pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        if (!pictures.isDirectory && !pictures.mkdirs()) throw IOException("No folder for pictures.")
        // «imagem.png», then «imagem (1).png», as the gallery names them from Android 10.
        val name = file.nameWithoutExtension
        val saved = generateSequence(0) { it + 1 }.map { n -> File(pictures, if (n == 0) file.name else "$name ($n).png") }.first { !it.exists() }
        file.copyTo(saved)
        MediaScannerConnection.scanFile(context, arrayOf(saved.path), arrayOf("image/png"), null)
    }
}
