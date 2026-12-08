package com.snapmap.app.ui.screens.camera

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.FlipCameraAndroid
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsNotFixed
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.snapmap.app.R
import com.snapmap.app.ui.components.pressScale
import com.snapmap.app.util.PermissionUtil
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun CameraScreen(
    onClose: () -> Unit,
    onPhotoReady: (photoPath: String) -> Unit,
    viewModel: CameraViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    var hasCamera by remember { mutableStateOf(PermissionUtil.hasCamera(context)) }
    var cameraDenied by remember { mutableStateOf(false) }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCamera = granted
        cameraDenied = !granted
    }
    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        viewModel.refreshPermissions()
    }

    // Cek ulang izin setiap kembali ke layar (mis. setelah dari Pengaturan Android)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasCamera = PermissionUtil.hasCamera(context)
        viewModel.refreshPermissions()
    }
    LaunchedEffect(Unit) {
        if (!hasCamera) cameraLauncher.launch(Manifest.permission.CAMERA)
    }
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is CameraEvent.OpenEditor -> onPhotoReady(event.photoPath)
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (hasCamera) {
            CameraContent(
                viewModel = viewModel,
                onClose = onClose,
                onRequestLocation = {
                    locationLauncher.launch(
                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                    )
                },
            )
        } else {
            CameraPermissionContent(
                showSettings = cameraDenied,
                onRequest = { cameraLauncher.launch(Manifest.permission.CAMERA) },
                onOpenSettings = { context.startActivity(PermissionUtil.appSettingsIntent(context)) },
                onClose = onClose,
            )
        }
    }
}

@Composable
private fun CameraContent(
    viewModel: CameraViewModel,
    onClose: () -> Unit,
    onRequestLocation: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val gpsStatus by viewModel.gpsStatus.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val captureError = stringResource(R.string.camera_capture_failed)

    // LifecycleCameraController: CameraX otomatis mengikuti lifecycle layar (buka/tutup kamera)
    val controller = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(LifecycleCameraController.IMAGE_CAPTURE)
            imageCaptureFlashMode = ImageCapture.FLASH_MODE_OFF
        }
    }
    DisposableEffect(lifecycleOwner) {
        controller.bindToLifecycle(lifecycleOwner)
        onDispose { controller.unbind() }
    }

    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
    var useFront by remember { mutableStateOf(false) }
    val flashOverlay = remember { Animatable(0f) }

    LaunchedEffect(uiState.errorMessage) {
        if (uiState.errorMessage != null) {
            snackbarHostState.showSnackbar(captureError)
            viewModel.clearError()
        }
    }

    fun capture() {
        if (uiState.isCapturing) return
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            flashOverlay.snapTo(0.85f)
            flashOverlay.animateTo(0f, tween(350))
        }
        val file = viewModel.onShutterPressed(isFrontCamera = useFront)
        controller.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) = viewModel.onPhotoCaptured(file)
                override fun onError(exception: ImageCaptureException) = viewModel.onCaptureFailed(exception.message)
            },
        )
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    this.controller = controller
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Kilatan putih saat memotret
        Box(
            Modifier
                .fillMaxSize()
                .alpha(flashOverlay.value)
                .background(Color.White)
        )

        // ---- Bar atas: tutup, status GPS, flash ----
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassIconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close))
            }
            Spacer(Modifier.weight(1f))
            GpsChip(status = gpsStatus, onRequestPermission = onRequestLocation)
            Spacer(Modifier.weight(1f))
            GlassIconButton(onClick = {
                flashMode = when (flashMode) {
                    ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_ON
                    ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_AUTO
                    else -> ImageCapture.FLASH_MODE_OFF
                }
                controller.imageCaptureFlashMode = flashMode
            }) {
                AnimatedContent(
                    targetState = flashMode,
                    transitionSpec = { (scaleIn() + fadeIn()) togetherWith fadeOut() },
                    label = "flash",
                ) { mode ->
                    Icon(
                        when (mode) {
                            ImageCapture.FLASH_MODE_ON -> Icons.Filled.FlashOn
                            ImageCapture.FLASH_MODE_AUTO -> Icons.Filled.FlashAuto
                            else -> Icons.Filled.FlashOff
                        },
                        contentDescription = stringResource(R.string.camera_flash),
                    )
                }
            }
        }

        // ---- Kompas + kiblat ----
        val compass by viewModel.compass.collectAsStateWithLifecycle()
        CompassOverlay(
            compass = compass,
            available = viewModel.compassAvailable,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 68.dp),
        )

        // ---- Bar bawah: flip, shutter ----
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 32.dp, start = 32.dp, end = 32.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            var flipRotation by remember { mutableStateOf(0f) }
            val rotation = remember { Animatable(0f) }
            LaunchedEffect(flipRotation) { rotation.animateTo(flipRotation, tween(400)) }
            GlassIconButton(
                size = 52,
                onClick = {
                    val target = if (useFront) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
                    if (controller.hasCamera(target)) {
                        useFront = !useFront
                        controller.cameraSelector = target
                        flipRotation += 180f
                    }
                },
            ) {
                Icon(
                    Icons.Filled.FlipCameraAndroid,
                    contentDescription = stringResource(R.string.camera_flip),
                    modifier = Modifier.graphicsLayer { rotationY = rotation.value },
                )
            }

            ShutterButton(isCapturing = uiState.isCapturing, onClick = ::capture)

            Spacer(Modifier.size(52.dp))
        }

        SnackbarHost(
            snackbarHostState,
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 130.dp),
        )
    }
}

