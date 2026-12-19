package app.songline.ui.game

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import app.songline.R
import app.songline.theme.LocalSongTheme
import app.songline.ui.components.*
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun ScannerScreen(
    torchDefault: Boolean,
    onCode: (String) -> Unit,
    onManual: (Int, String?) -> Unit,
    onClose: () -> Unit,
) {
    val ctx = LocalContext.current
    val t = LocalSongTheme.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var denied by remember { mutableStateOf(false) }
    var torch by remember { mutableStateOf(torchDefault) }
    var manual by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> granted = ok; denied = !ok }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (granted) {
            CameraPreview(torch = torch, onCode = onCode)
            ScanOverlay()
        } else {
            Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.CameraAlt, null, tint = t.neonC, modifier = Modifier.size(56.dp))
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.camera_needed), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(16.dp))
                if (denied) NeonButton(stringResource(R.string.open_app_settings), {
                    ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
                }, Modifier.fillMaxWidth(), height = 54.dp, fontSize = 15)
                else NeonButton(stringResource(R.string.grant_camera), { launcher.launch(Manifest.permission.CAMERA) }, Modifier.fillMaxWidth(), height = 54.dp, fontSize = 15)
            }
        }
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(16.dp)) {
            if (granted) RoundIconButton(if (torch) Icons.Filled.FlashOn else Icons.Filled.FlashOff, size = 48.dp) { torch = !torch }
            Spacer(Modifier.weight(1f))
            RoundIconButton(Icons.Filled.Close, size = 48.dp, onClick = onClose)
        }
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.scan_hint), color = Color.White.copy(alpha = 0.85f), fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            NeonButton(stringResource(R.string.enter_number), { manual = true }, Modifier.fillMaxWidth(), ButtonStyle.OUTLINE, 52.dp, icon = Icons.Filled.Keyboard, fontSize = 15)
        }
    }

    if (manual) {
        var number by remember { mutableStateOf("") }
        SongDialog(
            onDismiss = { manual = false }, title = stringResource(R.string.enter_number),
            confirmText = stringResource(R.string.ok),
            onConfirm = { number.toIntOrNull()?.let { manual = false; onManual(it, null) } },
            dismissText = stringResource(R.string.cancel),
        ) {
            Text(stringResource(R.string.enter_number_hint))
            Spacer(Modifier.height(10.dp))
            SongField(number, { number = it.filter { c -> c.isDigit() }.take(6) }, stringResource(R.string.card_number), keyboardType = KeyboardType.Number)
        }
    }
}

@Composable
private fun CameraPreview(torch: Boolean, onCode: (String) -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val handled = remember { AtomicBoolean(false) }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val scanner = remember {
        BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build())
    }
    var camera by remember { mutableStateOf<Camera?>(null) }
    val currentOnCode by rememberUpdatedState(onCode)

    DisposableEffect(Unit) {
        onDispose {
            runCatching { scanner.close() }
            executor.shutdown()
        }
    }
    LaunchedEffect(torch, camera) { camera?.cameraControl?.enableTorch(torch) }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            val view = PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                val provider = future.get()
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                analysis.setAnalyzer(executor) { proxy ->
                    @Suppress("UnsafeOptInUsageError")
                    val media = proxy.image
                    if (media == null || handled.get()) {
                        proxy.close()
                    } else {
                        val img = InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees)
                        scanner.process(img)
                            .addOnSuccessListener { codes ->
                                val raw = codes.firstOrNull { !it.rawValue.isNullOrBlank() }?.rawValue
                                if (raw != null && handled.compareAndSet(false, true)) currentOnCode(raw)
                            }
                            .addOnCompleteListener { proxy.close() }
                    }
                }
                try {
                    provider.unbindAll()
                    camera = provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                } catch (_: Exception) {
                }
            }, ContextCompat.getMainExecutor(context))
            view
        },
    )
}

@Composable
private fun ScanOverlay() {
    val t = LocalSongTheme.current
    val tr = rememberInfiniteTransition(label = "scan")
    val line by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Reverse), label = "line")
    Canvas(Modifier.fillMaxSize()) {
        val side = size.width * 0.72f
        val left = (size.width - side) / 2f
        val top = size.height * 0.30f
        val len = side * 0.16f
        val sw = 3.dp.toPx()
        val c = t.neonC
        fun corner(x: Float, y: Float, dx: Float, dy: Float) {
            for (k in 1..4) drawLine(c.copy(alpha = 0.08f * k), Offset(x, y), Offset(x + dx * len, y), sw + (5 - k) * 3f, StrokeCap.Round)
            drawLine(Color.White, Offset(x, y), Offset(x + dx * len, y), sw, StrokeCap.Round)
            drawLine(Color.White, Offset(x, y), Offset(x, y + dy * len), sw, StrokeCap.Round)
        }
        corner(left, top, 1f, 1f)
        corner(left + side, top, -1f, 1f)
        corner(left, top + side, 1f, -1f)
        corner(left + side, top + side, -1f, -1f)
        if (t.animations) {
            val y = top + side * line
            drawLine(c.copy(alpha = 0.7f), Offset(left + 8.dp.toPx(), y), Offset(left + side - 8.dp.toPx(), y), 2.dp.toPx(), StrokeCap.Round)
        }
    }
}
