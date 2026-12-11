package com.medpulse.app.ui.scanner

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.util.Size
import android.view.MotionEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.medpulse.app.data.encyclopedia.MedicineEncyclopedia
import com.medpulse.app.domain.i18n.LocalAppStrings
import com.medpulse.app.domain.model.MedicineInfo
import com.medpulse.app.domain.scanner.MatchedMedicineCandidate
import com.medpulse.app.domain.scanner.MedicineScannerMatcher
import com.medpulse.app.domain.scanner.OcrLineInfo
import com.medpulse.app.domain.scanner.PackagingDetails
import com.medpulse.app.domain.scanner.ScanAnalysisResult
import com.medpulse.app.ui.components.FoodTimingBadge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max

@kotlin.OptIn(ExperimentalLayoutApi::class)
@SuppressLint("ClickableViewAccessibility")
@Composable
fun TabletScannerDialog(
    onDismiss: () -> Unit,
    onInspectMedicine: (MedicineInfo) -> Unit,
    onUseMatchedMedicine: (medicine: MedicineInfo, detectedDosage: String?) -> Unit,
    onUseCustomScan: (customName: String, detectedDosage: String?) -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val recognizer = remember {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }

    var camera by remember { mutableStateOf<Camera?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var torchEnabled by remember { mutableStateOf(false) }
    var selectedZoom by remember { mutableFloatStateOf(1.0f) }
    var isProcessingCapture by remember { mutableStateOf(false) }
    var liveAnalysisEnabled by remember { mutableStateOf(true) }
    var lastFrameAnalyzedMs by remember { mutableLongStateOf(0L) }
    var liveDetectedSnippet by remember { mutableStateOf("") }
    var scanResult by remember { mutableStateOf<ScanAnalysisResult?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var expandResultsFull by remember { mutableStateOf(false) }
    val liveFrameBuffer = remember { ArrayDeque<Pair<Long, List<OcrLineInfo>>>() }

    fun triggerCenterFocus() {
        val pv = previewViewRef ?: return
        val cam = camera ?: return
        if (pv.width <= 0 || pv.height <= 0) return
        val point = pv.meteringPointFactory.createPoint(pv.width / 2f, pv.height * 0.36f)
        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
            .setAutoCancelDuration(6, TimeUnit.SECONDS)
            .build()
        cam.cameraControl.startFocusAndMetering(action)
    }

    fun applyZoom(targetZoom: Float) {
        selectedZoom = targetZoom
        val cam = camera ?: return
        val maxZoom = cam.cameraInfo.zoomState.value?.maxZoomRatio ?: 3.0f
        cam.cameraControl.setZoomRatio(targetZoom.coerceAtMost(maxZoom))
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isProcessingCapture = true
                liveAnalysisEnabled = false
                errorMessage = null
                liveFrameBuffer.clear()
                runCatching {
                    val bitmap = withContext(Dispatchers.IO) {
                        loadOrientedBitmapFromUri(context, uri, maxDimension = 2000)
                    } ?: error("Could not decode selected image.")
                    recognizeBitmapMultiPass(
                        uprightBitmap = bitmap,
                        recognizer = recognizer,
                        cropCenterForBox = false
                    )
                }.onSuccess { result ->
                    scanResult = result
                    expandResultsFull = result.isConfidentMatch || result.isLikelyPrescription || result.rawText.isNotBlank()
                }.onFailure { e ->
                    errorMessage = "Could not scan photo: ${e.message}"
                }
                isProcessingCapture = false
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                ProcessCameraProvider.getInstance(context).get().unbindAll()
            }
            recognizer.close()
            cameraExecutor.shutdown()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF0A1112)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (hasCameraPermission) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            val previewView = PreviewView(ctx).apply {
                                scaleType = PreviewView.ScaleType.FILL_CENTER
                                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            }
                            previewViewRef = previewView

                            previewView.setOnTouchListener { view, event ->
                                if (event.action == MotionEvent.ACTION_UP) {
                                    val cam = camera
                                    if (cam != null && view.width > 0 && view.height > 0) {
                                        val factory = previewView.meteringPointFactory
                                        val pt = factory.createPoint(event.x, event.y)
                                        val action = FocusMeteringAction.Builder(
                                            pt,
                                            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                                        ).setAutoCancelDuration(6, TimeUnit.SECONDS).build()
                                        cam.cameraControl.startFocusAndMetering(action)
                                    }
                                    view.performClick()
                                }
                                true
                            }

                            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                            cameraProviderFuture.addListener({
                                val cameraProvider = cameraProviderFuture.get()

                                val analysisResolution = ResolutionSelector.Builder()
                                    .setResolutionStrategy(
                                        ResolutionStrategy(
                                            Size(1600, 1200),
                                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                                        )
                                    )
                                    .build()

                                val captureResolution = ResolutionSelector.Builder()
                                    .setResolutionStrategy(
                                        ResolutionStrategy(
                                            Size(1920, 1440),
                                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                                        )
                                    )
                                    .build()

                                val preview = Preview.Builder()
                                    .setResolutionSelector(analysisResolution)
                                    .build().also {
                                        it.surfaceProvider = previewView.surfaceProvider
                                    }

                                val captureUseCase = ImageCapture.Builder()
                                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                                    .setResolutionSelector(captureResolution)
                                    .build()
                                imageCapture = captureUseCase

                                val analysisUseCase = ImageAnalysis.Builder()
                                    .setResolutionSelector(analysisResolution)
                                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                    .build()
                                    .also { analysis ->
                                        analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                                            val now = System.currentTimeMillis()
                                            if (!liveAnalysisEnabled || now - lastFrameAnalyzedMs < 550L) {
                                                imageProxy.close()
                                                return@setAnalyzer
                                            }
                                            lastFrameAnalyzedMs = now
                                            processImageProxy(
                                                imageProxy = imageProxy,
                                                mainExecutor = mainExecutor,
                                                recognizer = recognizer,
                                                onVisionText = { visionText ->
                                                    val raw = visionText.text.trim()
                                                    if (raw.isNotEmpty()) {
                                                        liveDetectedSnippet = raw.replace("\n", " ").take(90)
                                                        val frameLines = extractLineInfos(visionText)
                                                        val frameNow = System.currentTimeMillis()
                                                        liveFrameBuffer.addLast(frameNow to frameLines)
                                                        while (
                                                            liveFrameBuffer.isNotEmpty() &&
                                                            (liveFrameBuffer.size > 4 || frameNow - liveFrameBuffer.first().first > 3500L)
                                                        ) {
                                                            liveFrameBuffer.removeFirst()
                                                        }

                                                        val mergedLines = mergeOcrLines(
                                                            liveFrameBuffer.flatMap { it.second }
                                                        )
                                                        val currentAnalyzed = MedicineScannerMatcher.analyzeLines(frameLines, raw)
                                                        val mergedAnalyzed = MedicineScannerMatcher.analyzeLines(mergedLines)
                                                        val bestLive = pickBetterScanResult(currentAnalyzed, mergedAnalyzed)

                                                        if (shouldUpgradeLiveResult(scanResult, bestLive)) {
                                                            scanResult = bestLive
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                    }

                                runCatching {
                                    cameraProvider.unbindAll()
                                    val boundCamera = cameraProvider.bindToLifecycle(
                                        lifecycleOwner,
                                        CameraSelector.DEFAULT_BACK_CAMERA,
                                        preview,
                                        captureUseCase,
                                        analysisUseCase
                                    )
                                    camera = boundCamera
                                    applyZoom(selectedZoom)
                                    triggerCenterFocus()
                                }.onFailure { err ->
                                    errorMessage = "Camera unavailable: ${err.message}"
                                }
                            }, mainExecutor)
                            previewView
                        }
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(28.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = strings.cameraPermissionTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = strings.cameraPermissionBody,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                        Spacer(Modifier.height(18.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                                Text(strings.allowCamera)
                            }
                            OutlinedButton(onClick = {
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }) {
                                Text(strings.gallery, color = Color.White)
                            }
                        }
                    }
                }

                // Top Bar Controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.62f))
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                        .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close scanner", tint = Color.White)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = strings.scanTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = if (liveAnalysisEnabled) "Point at Tablet Strip, Box, or Prescription"
                            else strings.scanCapturedSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                    Row {
                        IconButton(onClick = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = strings.gallery, tint = Color.White)
                        }
                        if (hasCameraPermission) {
                            IconButton(onClick = {
                                val next = !torchEnabled
                                torchEnabled = next
                                camera?.cameraControl?.enableTorch(next)
                            }) {
                                Icon(
                                    imageVector = if (torchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                    contentDescription = "Toggle flash",
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }

                // Center Viewfinder Frame + Zoom & Focus Controls (hidden when full details expanded)
                if (hasCameraPermission && !expandResultsFull) {
                    val hasMatch = scanResult?.isConfidentMatch == true
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 74.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.88f)
                                .height(195.dp)
                                .border(
                                    width = if (hasMatch) 3.dp else 2.dp,
                                    color = if (hasMatch) Color(0xFF4CAF50)
                                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                                    shape = RoundedCornerShape(18.dp)
                                )
                        ) {
                            if (hasMatch) {
                                Surface(
                                    color = Color(0xFF1B5E20).copy(alpha = 0.88f),
                                    shape = RoundedCornerShape(bottomEnd = 10.dp, topStart = 16.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "Medicine Detected",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(1.0f to "1x", 1.5f to "1.5x", 2.0f to "2x", 3.0f to "3x").forEach { (zoomVal, label) ->
                                FilterChip(
                                    selected = selectedZoom == zoomVal,
                                    onClick = { applyZoom(zoomVal) },
                                    label = { Text(label) }
                                )
                            }
                            FilledTonalButton(onClick = { triggerCenterFocus() }) {
                                Icon(Icons.Default.CenterFocusStrong, contentDescription = "Focus", Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Focus")
                            }
                        }

                        if (liveDetectedSnippet.isNotBlank() && liveAnalysisEnabled) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.padding(horizontal = 24.dp)
                            ) {
                                Text(
                                    text = "Reading: $liveDetectedSnippet",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFB7F4F6),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                // Bottom Results & Capture Controls Sheet
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .let { mod ->
                            if (expandResultsFull) {
                                mod.fillMaxSize().padding(top = 60.dp)
                            } else {
                                mod.heightIn(max = 420.dp)
                            }
                        }
                        .background(
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
                            RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
                        )
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (errorMessage != null) {
                        Text(
                            text = errorMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    if (hasCameraPermission) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    val capture = imageCapture ?: return@Button
                                    isProcessingCapture = true
                                    liveAnalysisEnabled = false
                                    errorMessage = null
                                    liveFrameBuffer.clear()
                                    triggerCenterFocus()
                                    capture.takePicture(
                                        cameraExecutor,
                                        object : ImageCapture.OnImageCapturedCallback() {
                                            @OptIn(ExperimentalGetImage::class)
                                            override fun onCaptureSuccess(imageProxy: ImageProxy) {
                                                val rotation = imageProxy.imageInfo.rotationDegrees
                                                val rawBitmap = runCatching { imageProxy.toBitmap() }.getOrNull()
                                                imageProxy.close()

                                                if (rawBitmap == null) {
                                                    mainExecutor.execute {
                                                        errorMessage = "Could not read camera frame."
                                                        isProcessingCapture = false
                                                    }
                                                    return
                                                }

                                                scope.launch {
                                                    runCatching {
                                                        val upright = withContext(Dispatchers.Default) {
                                                            prepareUprightBitmap(rawBitmap, rotation, maxDimension = 1920)
                                                        }
                                                        recognizeBitmapMultiPass(
                                                            uprightBitmap = upright,
                                                            recognizer = recognizer,
                                                            cropCenterForBox = true
                                                        )
                                                    }.onSuccess { result ->
                                                        scanResult = result
                                                        expandResultsFull = result.isConfidentMatch || result.isLikelyPrescription || result.rawText.isNotBlank()
                                                    }.onFailure { e ->
                                                        errorMessage = "Scan failed: ${e.message}"
                                                    }
                                                    isProcessingCapture = false
                                                }
                                            }

                                            override fun onError(exception: ImageCaptureException) {
                                                mainExecutor.execute {
                                                    errorMessage = "Capture error: ${exception.message}"
                                                    isProcessingCapture = false
                                                }
                                            }
                                        }
                                    )
                                },
                                enabled = !isProcessingCapture,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (isProcessingCapture) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Scanning Multi-Pass...")
                                } else {
                                    Icon(Icons.Default.CameraAlt, contentDescription = null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(strings.captureAndScan)
                                }
                            }

                            if (!liveAnalysisEnabled || scanResult != null) {
                                OutlinedButton(onClick = {
                                    scanResult = null
                                    liveDetectedSnippet = ""
                                    errorMessage = null
                                    expandResultsFull = false
                                    liveFrameBuffer.clear()
                                    liveAnalysisEnabled = true
                                    triggerCenterFocus()
                                }) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(strings.rescan)
                                }
                            }
                        }
                    }

                    val result = scanResult
                    if (result == null) {
                        Text(
                            text = "Point camera at a tablet strip, medicine box, syrup bottle, or doctor prescription — or tap Photo icon to scan from gallery. Tap Capture for high-contrast multi-angle scan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        ScanResultDetailsSection(
                            result = result,
                            expanded = expandResultsFull,
                            onToggleExpand = { expandResultsFull = !expandResultsFull },
                            onInspectMedicine = onInspectMedicine,
                            onUseMatchedMedicine = onUseMatchedMedicine,
                            onUseCustomScan = onUseCustomScan
                        )
                    }
                }
            }
        }
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScanResultDetailsSection(
    result: ScanAnalysisResult,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onInspectMedicine: (MedicineInfo) -> Unit,
    onUseMatchedMedicine: (medicine: MedicineInfo, detectedDosage: String?) -> Unit,
    onUseCustomScan: (customName: String, detectedDosage: String?) -> Unit
) {
    val strings = LocalAppStrings.current
    var showRawOcr by remember(result.rawText) { mutableStateOf(false) }
    var userVerifiedMedicine by remember(result.rawText) { mutableStateOf<MedicineInfo?>(null) }
    var verifiedNameInput by remember(result.rawText) {
        mutableStateOf(
            result.suggestedCustomName
                ?: result.uncertainMatches.firstOrNull()?.matchedTerm
                ?: ""
        )
    }

    val verifiedCandidateList = remember(result, userVerifiedMedicine) {
        val verified = userVerifiedMedicine
        if (verified != null) {
            listOf(
                MatchedMedicineCandidate(
                    medicine = verified,
                    score = 100,
                    matchedTerm = "Verified by user",
                    confidencePercent = 100,
                    lineDosage = result.detectedDosage,
                    scheduleHint = result.overallScheduleHint
                )
            )
        } else if (result.isConfidentMatch) {
            val count = if (result.isLikelyPrescription) 5 else 3
            result.confidentMatches.take(count)
        } else {
            emptyList()
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            val heading = when {
                userVerifiedMedicine != null ->
                    "Verified Medicine Details"
                result.isLikelyPrescription && result.isConfidentMatch ->
                    "Prescription Identified (${result.confidentMatches.size} ${if (result.confidentMatches.size == 1) "medicine" else "medicines"})"
                result.isConfidentMatch ->
                    "Medicine Identified (${result.confidentMatches.first().confidencePercent}% confidence)"
                else ->
                    "Verify Medicine Name Required"
            }
            Text(
                text = heading,
                style = MaterialTheme.typography.titleSmall,
                color = if (verifiedCandidateList.isNotEmpty()) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.Bold
            )
            if (result.detectedDosage != null) {
                Text(
                    text = "Detected Strength on Label: ${result.detectedDosage}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        TextButton(onClick = onToggleExpand) {
            Icon(
                imageVector = if (expanded) Icons.Default.CloseFullscreen else Icons.Default.OpenInFull,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(if (expanded) "Show Camera" else "Full Screen")
        }
    }

    // Mandatory medical advice & AI recognition disclaimer
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = MedicineScannerMatcher.MEDICAL_SAFETY_INSTRUCTION,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }

    // Detected prescription timing banner (if e.g. 1-0-1 After Food x 5 days was printed)
    result.overallScheduleHint?.let { hint ->
        val summary = hint.formatSummary()
        if (summary.isNotBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Default.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = "Prescription / Label Schedule Read",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }
        }
    }

    if (verifiedCandidateList.isNotEmpty()) {
        if (userVerifiedMedicine != null) {
            TextButton(onClick = { userVerifiedMedicine = null }) {
                Text("Change / Verify Different Medicine Name")
            }
        }
        verifiedCandidateList.forEachIndexed { idx, candidate ->
            ScannedMedicineDetailCard(
                candidate = candidate,
                fallbackDosage = result.detectedDosage,
                extractedCompositions = result.extractedCompositions,
                packagingDetails = result.packagingDetails,
                isPrimary = idx == 0,
                onInspectMedicine = onInspectMedicine,
                onUseMatchedMedicine = onUseMatchedMedicine
            )
        }
    } else {
        // Confidence gate: do NOT output guessed medicine info when uncertain — ask user to verify first
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = if (result.rawText.isBlank()) {
                            "No Readable Medicine Text Found"
                        } else {
                            "Uncertain Recognition — Please Verify Name"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Text(
                    text = if (result.rawText.isBlank()) {
                        "Turn on Flash, move closer with 2x/3x zoom, or tap Focus directly on the brand name or box flap — or enter the medicine name below to verify it safely."
                    } else {
                        "This medicine could not be identified with high confidence from the scanned image. To prevent incorrect medical information, please confirm or type the exact name from the box or prescription below."
                    },
                    style = MaterialTheme.typography.bodySmall
                )

                OutlinedTextField(
                    value = verifiedNameInput,
                    onValueChange = { verifiedNameInput = it },
                    label = { Text("Verify or Enter Medicine / Brand Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Suggestions from uncertain OCR candidates + live encyclopedia search
                val suggestions = remember(verifiedNameInput, result) {
                    val searchHits = if (verifiedNameInput.trim().length >= 2) {
                        MedicineEncyclopedia.search(verifiedNameInput.trim()).take(4)
                    } else {
                        emptyList()
                    }
                    (result.uncertainMatches.map { it.medicine } + searchHits).distinctBy { it.id }.take(5)
                }

                if (suggestions.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Possible matches — tap to confirm if this is your medicine:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            suggestions.forEach { med ->
                                SuggestionChip(
                                    onClick = { userVerifiedMedicine = med },
                                    icon = {
                                        Icon(
                                            Icons.Default.VerifiedUser,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text("${med.genericName} (${med.brandExamples.firstOrNull().orEmpty()})")
                                    }
                                )
                            }
                        }
                    }
                }

                if (result.extractedCompositions.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Printed Composition Detected:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            result.extractedCompositions.forEach { item ->
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = listOfNotNull(item.ingredient, item.strength).joinToString(" • "),
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (result.packagingDetails.hasAnyDetails()) {
                    PackagingDetailsBlock(packagingDetails = result.packagingDetails)
                }

                val cleanVerified = verifiedNameInput.trim()
                if (cleanVerified.isNotBlank()) {
                    Button(
                        onClick = { onUseCustomScan(cleanVerified, result.detectedDosage) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.AddAlert, contentDescription = null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Confirm \"$cleanVerified\" & Add to Schedule")
                    }
                }
            }
        }
    }

    if (result.rawText.isNotBlank()) {
        TextButton(onClick = { showRawOcr = !showRawOcr }) {
            Text(if (showRawOcr) "Hide Scanned Text" else "View All Text Read by Camera")
        }
        if (showRawOcr) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = result.rawText,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScannedMedicineDetailCard(
    candidate: MatchedMedicineCandidate,
    fallbackDosage: String?,
    extractedCompositions: List<com.medpulse.app.domain.scanner.ExtractedCompositionItem>,
    packagingDetails: PackagingDetails,
    isPrimary: Boolean,
    onInspectMedicine: (MedicineInfo) -> Unit,
    onUseMatchedMedicine: (medicine: MedicineInfo, detectedDosage: String?) -> Unit
) {
    val strings = LocalAppStrings.current
    val med = candidate.medicine
    val effectiveDosage = candidate.lineDosage ?: fallbackDosage
    val requiresRx = med.requiresDoctorPrescription() || !packagingDetails.prescriptionLabelOnBox.isNullOrBlank()

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isPrimary) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            }
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            // 1. MEDICINE NAME & BRAND NAME
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "1. Medicine & Brand Name",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = med.genericName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Matched '${candidate.matchedTerm}' • ${med.drugClass} (${med.defaultForm.displayName})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Common Brands: ${med.brandExamples.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "${candidate.confidencePercent}% Match",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            HorizontalDivider()

            // 2. ACTIVE INGREDIENTS & COMPOSITION
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "2. Active Ingredients & Composition",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    med.activeIngredients.forEach { ing ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = ing,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    extractedCompositions.forEach { item ->
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "Printed: ${listOfNotNull(item.ingredient, item.strength).joinToString(" ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider()

            // 3. WHAT THE MEDICINE IS USED FOR
            NumberedDetailBlock(
                heading = "3. What This Medicine Is Used For",
                body = med.summary
            )

            // 4. DISEASES OR CONDITIONS IT TREATS
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "4. Diseases & Conditions It Treats",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    med.conditionsTreated.forEach { cond ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = cond,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider()

            // 5. RECOMMENDED DOSAGE & HOW TO TAKE IT
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "5. Dosage Reference & How To Take It",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                if (effectiveDosage != null) {
                    Text(
                        text = "Detected Label Strength: $effectiveDosage",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                candidate.scheduleHint?.let { hint ->
                    val summary = hint.formatSummary()
                    if (summary.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "Prescription Schedule Detected: $summary",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "How to take: ${med.howAndWhenToTake}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "Standard Reference Dosage (follow doctor's advice): ${med.typicalDosage}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 6. WHEN TO TAKE IT (BEFORE OR AFTER FOOD)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "6. When To Take It (Before or After Food)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                FoodTimingBadge(foodTiming = med.foodTiming)
                Text(
                    text = med.foodTiming.detailedInstruction,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            HorizontalDivider()

            // 7. POSSIBLE SIDE EFFECTS
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "7. Possible Side Effects",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Common: ${med.commonSideEffects.joinToString(" • ")}",
                    style = MaterialTheme.typography.bodySmall
                )
                if (med.seriousWarnings.isNotEmpty()) {
                    Text(
                        text = "Seek Immediate Care If: ${med.seriousWarnings.joinToString(" • ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // 8. WARNINGS AND PRECAUTIONS
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "8. Warnings & Precautions",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
                med.precautions.forEach { prec ->
                    Text("• $prec", style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    text = "Missed Dose: ${med.missedDoseGuidance}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 9. WHO SHOULD AVOID TAKING THIS MEDICINE
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "9. Who Should Avoid Taking This Medicine",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
                med.whoShouldAvoidList().forEach { group ->
                    Text("• $group", style = MaterialTheme.typography.bodySmall)
                }
            }

            // 10. DRUG INTERACTIONS WITH OTHER MEDICINES
            NumberedDetailBlock(
                heading = "10. Drug Interactions (Avoid Mixing With)",
                body = if (med.avoidWith.isNotEmpty()) {
                    med.avoidWith.joinToString(" • ")
                } else {
                    "Always review your full medicine list with a pharmacist or doctor."
                }
            )

            // 11. STORAGE INSTRUCTIONS
            NumberedDetailBlock(
                heading = "11. Storage Instructions",
                body = med.storageInstructions
            )

            // 12. EXPIRY DATE & MANUFACTURING DETAILS
            PackagingDetailsBlock(packagingDetails = packagingDetails)

            // 13. PRESCRIPTION REQUIREMENT
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "13. Doctor's Prescription Requirement",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Surface(
                    color = if (requiresRx) MaterialTheme.colorScheme.errorContainer
                    else MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = buildString {
                            append(
                                if (requiresRx) "Yes — Doctor's Prescription Required (Rx)"
                                else med.prescriptionRequirementLabel()
                            )
                            packagingDetails.prescriptionLabelOnBox?.let { boxRx ->
                                append(" • Box states: $boxRx")
                            }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (requiresRx) MaterialTheme.colorScheme.onErrorContainer
                        else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = { onInspectMedicine(med) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.viewInfo)
                }
                Button(
                    onClick = { onUseMatchedMedicine(med, effectiveDosage) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.AddAlert, contentDescription = null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.scheduleCta)
                }
            }
        }
    }
}

@Composable
private fun NumberedDetailBlock(heading: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = heading,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun PackagingDetailsBlock(packagingDetails: PackagingDetails) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = "12. Expiry Date & Manufacturing Details (From Scan)",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        if (!packagingDetails.hasAnyDetails()) {
            Text(
                text = "Not clearly visible in this scan — check the stamped foil edge or side flap of the box for Expiry Date, Mfg Date, and Batch No.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "Expiry Date: ${packagingDetails.expiryDate ?: "Not visible in scan"}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (packagingDetails.expiryDate != null) FontWeight.SemiBold else FontWeight.Normal
                    )
                    Text(
                        text = "Mfg Date: ${packagingDetails.mfgDate ?: "Not visible in scan"}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Batch / Lot No.: ${packagingDetails.batchNumber ?: "Not visible in scan"}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Manufacturer: ${packagingDetails.manufacturer ?: "Not visible in scan"}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (packagingDetails.mrp != null) {
                        Text(
                            text = "Printed MRP: ${packagingDetails.mrp}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

private fun extractLineInfos(visionText: Text): List<OcrLineInfo> =
    visionText.textBlocks.flatMap { block ->
        block.lines.map { line ->
            OcrLineInfo(
                text = line.text.trim(),
                heightPx = line.boundingBox?.height() ?: block.boundingBox?.height() ?: 0
            )
        }
    }.filter { it.text.isNotEmpty() }

private fun mergeOcrLines(allLines: List<OcrLineInfo>): List<OcrLineInfo> {
    val merged = linkedMapOf<String, OcrLineInfo>()
    for (line in allLines) {
        val clean = line.text.trim()
        if (clean.isEmpty()) continue
        val key = clean.lowercase().replace(Regex("\\s+"), " ")
        val prev = merged[key]
        if (prev == null || line.heightPx > prev.heightPx) {
            merged[key] = OcrLineInfo(text = clean, heightPx = max(line.heightPx, prev?.heightPx ?: 0))
        }
    }
    return merged.values.toList()
}

private fun shouldUpgradeLiveResult(
    current: ScanAnalysisResult?,
    incoming: ScanAnalysisResult
): Boolean {
    if (current == null) {
        return incoming.matches.isNotEmpty() ||
            !incoming.suggestedCustomName.isNullOrBlank() ||
            incoming.detectedDosage != null
    }
    if (incoming.matches.isEmpty()) return false
    if (current.matches.isEmpty()) return true
    if (incoming.matches.size > current.matches.size) return true
    val curScore = current.matches.first().score
    val newScore = incoming.matches.first().score
    if (newScore > curScore) return true
    return newScore == curScore && incoming.rawText.length > current.rawText.length + 12
}

private fun pickBetterScanResult(a: ScanAnalysisResult, b: ScanAnalysisResult): ScanAnalysisResult {
    if (a.matches.isEmpty() && b.matches.isNotEmpty()) return b
    if (b.matches.isEmpty() && a.matches.isNotEmpty()) return a
    if (a.matches.isNotEmpty() && b.matches.isNotEmpty()) {
        if (b.matches.size > a.matches.size) return b
        if (a.matches.size > b.matches.size) return a
        return if (b.matches.first().score >= a.matches.first().score) b else a
    }
    return if (b.rawText.length >= a.rawText.length) b else a
}

@OptIn(ExperimentalGetImage::class)
private fun processImageProxy(
    imageProxy: ImageProxy,
    mainExecutor: java.util.concurrent.Executor,
    recognizer: TextRecognizer,
    onVisionText: (Text) -> Unit
) {
    val mediaImage = imageProxy.image
    if (mediaImage == null) {
        imageProxy.close()
        return
    }
    val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
    recognizer.process(inputImage)
        .addOnSuccessListener(mainExecutor) { visionText ->
            onVisionText(visionText)
        }
        .addOnCompleteListener {
            imageProxy.close()
        }
}

private suspend fun recognizeBitmapMultiPass(
    uprightBitmap: Bitmap,
    recognizer: TextRecognizer,
    cropCenterForBox: Boolean
): ScanAnalysisResult {
    val accumulatedLines = mutableListOf<OcrLineInfo>()

    // Pass 1: Full upright frame (ideal for prescriptions and whole boxes)
    val pass1Text = recognizer.awaitProcess(InputImage.fromBitmap(uprightBitmap, 0))
    accumulatedLines += extractLineInfos(pass1Text)

    // Pass 2: High-contrast luminance pass on center ROI (cuts table clutter & highlights foil strip lettering)
    val contrastTarget = withContext(Dispatchers.Default) {
        val roi = if (cropCenterForBox) cropCenterRegion(uprightBitmap, widthFraction = 0.88f, heightFraction = 0.56f)
        else uprightBitmap
        enhanceContrastGrayscale(roi, contrast = 1.85f, invert = false)
    }
    val pass2Text = recognizer.awaitProcess(InputImage.fromBitmap(contrastTarget, 0))
    accumulatedLines += extractLineInfos(pass2Text)

    var merged = mergeOcrLines(accumulatedLines)
    var bestResult = MedicineScannerMatcher.analyzeLines(merged)

    // Pass 3: If no high-confidence match yet, test rotated orientations (90°, 270°, 180°)
    val topScore = bestResult.matches.firstOrNull()?.score ?: 0
    if (topScore < 85 || bestResult.rawText.length < 15) {
        for (angle in listOf(90f, 270f, 180f)) {
            val rotated = withContext(Dispatchers.Default) { rotateBitmap(uprightBitmap, angle) }
            val rotText = recognizer.awaitProcess(InputImage.fromBitmap(rotated, 0))
            val rotLines = extractLineInfos(rotText)
            if (rotLines.isNotEmpty()) {
                val rotRes = MedicineScannerMatcher.analyzeLines(rotLines)
                accumulatedLines += rotLines
                merged = mergeOcrLines(accumulatedLines)
                bestResult = pickBetterScanResult(
                    bestResult,
                    pickBetterScanResult(rotRes, MedicineScannerMatcher.analyzeLines(merged))
                )
                if ((bestResult.matches.firstOrNull()?.score ?: 0) >= 92) break
            }
        }
    }

    // Pass 4: Inverted high-contrast foil/dark-box pass if still no match
    if (bestResult.matches.isEmpty()) {
        val invertedBitmap = withContext(Dispatchers.Default) {
            val roi = if (cropCenterForBox) cropCenterRegion(uprightBitmap, 0.88f, 0.56f) else uprightBitmap
            enhanceContrastGrayscale(roi, contrast = 2.0f, invert = true)
        }
        val invText = recognizer.awaitProcess(InputImage.fromBitmap(invertedBitmap, 0))
        val invLines = extractLineInfos(invText)
        if (invLines.isNotEmpty()) {
            accumulatedLines += invLines
            merged = mergeOcrLines(accumulatedLines)
            bestResult = pickBetterScanResult(bestResult, MedicineScannerMatcher.analyzeLines(merged))
        }
    }

    return bestResult
}

private suspend fun TextRecognizer.awaitProcess(image: InputImage): Text =
    suspendCancellableCoroutine { cont ->
        process(image)
            .addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result)
            }
            .addOnFailureListener { err ->
                if (cont.isActive) cont.resumeWithException(err)
            }
    }

private fun prepareUprightBitmap(rawBitmap: Bitmap, rotationDegrees: Int, maxDimension: Int): Bitmap {
    val rotated = if (rotationDegrees != 0) rotateBitmap(rawBitmap, rotationDegrees.toFloat()) else rawBitmap
    val w = rotated.width
    val h = rotated.height
    val longest = max(w, h)
    if (longest <= maxDimension) return rotated
    val scale = maxDimension.toFloat() / longest.toFloat()
    return Bitmap.createScaledBitmap(
        rotated,
        (w * scale).toInt().coerceAtLeast(1),
        (h * scale).toInt().coerceAtLeast(1),
        true
    )
}

private fun rotateBitmap(bitmap: Bitmap, degrees: Float): Bitmap {
    if (degrees == 0f) return bitmap
    val matrix = Matrix().apply { postRotate(degrees) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}

private fun cropCenterRegion(bitmap: Bitmap, widthFraction: Float, heightFraction: Float): Bitmap {
    val cropW = (bitmap.width * widthFraction).toInt().coerceIn(1, bitmap.width)
    val cropH = (bitmap.height * heightFraction).toInt().coerceIn(1, bitmap.height)
    val left = ((bitmap.width - cropW) / 2).coerceAtLeast(0)
    val top = ((bitmap.height - cropH) / 2).coerceAtLeast(0)
    return Bitmap.createBitmap(bitmap, left, top, cropW, cropH)
}

private fun enhanceContrastGrayscale(source: Bitmap, contrast: Float, invert: Boolean): Bitmap {
    val output = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    val grayMatrix = ColorMatrix().apply { setSaturation(0f) }
    val scale = if (invert) -contrast else contrast
    val effectiveTranslate = (-0.5f * scale + 0.5f) * 255f
    val contrastMatrix = ColorMatrix(
        floatArrayOf(
            scale, 0f, 0f, 0f, effectiveTranslate,
            0f, scale, 0f, 0f, effectiveTranslate,
            0f, 0f, scale, 0f, effectiveTranslate,
            0f, 0f, 0f, 1f, 0f
        )
    )
    grayMatrix.postConcat(contrastMatrix)
    paint.colorFilter = ColorMatrixColorFilter(grayMatrix)
    canvas.drawBitmap(source, 0f, 0f, paint)
    return output
}

private fun loadOrientedBitmapFromUri(context: Context, uri: Uri, maxDimension: Int): Bitmap? {
    val rotationDegrees = context.contentResolver.openInputStream(uri)?.use { stream ->
        val exif = ExifInterface(stream)
        when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    } ?: 0

    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
    var sampleSize = 1
    while (boundsOpts.outWidth / sampleSize > maxDimension * 2 ||
        boundsOpts.outHeight / sampleSize > maxDimension * 2
    ) {
        sampleSize *= 2
    }

    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val decoded = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, decodeOpts)
    } ?: return null

    return prepareUprightBitmap(decoded, rotationDegrees, maxDimension)
}