/** Tombol shutter: cincin putih, membal saat ditekan, berubah jadi loading saat memproses. */
@Composable
private fun ShutterButton(isCapturing: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val label = stringResource(R.string.camera_shutter)
    Box(
        Modifier
            .size(84.dp)
            .pressScale(interaction, 0.88f)
            .border(5.dp, Color.White, CircleShape)
            .padding(9.dp)
            .background(if (isCapturing) Color.White.copy(alpha = 0.5f) else Color.White, CircleShape)
            .clickable(interactionSource = interaction, indication = null, enabled = !isCapturing, onClickLabel = label) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        if (isCapturing) {
            CircularProgressIndicator(Modifier.size(32.dp), color = MaterialTheme.colorScheme.primary, strokeWidth = 3.dp)
        } else {
            Icon(Icons.Filled.PhotoCamera, contentDescription = label, tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun GlassIconButton(size: Int = 44, onClick: () -> Unit, content: @Composable () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    IconButton(
        onClick = onClick,
        interactionSource = interaction,
        modifier = Modifier
            .size(size.dp)
            .pressScale(interaction, 0.85f),
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = Color.Black.copy(alpha = 0.4f),
            contentColor = Color.White,
        ),
    ) { content() }
}

/** Overlay status GPS: "GPS akurat (±8 m)" / "Mencari lokasi…" / "Lokasi tidak tersedia". */
@Composable
private fun GpsChip(status: GpsStatus, onRequestPermission: () -> Unit) {
    val (icon, text, tint) = when (status) {
        is GpsStatus.Ready -> Triple(
            Icons.Filled.GpsFixed,
            status.accuracyMeters?.let { stringResource(R.string.gps_accurate, it.roundToInt()) }
                ?: stringResource(R.string.gps_ready),
            Color(0xFF5EEAD4),
        )
        GpsStatus.Searching -> Triple(Icons.Filled.GpsNotFixed, stringResource(R.string.gps_searching), Color(0xFFFDBA74))
        GpsStatus.NoPermission -> Triple(Icons.Filled.GpsOff, stringResource(R.string.gps_unavailable), Color(0xFFFCA5A5))
    }
    Row(
        Modifier
            .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(50))
            .clickable(enabled = status == GpsStatus.NoPermission, onClick = onRequestPermission)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        AnimatedContent(targetState = text, label = "gpsText") { value ->
            Text(value, color = Color.White, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun CameraPermissionContent(
    showSettings: Boolean,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
    onClose: () -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.statusBarsPadding().padding(12.dp)) {
            GlassIconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close))
            }
        }
        Column(
            Modifier
                .align(Alignment.Center)
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Filled.PhotoCamera, null, tint = Color.White, modifier = Modifier.size(64.dp))
            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(R.string.camera_permission_needed),
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            Button(onClick = onRequest) { Text(stringResource(R.string.perm_allow)) }
            if (showSettings) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onOpenSettings) {
                    Text(stringResource(R.string.open_settings), color = Color.White)
                }
            }
        }
    }
}

