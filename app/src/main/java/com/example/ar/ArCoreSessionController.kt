package com.example.ar

import android.content.Context
import android.graphics.Bitmap
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.display.DisplayManager
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Surface
import android.view.WindowManager
import com.google.ar.core.Anchor
import com.google.ar.core.Config
import com.google.ar.core.DepthPoint
import com.google.ar.core.Frame
import com.google.ar.core.Plane
import com.google.ar.core.Point
import com.google.ar.core.Pose
import com.google.ar.core.Session
import com.google.ar.core.TrackingFailureReason
import com.google.ar.core.TrackingState
import com.google.ar.core.exceptions.CameraNotAvailableException
import com.google.ar.core.exceptions.NotYetAvailableException
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.sqrt

private const val TAG = "ArCoreController"

/**
 * Real-time ARCore 6DoF session controller & OpenGL renderer.
 * Tracks surfaces, creates 3D world anchors for scanned objects, and projects anchor poses
 * to 2D screen coordinates every frame so floating Compose labels stay locked in 3D space.
 */
class ArCoreSessionController(
    private val context: Context,
    private val onLabelsUpdated: (List<AnchoredObjectLabel>) -> Unit,
    private val onTelemetryUpdated: (ArFrameTelemetry) -> Unit,
    private val onSessionError: (String) -> Unit
) : GLSurfaceView.Renderer, SpatialEngineBridge, DisplayManager.DisplayListener {

    private data class ManagedAnchor(
        val id: String,
        val anchor: Anchor,
        var name: String,
        val category: String,
        val detail: String,
        val confidence: Float,
        var heightOffsetMeters: Float,
        val createdAtMillis: Long,
        val isManual: Boolean,
        var smoothScreenX: Float = Float.NaN,
        var smoothScreenY: Float = Float.NaN,
        var smoothAnchorX: Float = Float.NaN,
        var smoothAnchorY: Float = Float.NaN
    )

    private val backgroundRenderer = BackgroundRenderer()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
    private val sensorOrientationDegrees: Int = resolveBackCameraOrientation(context)

    private var session: Session? = null
    private var isResumed = false
    private var viewportChanged = false
    private var viewportWidth = 1
    private var viewportHeight = 1

    private val anchors = mutableListOf<ManagedAnchor>()
    private val glActionQueue = ConcurrentLinkedQueue<(Session, Frame) -> Unit>()
    private val pendingCaptureCallbacks = ConcurrentLinkedQueue<(Bitmap?) -> Unit>()

    private val viewMatrix = FloatArray(16)
    private val projectionMatrix = FloatArray(16)
    private val viewProjMatrix = FloatArray(16)
    private val invViewProjMatrix = FloatArray(16)
    private val worldPoint = FloatArray(4)
    private val clipPoint = FloatArray(4)

    private var frameCounter = 0

    fun resumeSession() {
        try {
            if (session == null) {
                val newSession = Session(context)
                val config = Config(newSession).apply {
                    focusMode = Config.FocusMode.AUTO
                    planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
                    instantPlacementMode = Config.InstantPlacementMode.LOCAL_Y_UP
                    updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
                    depthMode = if (newSession.isDepthModeSupported(Config.DepthMode.AUTOMATIC)) {
                        Config.DepthMode.AUTOMATIC
                    } else {
                        Config.DepthMode.DISABLED
                    }
                }
                newSession.configure(config)
                session = newSession
            }
            session?.resume()
            isResumed = true
            viewportChanged = true
            displayManager.registerDisplayListener(this, mainHandler)
        } catch (e: CameraNotAvailableException) {
            Log.e(TAG, "Camera unavailable for ARCore", e)
            onSessionError("La caméra n'est pas disponible pour ARCore.")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start ARCore session", e)
            onSessionError(e.localizedMessage ?: "Impossible d'initialiser la session ARCore.")
        }
    }

    fun pauseSession() {
        isResumed = false
        displayManager.unregisterDisplayListener(this)
        try {
            session?.pause()
        } catch (e: Exception) {
            Log.w(TAG, "Error pausing ARCore session", e)
        }
    }

    fun destroySession() {
        pauseSession()
        anchors.forEach { runCatching { it.anchor.detach() } }
        anchors.clear()
        try {
            session?.close()
        } catch (e: Exception) {
            Log.w(TAG, "Error closing ARCore session", e)
        }
        session = null
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.03f, 0.04f, 0.06f, 1.0f)
        backgroundRenderer.createOnGlThread()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportWidth = width.coerceAtLeast(1)
        viewportHeight = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, viewportWidth, viewportHeight)
        viewportChanged = true
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        val activeSession = session ?: return
        if (!isResumed) return

        try {
            if (viewportChanged) {
                val rotation = getDisplayRotation()
                activeSession.setDisplayGeometry(rotation, viewportWidth, viewportHeight)
                viewportChanged = false
            }

            if (backgroundRenderer.textureId != -1) {
                activeSession.setCameraTextureName(backgroundRenderer.textureId)
            }

            val frame = activeSession.update()
            backgroundRenderer.draw(frame)

            // Handle any pending camera capture request for Gemini Vision scanning
            if (pendingCaptureCallbacks.isNotEmpty()) {
                val bitmap = acquireFrameBitmap(frame)
                while (true) {
                    val cb = pendingCaptureCallbacks.poll() ?: break
                    mainHandler.post { cb(bitmap) }
                }
            }

            // Execute queued anchor mutations safely on the GL thread
            while (true) {
                val action = glActionQueue.poll() ?: break
                action(activeSession, frame)
            }

            val camera = frame.camera
            camera.getViewMatrix(viewMatrix, 0)
            camera.getProjectionMatrix(projectionMatrix, 0, 0.05f, 100f)
            Matrix.multiplyMM(viewProjMatrix, 0, projectionMatrix, 0, viewMatrix, 0)

            // Update projected 2D coordinates for all anchored 3D objects at 60fps
            val projectedLabels = projectAnchorsToScreen(camera.pose)
            mainHandler.post { onLabelsUpdated(projectedLabels) }

            // Update lightweight HUD telemetry every 6 frames (~10Hz) to keep Compose lean
            frameCounter++
            if (frameCounter % 6 == 0) {
                val telemetry = computeTelemetry(activeSession, frame)
                mainHandler.post { onTelemetryUpdated(telemetry) }
            }
        } catch (e: CameraNotAvailableException) {
            Log.e(TAG, "Camera lost during ARCore frame", e)
        } catch (e: Exception) {
            Log.w(TAG, "Frame update skipped: ${e.message}")
        }
    }

    override fun requestFrameBitmap(onResult: (Bitmap?) -> Unit) {
        pendingCaptureCallbacks.offer(onResult)
    }

    override fun anchorDetectedObjects(objects: List<DetectedObjectInfo>) {
        if (objects.isEmpty()) return
        glActionQueue.offer { activeSession, frame ->
            val camera = frame.camera
            if (camera.trackingState != TrackingState.TRACKING) return@offer

            for (obj in objects) {
                val px = (obj.centerX.coerceIn(0.05f, 0.95f)) * viewportWidth
                val py = (obj.centerY.coerceIn(0.05f, 0.95f)) * viewportHeight

                val newAnchor = createBestHitAnchor(activeSession, frame, px, py, obj.centerX, obj.centerY)
                    ?: continue

                val anchorPose = newAnchor.pose
                val dist = distanceBetween(camera.pose, anchorPose)

                // Deduplicate against nearby existing anchor with the same name
                val existing = anchors.firstOrNull {
                    it.name.equals(obj.name, ignoreCase = true) &&
                        distanceBetween(it.anchor.pose, anchorPose) < 0.35f
                }

                if (existing != null) {
                    newAnchor.detach()
                    existing.name = obj.name
                } else {
                    val boxHeightFrac = (obj.boxBottom - obj.boxTop).coerceIn(0.08f, 0.65f)
                    val adaptiveHeightOffset = (boxHeightFrac * dist * 0.42f).coerceIn(0.09f, 0.28f)
                    anchors.add(
                        ManagedAnchor(
                            id = UUID.randomUUID().toString(),
                            anchor = newAnchor,
                            name = obj.name,
                            category = obj.category,
                            detail = obj.detail,
                            confidence = obj.confidence,
                            heightOffsetMeters = adaptiveHeightOffset,
                            createdAtMillis = System.currentTimeMillis(),
                            isManual = false
                        )
                    )
                }
            }
        }
    }

    override fun createManualAnchor(name: String, normalizedX: Float, normalizedY: Float) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        glActionQueue.offer { activeSession, frame ->
            val px = normalizedX.coerceIn(0.05f, 0.95f) * viewportWidth
            val py = normalizedY.coerceIn(0.05f, 0.95f) * viewportHeight
            val anchor = createBestHitAnchor(activeSession, frame, px, py, normalizedX, normalizedY)
                ?: return@offer

            anchors.add(
                ManagedAnchor(
                    id = UUID.randomUUID().toString(),
                    anchor = anchor,
                    name = cleanName,
                    category = "Étiquette libre",
                    detail = "Ancrée manuellement en 3D",
                    confidence = 1.0f,
                    heightOffsetMeters = 0.14f,
                    createdAtMillis = System.currentTimeMillis(),
                    isManual = true
                )
            )
        }
    }

    override fun updateAnchorName(id: String, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        glActionQueue.offer { _, _ ->
            anchors.firstOrNull { it.id == id }?.name = clean
        }
    }

    override fun updateAnchorHeightOffset(id: String, heightOffsetMeters: Float) {
        val clamped = heightOffsetMeters.coerceIn(0.04f, 0.50f)
        glActionQueue.offer { _, _ ->
            anchors.firstOrNull { it.id == id }?.heightOffsetMeters = clamped
        }
    }

    override fun removeAnchor(id: String) {
        glActionQueue.offer { _, _ ->
            val iterator = anchors.iterator()
            while (iterator.hasNext()) {
                val item = iterator.next()
                if (item.id == id) {
                    runCatching { item.anchor.detach() }
                    iterator.remove()
                    break
                }
            }
        }
    }

    override fun clearAllAnchors() {
        glActionQueue.offer { _, _ ->
            anchors.forEach { runCatching { it.anchor.detach() } }
            anchors.clear()
        }
    }

    private fun createBestHitAnchor(
        activeSession: Session,
        frame: Frame,
        px: Float,
        py: Float,
        normX: Float,
        normY: Float
    ): Anchor? {
        // 1. Standard ARCore surface/depth/feature-point hit test
        val hits = frame.hitTest(px, py)
        val bestHit = hits.firstOrNull { hit ->
            val trackable = hit.trackable
            when (trackable) {
                is Plane -> trackable.isPoseInPolygon(hit.hitPose) &&
                    trackable.trackingState == TrackingState.TRACKING
                is DepthPoint -> trackable.trackingState == TrackingState.TRACKING
                is Point -> trackable.orientationMode == Point.OrientationMode.ESTIMATED_SURFACE_NORMAL &&
                    trackable.trackingState == TrackingState.TRACKING
                else -> false
            }
        }
        if (bestHit != null) {
            return runCatching { bestHit.createAnchor() }.getOrNull()
        }

        // 2. ARCore Instant Placement hit test (works immediately on arbitrary 3D objects)
        val instantHits = runCatching { frame.hitTestInstantPlacement(px, py, 1.35f) }.getOrNull()
        val firstInstant = instantHits?.firstOrNull()
        if (firstInstant != null) {
            return runCatching { firstInstant.createAnchor() }.getOrNull()
        }

        // 3. Ray-projected 3D world anchor fallback at 1.2m along camera ray
        return createRayAnchor(activeSession, frame, normX, normY, 1.2f)
    }

    private fun createRayAnchor(
        activeSession: Session,
        frame: Frame,
        normX: Float,
        normY: Float,
        distanceMeters: Float
    ): Anchor? {
        val camera = frame.camera
        if (camera.trackingState != TrackingState.TRACKING) return null

        val ndcX = normX * 2f - 1f
        val ndcY = 1f - normY * 2f

        camera.getViewMatrix(viewMatrix, 0)
        camera.getProjectionMatrix(projectionMatrix, 0, 0.05f, 100f)
        Matrix.multiplyMM(viewProjMatrix, 0, projectionMatrix, 0, viewMatrix, 0)

        if (!Matrix.invertM(invViewProjMatrix, 0, viewProjMatrix, 0)) {
            return null
        }

        val farClip = floatArrayOf(ndcX, ndcY, 1f, 1f)
        val farWorld = FloatArray(4)
        Matrix.multiplyMV(farWorld, 0, invViewProjMatrix, 0, farClip, 0)
        if (farWorld[3] == 0f) return null

        val camPose = camera.pose
        val fx = farWorld[0] / farWorld[3] - camPose.tx()
        val fy = farWorld[1] / farWorld[3] - camPose.ty()
        val fz = farWorld[2] / farWorld[3] - camPose.tz()
        val len = sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-5f)

        val targetPose = Pose(
            floatArrayOf(
                camPose.tx() + (fx / len) * distanceMeters,
                camPose.ty() + (fy / len) * distanceMeters,
                camPose.tz() + (fz / len) * distanceMeters
            ),
            floatArrayOf(0f, 0f, 0f, 1f)
        )
        return runCatching { activeSession.createAnchor(targetPose) }.getOrNull()
    }

    private fun projectAnchorsToScreen(cameraPose: Pose): List<AnchoredObjectLabel> {
        val result = ArrayList<AnchoredObjectLabel>(anchors.size)
        for (managed in anchors) {
            val anchorState = managed.anchor.trackingState
            val isTracking = anchorState == TrackingState.TRACKING
            val pose = managed.anchor.pose
            val dist = distanceBetween(cameraPose, pose)

            val baseProj = projectWorldToScreen(pose.tx(), pose.ty(), pose.tz())
            val elevatedProj = projectWorldToScreen(
                pose.tx(),
                pose.ty() + managed.heightOffsetMeters,
                pose.tz()
            )

            val visible = isTracking && baseProj != null && elevatedProj != null
            if (visible && baseProj != null && elevatedProj != null) {
                val alpha = 0.42f
                if (managed.smoothScreenX.isNaN()) {
                    managed.smoothScreenX = elevatedProj.first
                    managed.smoothScreenY = elevatedProj.second
                    managed.smoothAnchorX = baseProj.first
                    managed.smoothAnchorY = baseProj.second
                } else {
                    managed.smoothScreenX += (elevatedProj.first - managed.smoothScreenX) * alpha
                    managed.smoothScreenY += (elevatedProj.second - managed.smoothScreenY) * alpha
                    managed.smoothAnchorX += (baseProj.first - managed.smoothAnchorX) * alpha
                    managed.smoothAnchorY += (baseProj.second - managed.smoothAnchorY) * alpha
                }
            }

            result.add(
                AnchoredObjectLabel(
                    id = managed.id,
                    name = managed.name,
                    category = managed.category,
                    detail = managed.detail,
                    confidence = managed.confidence,
                    screenX = if (managed.smoothScreenX.isNaN()) -1000f else managed.smoothScreenX,
                    screenY = if (managed.smoothScreenY.isNaN()) -1000f else managed.smoothScreenY,
                    anchorScreenX = if (managed.smoothAnchorX.isNaN()) -1000f else managed.smoothAnchorX,
                    anchorScreenY = if (managed.smoothAnchorY.isNaN()) -1000f else managed.smoothAnchorY,
                    distanceMeters = dist,
                    isVisible = visible,
                    isTracking = isTracking,
                    heightOffsetMeters = managed.heightOffsetMeters,
                    createdAtMillis = managed.createdAtMillis,
                    isManual = managed.isManual
                )
            )
        }
        return result
    }

    private fun projectWorldToScreen(x: Float, y: Float, z: Float): Pair<Float, Float>? {
        worldPoint[0] = x
        worldPoint[1] = y
        worldPoint[2] = z
        worldPoint[3] = 1f

        Matrix.multiplyMV(clipPoint, 0, viewProjMatrix, 0, worldPoint, 0)
        val w = clipPoint[3]
        if (w <= 0.05f) return null

        val ndcX = clipPoint[0] / w
        val ndcY = clipPoint[1] / w

        // Allow slight overscan so labels glide smoothly off screen edges
        if (ndcX < -1.35f || ndcX > 1.35f || ndcY < -1.35f || ndcY > 1.35f) {
            return null
        }

        val screenX = (ndcX + 1f) * 0.5f * viewportWidth
        val screenY = (1f - ndcY) * 0.5f * viewportHeight
        return screenX to screenY
    }

    private fun computeTelemetry(activeSession: Session, frame: Frame): ArFrameTelemetry {
        val camera = frame.camera
        val trackingStatus = when (camera.trackingState) {
            TrackingState.TRACKING -> ArTrackingStatus.TRACKING
            TrackingState.PAUSED -> when (camera.trackingFailureReason) {
                TrackingFailureReason.EXCESSIVE_MOTION -> ArTrackingStatus.LIMITED_MOTION
                TrackingFailureReason.INSUFFICIENT_LIGHT -> ArTrackingStatus.LIMITED_LIGHT
                TrackingFailureReason.INSUFFICIENT_FEATURES -> ArTrackingStatus.LIMITED_FEATURES
                else -> ArTrackingStatus.INITIALIZING
            }
            TrackingState.STOPPED -> ArTrackingStatus.PAUSED
        }

        val planesCount = activeSession.getAllTrackables(Plane::class.java)
            .count { it.trackingState == TrackingState.TRACKING && it.subsumedBy == null }

        var surfaceLocked = false
        var reticleDistance: Float? = null

        if (camera.trackingState == TrackingState.TRACKING) {
            val cx = viewportWidth * 0.5f
            val cy = viewportHeight * 0.5f
            val centerHits = frame.hitTest(cx, cy)
            val surfaceHit = centerHits.firstOrNull { hit ->
                val t = hit.trackable
                (t is Plane && t.isPoseInPolygon(hit.hitPose)) || t is DepthPoint
            }
            if (surfaceHit != null) {
                surfaceLocked = true
                reticleDistance = surfaceHit.distance
            } else {
                val instant = runCatching { frame.hitTestInstantPlacement(cx, cy, 1.35f) }
                    .getOrNull()?.firstOrNull()
                if (instant != null) {
                    reticleDistance = instant.distance
                }
            }
        }

        return ArFrameTelemetry(
            trackingStatus = trackingStatus,
            detectedPlanesCount = planesCount,
            reticleSurfaceLocked = surfaceLocked,
            reticleDistanceMeters = reticleDistance,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight
        )
    }

    private fun acquireFrameBitmap(frame: Frame): Bitmap? {
        return try {
            frame.acquireCameraImage().use { image ->
                YuvBitmapConverter.yuvImageToBitmap(
                    image = image,
                    displayRotation = getDisplayRotation(),
                    sensorOrientationDegrees = sensorOrientationDegrees
                )
            }
        } catch (e: NotYetAvailableException) {
            Log.w(TAG, "Camera image not yet available")
            null
        } catch (e: Exception) {
            Log.e(TAG, "Failed to acquire ARCore camera image", e)
            null
        }
    }

    private fun distanceBetween(a: Pose, b: Pose): Float {
        val dx = a.tx() - b.tx()
        val dy = a.ty() - b.ty()
        val dz = a.tz() - b.tz()
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    @Suppress("DEPRECATION")
    private fun getDisplayRotation(): Int {
        return try {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            wm.defaultDisplay?.rotation ?: Surface.ROTATION_0
        } catch (_: Exception) {
            Surface.ROTATION_0
        }
    }

    override fun onDisplayAdded(displayId: Int) = Unit
    override fun onDisplayRemoved(displayId: Int) = Unit
    override fun onDisplayChanged(displayId: Int) {
        viewportChanged = true
    }

    private fun resolveBackCameraOrientation(context: Context): Int {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            for (id in cm.cameraIdList) {
                val chars = cm.getCameraCharacteristics(id)
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                if (facing == CameraCharacteristics.LENS_FACING_BACK) {
                    return chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
                }
            }
            90
        } catch (_: Exception) {
            90
        }
    }
}
