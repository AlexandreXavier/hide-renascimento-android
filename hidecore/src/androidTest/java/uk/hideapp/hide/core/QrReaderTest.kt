package uk.hideapp.hide.core

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The QR of another person's code read by the engine in what a camera sees: the brightness of a
 * frame, larger than the QR, which is small, off-centre and turned in it.
 */
@RunWith(AndroidJUnit4::class)
class QrReaderTest {
    private val link = Identity.link(WebFixtures.testIdentity("destinatario").getString("code"))

    /** The QR of «O meu código» on another Android. */
    @Test
    fun theQrOfMyCodeOnAnAndroidIsRead() {
        assertEquals(link, read(frame(drawn(checkNotNull(QrCode.png(link, scale = 4))))))
    }

    /** The QR on an iPhone's «O meu código», in its screenshot, reads as a second reader reads it. */
    @Test
    fun theQrOfMyCodeOnAnIphoneIsRead() {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val capture = assets.open("android/o-meu-codigo-iphone.png").use { BitmapFactory.decodeStream(it) }
        val expected = zxing(capture)
        assertTrue(expected, Contacts.containsCode(expected))
        assertEquals(expected, read(frame(capture, scale = 0.24f, turned = 8f)))
    }

    /** The HIDE web draws its QR with a library of its own: the same link, other modules. */
    @Test
    fun aQrDrawnByAnotherLibraryIsRead() {
        assertEquals(link, read(frame(qr(link))))
    }

    /** A code alone, without its link, counts as it does when pasted. */
    @Test
    fun aCodeAloneIsRead() {
        val code = WebFixtures.testIdentity("terceira").getString("code")
        assertEquals(code, read(frame(qr(code))))
    }

    /** Of two QR codes in view, the one with a code is read. */
    @Test
    fun theQrWithACodeIsReadBesideAnother() {
        val frame = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
        Canvas(frame).apply {
            drawColor(Color.rgb(190, 190, 185))
            drawBitmap(qr("https://example.org/"), 80f, 160f, null)
            drawBitmap(qr(link), 700f, 160f, null)
        }
        assertEquals(link, read(frame))
    }

    @Test
    fun aQrWithoutACodeIsExplained() {
        assertThrows(HideError.QrWithoutCode::class.java) { read(frame(qr("https://example.org/"))) }
    }

    @Test
    fun aFrameWithoutAQrHasNone() {
        val frame = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
        Canvas(frame).drawColor(Color.rgb(120, 130, 125))
        assertThrows(HideError.NoQrCode::class.java) { read(frame) }
    }

    /** What a frame's brightness says is not a frame: nothing is read in it. */
    @Test
    fun aFrameOfTheWrongSizeHasNoImage() {
        assertThrows(HideError.InvalidImage::class.java) { QrCode.codeInFrame(ByteArray(10), 4, 4) }
        assertThrows(HideError.InvalidImage::class.java) { QrCode.codeInFrame(ByteArray(0), 0, 0) }
    }

    /** Reads [frame] by its brightness, as the camera hands it over. */
    private fun read(frame: Bitmap): String {
        val pixels = IntArray(frame.width * frame.height)
        frame.getPixels(pixels, 0, frame.width, 0, 0, frame.width, frame.height)
        val luma = ByteArray(pixels.size) { i ->
            val p = pixels[i]
            ((Color.red(p) * 299 + Color.green(p) * 587 + Color.blue(p) * 114) / 1000).toByte()
        }
        return QrCode.codeInFrame(luma, frame.width, frame.height)
    }

    /** A 1280 × 720 frame with [image] in it, [scale]d, turned by [turned] degrees and off-centre. */
    private fun frame(image: Bitmap, scale: Float = 1f, turned: Float = 30f): Bitmap {
        val frame = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
        Canvas(frame).apply {
            drawColor(Color.rgb(190, 190, 185))
            translate(560f, 380f)
            rotate(turned)
            scale(scale, scale)
            drawBitmap(image, -image.width / 2f, -image.height / 2f, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        return frame
    }

    /** The PNG [png] as a bitmap. */
    private fun drawn(png: ByteArray): Bitmap = BitmapFactory.decodeByteArray(png, 0, png.size)

    /** A QR of [text] drawn by ZXing, 360 px wide with its white border. */
    private fun qr(text: String): Bitmap {
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 360, 360)
        val bitmap = Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) bitmap.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
        }
        return bitmap
    }

    /** The text ZXing reads in [image]. */
    private fun zxing(image: Bitmap): String {
        val pixels = IntArray(image.width * image.height)
        image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
        return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(image.width, image.height, pixels)))).text
    }
}
