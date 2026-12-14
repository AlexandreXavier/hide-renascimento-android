package uk.hideapp.hide.contacts

import android.content.Context
import android.content.pm.PackageManager
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.LiveData
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import uk.hideapp.hide.R
import uk.hideapp.hide.core.HideError
import uk.hideapp.hide.core.QrCode

/** The tag of what the scanner says over the camera. */
const val SCANNER_MESSAGE_TAG = "mensagem-do-leitor"

/** Whether this device has a camera to read a QR with. Without one, the code is pasted. */
fun canScanQr(context: Context): Boolean = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)

/**
 * Ler QR (QRScannerView of HIDE para iPhone e iPad): the camera, full screen, until it sees a QR
 * with a code, which [onRead] gets once. A QR without one is explained, and reading goes on.
 * «Cancelar» and the system's back call [onCancel]. The camera permission is already given.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QrScanner(onRead: (String) -> Unit, onCancel: () -> Unit) {
    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        // The dialog's window draws under the status bar: its icons follow the bar's colour.
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        val light = MaterialTheme.colorScheme.surface.luminance() > 0.5f
        SideEffect {
            window?.let { WindowCompat.getInsetsController(it, it.decorView).isAppearanceLightStatusBars = light }
        }
        var notACode by remember { mutableStateOf(false) }
        var unavailable by remember { mutableStateOf(false) }
        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = { Text(stringResource(R.string.scan_qr)) },
                    navigationIcon = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } },
                )
            },
        ) { padding ->
            Box(Modifier.fillMaxSize()) {
                Camera(
                    onRead = onRead,
                    onNotACode = { notACode = true },
                    onUnavailable = { unavailable = it },
                    modifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()),
                )
                val message =
                    when {
                        unavailable -> R.string.camera_unavailable
                        notACode -> R.string.error_qr_without_code
                        else -> R.string.scan_qr_hint
                    }
                // The iPhone's caption over the camera, on a material that lets it show through.
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(padding).padding(16.dp),
                ) {
                    Text(
                        stringResource(message),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp).testTag(SCANNER_MESSAGE_TAG),
                    )
                }
            }
        }
    }
}

/**
 * The camera's preview, and its frames read by the engine one at a time on a thread of their own,
 * the latest frame only. [onUnavailable] says whether the camera cannot be used now: it may come
 * back, when another app lets it go.
 */
@Composable
private fun Camera(
    onRead: (String) -> Unit,
    onNotACode: () -> Unit,
    onUnavailable: (Boolean) -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val read by rememberUpdatedState(onRead)
    val notACode by rememberUpdatedState(onNotACode)
    val unavailable by rememberUpdatedState(onUnavailable)
    val view = remember {
        PreviewView(context).apply {
            // A TextureView, which a dialog's window shows as reliably as the activity's.
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    AndroidView(factory = { view }, modifier = modifier)

    DisposableEffect(lifecycleOwner) {
        val main = ContextCompat.getMainExecutor(context)
        val reading = Executors.newSingleThreadExecutor()
        val done = AtomicBoolean(false)
        // The brightness of the frame being read, kept from one frame to the next on the reading thread.
        var luma = ByteArray(0)
        val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
        val analysis =
            ImageAnalysis.Builder()
                .setResolutionSelector(
                    ResolutionSelector.Builder()
                        .setResolutionStrategy(
                            ResolutionStrategy(FRAME, ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
                        )
                        .build(),
                )
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
        analysis.setAnalyzer(reading) { frame ->
            frame.use {
                if (done.get()) return@use
                val text =
                    try {
                        luma = luma(frame, luma)
                        QrCode.codeInFrame(luma, frame.width, frame.height)
                    } catch (_: HideError.QrWithoutCode) {
                        main.execute { notACode() }
                        null
                    } catch (_: HideError) {
                        null
                    }
                if (text != null && done.compareAndSet(false, true)) main.execute { read(text) }
            }
        }

        val cameras = ProcessCameraProvider.getInstance(context)
        var bound: ProcessCameraProvider? = null
        var state: LiveData<CameraState>? = null
        var disposed = false
        cameras.addListener(
            {
                if (disposed) return@addListener
                try {
                    val provider = cameras.get()
                    val selector =
                        listOf(CameraSelector.DEFAULT_BACK_CAMERA, CameraSelector.DEFAULT_FRONT_CAMERA)
                            .firstOrNull(provider::hasCamera)
                    if (selector == null) {
                        unavailable(true)
                        return@addListener
                    }
                    val camera = provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
                    bound = provider
                    state =
                        camera.cameraInfo.cameraState.also {
                            it.observe(lifecycleOwner) { now -> unavailable(now.error != null && now.type != CameraState.Type.OPEN) }
                        }
                } catch (_: Exception) {
                    // No camera service, or a camera the system cannot open.
                    unavailable(true)
                }
            },
            main,
        )

        onDispose {
            disposed = true
            state?.removeObservers(lifecycleOwner)
            bound?.unbind(preview, analysis)
            analysis.clearAnalyzer()
            reading.shutdown()
        }
    }
}

/**
 * The size of frame asked for: a QR held up to the camera is read at it, and a frame is read
 * before the next is due. The camera gives the nearest it has.
 */
private val FRAME = Size(1280, 720)

/**
 * The brightness of [frame], a byte a pixel from the top row: its Y plane, without row padding. It
 * goes in [into] when that has the frame's size, which it has from the second frame on.
 */
private fun luma(frame: ImageProxy, into: ByteArray): ByteArray {
    val plane = frame.planes[0]
    val buffer = plane.buffer.duplicate().apply { rewind() }
    val width = frame.width
    val height = frame.height
    val luma = if (into.size == width * height) into else ByteArray(width * height)
    for (row in 0 until height) {
        buffer.position(row * plane.rowStride)
        buffer.get(luma, row * width, width)
    }
    return luma
}
