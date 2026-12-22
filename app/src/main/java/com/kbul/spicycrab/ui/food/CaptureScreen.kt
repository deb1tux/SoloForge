package com.kbul.spicycrab.ui.food

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.kbul.spicycrab.R
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.File
import java.util.concurrent.Executor
import java.util.concurrent.Executors

@Composable
fun CaptureScreen(
    onCaptured: (File) -> Unit,
    onCancel: () -> Unit,
    onBarcode: ((String) -> Unit)? = null,
    /** Set for photo analysis only: offers an existing picture as an alternative to the shutter. */
    onImagePicked: ((Uri) -> Unit)? = null,
    importState: ImportState = ImportState(),
) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        // With a gallery to fall back on, a refused camera must not close the screen.
        if (!granted && onImagePicked == null) onCancel()
    }

    // The system photo picker needs no media permission.
    val pickLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onImagePicked?.invoke(uri) }
    val onPickImage: (() -> Unit)? = onImagePicked?.let {
        { pickLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) permLauncher.launch(Manifest.permission.CAMERA)
    }

    if (!hasPermission) {
        NoCameraContent(onCancel = onCancel, onPickImage = onPickImage, importState = importState)
        return
    }

    CameraContent(
        onCaptured = onCaptured,
        onCancel = onCancel,
        onBarcode = onBarcode,
        onPickImage = onPickImage,
        importState = importState,
    )
}

@Composable
private fun NoCameraContent(onCancel: () -> Unit, onPickImage: (() -> Unit)?, importState: ImportState) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Text(stringResource(R.string.capture_permission_required), style = MaterialTheme.typography.bodyLarge)
        if (onPickImage == null) return@Column
        importState.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (importState.isImporting) {
            CircularProgressIndicator()
        } else {
            Button(onClick = onPickImage) { Text(stringResource(R.string.capture_pick_gallery)) }
        }
        OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.common_close)) }
    }
}

/** With [onBarcode] set this is a scanner: frames go to [BarcodeAnalyzer] and there is no shutter. */
@Composable
private fun CameraContent(
    onCaptured: (File) -> Unit,
    onCancel: () -> Unit,
    onBarcode: ((String) -> Unit)?,
    onPickImage: (() -> Unit)?,
    importState: ImportState,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { ContextCompat.getMainExecutor(context) }
    val imageCapture = remember { ImageCapture.Builder().build() }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { analysisExecutor.shutdown() } }
    var captureError by remember { mutableStateOf(false) }
    var isCapturing by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }
                val providerFuture = ProcessCameraProvider.getInstance(ctx)
                providerFuture.addListener({
                    runCatching {
                        val provider = providerFuture.get()
                        val preview = Preview.Builder().build().apply {
                            surfaceProvider = previewView.surfaceProvider
                        }
                        provider.unbindAll()
                        val useCase = if (onBarcode == null) imageCapture else {
                            ImageAnalysis.Builder()
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()
                                .apply { setAnalyzer(analysisExecutor, BarcodeAnalyzer { code -> executor.execute { onBarcode(code) } }) }
                        }
                        provider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            useCase,
                        )
                    }.onFailure { captureError = true }
                }, executor)
                previewView
            },
        )

        IconButton(
            onClick = onCancel,
            modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
        ) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.common_close), tint = Color.White) }

        Column(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (captureError) {
                Text(
                    stringResource(R.string.capture_error),
                    color = MaterialTheme.colorScheme.errorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            importState.error?.let {
                Text(it, color = MaterialTheme.colorScheme.errorContainer, style = MaterialTheme.typography.bodyMedium)
            }
            if (onBarcode != null) {
                Text(stringResource(R.string.scan_hint), color = Color.White, style = MaterialTheme.typography.titleMedium)
                Box(Modifier.height(24.dp))
                return@Column
            }
            Box(Modifier.fillMaxWidth()) {
                if (onPickImage != null) {
                    IconButton(
                        onClick = onPickImage,
                        enabled = !isCapturing && !importState.isImporting,
                        modifier = Modifier.align(Alignment.CenterStart).size(56.dp),
                    ) {
                        if (importState.isImporting) {
                            CircularProgressIndicator(Modifier.size(24.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Icon(
                                Icons.Outlined.PhotoLibrary,
                                contentDescription = stringResource(R.string.capture_pick_gallery),
                                tint = Color.White,
                                modifier = Modifier.size(32.dp),
                            )
                        }
                    }
                }
                Button(
                    onClick = {
                        captureError = false
                        isCapturing = true
                        takePhoto(
                            context = context,
                            imageCapture = imageCapture,
                            executor = executor,
                            onCaptured = {
                                isCapturing = false
                                onCaptured(it)
                            },
                            onError = {
                                isCapturing = false
                                captureError = true
                            },
                        )
                    },
                    enabled = !isCapturing && !importState.isImporting,
                    modifier = Modifier.align(Alignment.Center).size(72.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                ) {}
            }
            Text(stringResource(R.string.capture_tap), color = Color.White)
            Box(Modifier.height(8.dp))
        }
    }
}

private fun takePhoto(
    context: Context,
    imageCapture: ImageCapture,
    executor: Executor,
    onCaptured: (File) -> Unit,
    onError: () -> Unit,
) {
    val photoFile = File(context.cacheDir, "capture_${System.currentTimeMillis()}.jpg")
    val output = ImageCapture.OutputFileOptions.Builder(photoFile).build()

    imageCapture.takePicture(
        output,
        executor,
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                onCaptured(photoFile)
            }
            override fun onError(exception: ImageCaptureException) {
                runCatching { photoFile.delete() }
                onError()
            }
        },
    )
}