/**
 * Overlay kompas: piringan yang berputar (Utara selalu menunjuk Utara sebenarnya),
 * penanda kiblat 🕋, teks "45° Timur Laut", dan getar halus setiap melewati arah mata angin utama.
 */
@Composable
private fun CompassOverlay(compass: CompassUi?, available: Boolean, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (!available) {
            Text(
                stringResource(R.string.compass_unavailable),
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
            return
        }
        if (compass == null) return

        // Haptic tick saat masuk ke U/T/S/B (indeks kuadran berubah)
        val cardinal = (((compass.azimuth + 45f) % 360f) / 90f).toInt()
        var lastCardinal by remember { mutableIntStateOf(cardinal) }
        LaunchedEffect(cardinal) {
            if (cardinal != lastCardinal) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                lastCardinal = cardinal
            }
        }

        val accent = MaterialTheme.colorScheme.secondary
        Box(
            Modifier
                .size(92.dp)
                .background(Color.Black.copy(alpha = 0.35f), CircleShape)
                .border(1.5.dp, Color.White.copy(alpha = 0.6f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize().padding(6.dp)) {
                val r = size.minDimension / 2f
                val c = center
                // Piringan diputar −azimuth agar huruf U menunjuk Utara sebenarnya
                rotate(degrees = -compass.azimuth, pivot = c) {
                    for (deg in 0 until 360 step 30) {
                        val long = deg % 90 == 0
                        val rad = Math.toRadians(deg.toDouble() - 90)
                        val outer = androidx.compose.ui.geometry.Offset(
                            c.x + (r * kotlin.math.cos(rad)).toFloat(), c.y + (r * kotlin.math.sin(rad)).toFloat(),
                        )
                        val innerR = if (long) r * 0.78f else r * 0.88f
                        val inner = androidx.compose.ui.geometry.Offset(
                            c.x + (innerR * kotlin.math.cos(rad)).toFloat(), c.y + (innerR * kotlin.math.sin(rad)).toFloat(),
                        )
                        drawLine(if (deg == 0) Color(0xFFEF4444) else Color.White, inner, outer, strokeWidth = if (long) 4f else 2f)
                    }
                    // Penanda kiblat: titik hijau di tepi piringan
                    compass.qibla?.let { q ->
                        val rad = Math.toRadians(q.toDouble() - 90)
                        drawCircle(
                            Color(0xFF22C55E), radius = 6.dp.toPx(),
                            center = androidx.compose.ui.geometry.Offset(
                                c.x + (r * 0.7f * kotlin.math.cos(rad)).toFloat(), c.y + (r * 0.7f * kotlin.math.sin(rad)).toFloat(),
                            ),
                        )
                    }
                }
                // Jarum tetap: arah hadap kamera (atas layar)
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(c.x, c.y - r * 0.62f)
                    lineTo(c.x - r * 0.14f, c.y)
                    lineTo(c.x + r * 0.14f, c.y)
                    close()
                }
                drawPath(path, accent)
                drawCircle(Color.White, radius = 4.dp.toPx(), center = c)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            com.snapmap.app.util.DirectionUtil.format(compass.azimuth),
            color = Color.White,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier
                .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 4.dp),
        )
        compass.qibla?.let { q ->
            // Selisih ≤ 5° → kamera tepat menghadap kiblat
            val diff = kotlin.math.abs(com.snapmap.app.util.GeoUtil.angleDifference(compass.azimuth.toDouble(), q.toDouble()))
            Spacer(Modifier.height(4.dp))
            Text(
                "🕋 " + stringResource(R.string.compass_qibla) + " ${q.roundToInt()}°" + if (diff <= 5) " ✓" else "",
                color = if (diff <= 5) Color(0xFF22C55E) else Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
        if (compass.needsCalibration) {
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.compass_calibrate),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(horizontal = 32.dp)
                    .background(Color(0xFFF59E0B).copy(alpha = 0.85f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}
