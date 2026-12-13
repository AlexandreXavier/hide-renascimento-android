package uk.hideapp.hide

import android.content.ContentResolver
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException

/**
 * The file at [uri] as it is, never more than one byte past [limit]: the engine says a larger file
 * is too large whatever the rest of it holds, so the rest is not read.
 */
fun ContentResolver.read(uri: Uri?, limit: Int): ByteArray {
    val stream = uri?.let(::openInputStream) ?: throw FileNotFoundException(uri.toString())
    return stream.use { input ->
        val most = limit + 1
        val file = ByteArrayOutputStream()
        val chunk = ByteArray(64 * 1024)
        while (file.size() < most) {
            val read = input.read(chunk, 0, minOf(chunk.size, most - file.size()))
            if (read < 0) break
            file.write(chunk, 0, read)
        }
        file.toByteArray()
    }
}
