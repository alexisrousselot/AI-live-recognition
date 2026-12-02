package com.example.ui

import android.opengl.GLSurfaceView
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ar.ArCoreSessionController
import com.example.ar.ArFrameTelemetry
import com.example.ar.AnchoredObjectLabel
import com.example.ar.FallbackSpatialTracker
import com.example.ar.SpatialEngineBridge

private const val TAG = "ArCameraViewport"

@Composable
fun ArCoreCameraViewport(
    onBridgeReady: (SpatialEngineBridge?) -> Unit,
    onLabelsUpdated: (List<AnchoredObjectLabel>) -> Unit,
    onTelemetryUpdated: (ArFrameTelemetry) -> Unit,
    onSessionError: (String) -> Unit,
    onViewportTap: (normX: Float, normY: Float, pxX: Float, pxY: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var viewWidth by remember { mutableIntStateOf(1) }
    var viewHeight by remember { mutableIntStateOf(1) }

    val controller = remember(context) {
        ArCoreSessionController(
            context = context,
            onLabelsUpdated = onLabelsUpdated,
            onTelemetryUpdated = onTelemetryUpdated,
            onSessionError = onSessionError
        )
    }

    val glSurfaceView = remember(context) {
        GLSurfaceView(context).apply {
            preserveEGLContextOnPause = true
            setEGLContextClientVersion(2)
            setEGLConfigChooser(8, 8, 8, 8, 16, 0)
            setRenderer(controller)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
    }

    DisposableEffect(lifecycleOwner, controller, glSurfaceView) {
        onBridgeReady(controller)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    controller.resumeSession()
                    glSurfaceView.onResume()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    glSurfaceView.onPause()
                    controller.pauseSession()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            controller.resumeSession()
            glSurfaceView.onResume()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            onBridgeReady(null)
            glSurfaceView.onPause()
            controller.destroySession()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                viewWidth = size.width.coerceAtLeast(1)
                viewHeight = size.height.coerceAtLeast(1)
            }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val nx = (offset.x / viewWidth.toFloat()).coerceIn(0.05f, 0.95f)
                    val ny = (offset.y / viewHeight.toFloat()).coerceIn(0.05f, 0.95f)
                    onViewportTap(nx, ny, offset.x, offset.y)
                }
            }
    ) {
        AndroidView(
            factory = { glSurfaceView },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun FallbackCameraXViewport(
    onBridgeReady: (SpatialEngineBridge?) -> Unit,
    onLabelsUpdated: (List<AnchoredObjectLabel>) -> Unit,
    onTelemetryUpdated: (ArFrameTelemetry) -> Unit,
    onViewportTap: (normX: Float, normY: Float, pxX: Float, pxY: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var viewWidth by remember { mutableIntStateOf(1) }
    var viewHeight by remember { mutableIntStateOf(1) }

    val tracker = remember(context) {
        FallbackSpatialTracker(
            context = context,
            onLabelsUpdated = onLabelsUpdated,
            onTelemetryUpdated = onTelemetryUpdated
        )
    }

    val previewView = remember(context) {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    LaunchedEffect(previewView, lifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener(
            {
                try {
                    val cameraProvider = future.get()
                    val preview = Preview.Builder().build().apply {
                        surfaceProvider = previewView.surfaceProvider
                    }
                    cameraProvider.unbindAll()
                    val selector = if (cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    } else {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    }
                    cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview)
                } catch (e: Exception) {
                    Log.e(TAG, "CameraX fallback failed to bind camera", e)
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    DisposableEffect(lifecycleOwner, tracker, previewView) {
        tracker.setBitmapProvider { previewView.bitmap }
        onBridgeReady(tracker)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> tracker.start()
                Lifecycle.Event.ON_PAUSE -> tracker.stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            tracker.start()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            tracker.setBitmapProvider(null)
            tracker.stop()
            onBridgeReady(null)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                viewWidth = size.width.coerceAtLeast(1)
                viewHeight = size.height.coerceAtLeast(1)
                tracker.updateViewport(viewWidth, viewHeight)
            }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val nx = (offset.x / viewWidth.toFloat()).coerceIn(0.05f, 0.95f)
                    val ny = (offset.y / viewHeight.toFloat()).coerceIn(0.05f, 0.95f)
                    onViewportTap(nx, ny, offset.x, offset.y)
                }
            }
    ) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )
    }
}
