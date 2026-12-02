package com.example.ar

import android.content.Context
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.PI
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * 3DoF Spatial Tracking Fallback used only when ARCore is not supported on the device/emulator.
 * Uses Android's real Rotation Vector sensor to keep scanned labels anchored in 3D orientation space
 * around the user over a live CameraX feed.
 */
class FallbackSpatialTracker(
    context: Context,
    private val onLabelsUpdated: (List<AnchoredObjectLabel>) -> Unit,
    private val onTelemetryUpdated: (ArFrameTelemetry) -> Unit
) : SpatialEngineBridge, SensorEventListener {

    private data class WorldDirectionAnchor(
        val id: String,
        var name: String,
        val category: String,
        val detail: String,
        val confidence: Float,
        /** Unit direction vector in world frame */
        val worldDir: FloatArray,
        val distanceMeters: Float,
        var heightOffsetMeters: Float,
        val createdAtMillis: Long,
        val isManual: Boolean
    )

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rotationSensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)

    private val mainHandler = Handler(Looper.getMainLooper())
    private val anchors = CopyOnWriteArrayList<WorldDirectionAnchor>()

    // Current device-to-world 3x3 rotation matrix (row-major); defaults to identity
    private val rotationMatrix = floatArrayOf(
        1f, 0f, 0f,
        0f, 1f, 0f,
        0f, 0f, 1f
    )

    @Volatile
    private var viewportWidth: Int = 1080

    @Volatile
    private var viewportHeight: Int = 1920

    @Volatile
    private var bitmapProvider: (() -> Bitmap?)? = null

    private val verticalFovRad = (60.0 * PI / 180.0).toFloat()

    fun setBitmapProvider(provider: (() -> Bitmap?)?) {
        bitmapProvider = provider
    }

    fun updateViewport(width: Int, height: Int) {
        if (width > 0 && height > 0) {
            viewportWidth = width
            viewportHeight = height
            emitProjections()
            emitTelemetry()
        }
    }

    fun start() {
        rotationSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
        emitTelemetry()
        emitProjections()
    }

    fun stop() {
        sensorManager.unregisterListener(this)
    }

    override fun requestFrameBitmap(onResult: (Bitmap?) -> Unit) {
        val raw = bitmapProvider?.invoke()
        val scaled = raw?.let { YuvBitmapConverter.scaleDownBitmap(it) }
        mainHandler.post { onResult(scaled) }
    }

    override fun anchorDetectedObjects(objects: List<DetectedObjectInfo>) {
        if (objects.isEmpty()) return
        for (obj in objects) {
            val worldDir = screenNormalizedToWorldDirection(obj.centerX, obj.centerY)
            val existing = anchors.firstOrNull {
                it.name.equals(obj.name, ignoreCase = true) &&
                    dotProduct(it.worldDir, worldDir) > 0.94f
            }
            if (existing != null) {
                existing.name = obj.name
            } else {
                val boxHeight = (obj.boxBottom - obj.boxTop).coerceIn(0.08f, 0.55f)
                anchors.add(
                    WorldDirectionAnchor(
                        id = UUID.randomUUID().toString(),
                        name = obj.name,
                        category = obj.category,
                        detail = obj.detail,
                        confidence = obj.confidence,
                        worldDir = worldDir,
                        distanceMeters = 1.35f,
                        heightOffsetMeters = (boxHeight * 0.45f).coerceIn(0.10f, 0.25f),
                        createdAtMillis = System.currentTimeMillis(),
                        isManual = false
                    )
                )
            }
        }
        emitProjections()
    }

    override fun createManualAnchor(name: String, normalizedX: Float, normalizedY: Float) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val worldDir = screenNormalizedToWorldDirection(normalizedX, normalizedY)
        anchors.add(
            WorldDirectionAnchor(
                id = UUID.randomUUID().toString(),
                name = clean,
                category = "Étiquette libre",
                detail = "Ancrée manuellement (suivi 3DoF)",
                confidence = 1.0f,
                worldDir = worldDir,
                distanceMeters = 1.30f,
                heightOffsetMeters = 0.14f,
                createdAtMillis = System.currentTimeMillis(),
                isManual = true
            )
        )
        emitProjections()
    }

    override fun updateAnchorName(id: String, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        anchors.firstOrNull { it.id == id }?.name = clean
        emitProjections()
    }

    override fun updateAnchorHeightOffset(id: String, heightOffsetMeters: Float) {
        anchors.firstOrNull { it.id == id }?.heightOffsetMeters =
            heightOffsetMeters.coerceIn(0.04f, 0.50f)
        emitProjections()
    }

    override fun removeAnchor(id: String) {
        anchors.removeAll { it.id == id }
        emitProjections()
    }

    override fun clearAllAnchors() {
        anchors.clear()
        emitProjections()
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR ||
            event.sensor.type == Sensor.TYPE_GAME_ROTATION_VECTOR
        ) {
            SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
            emitProjections()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun screenNormalizedToWorldDirection(normX: Float, normY: Float): FloatArray {
        val aspect = viewportWidth.toFloat() / viewportHeight.coerceAtLeast(1).toFloat()
        val tanHalfFovY = tan(verticalFovRad / 2f)
        val tanHalfFovX = tanHalfFovY * aspect

        val ndcX = (normX.coerceIn(0.05f, 0.95f) * 2f) - 1f
        val ndcY = 1f - (normY.coerceIn(0.05f, 0.95f) * 2f)

        val cx = ndcX * tanHalfFovX
        val cy = ndcY * tanHalfFovY
        val cz = -1f
        val len = sqrt(cx * cx + cy * cy + cz * cz)
        val camDir = floatArrayOf(cx / len, cy / len, cz / len)

        // worldDir = R * camDir
        return floatArrayOf(
            rotationMatrix[0] * camDir[0] + rotationMatrix[1] * camDir[1] + rotationMatrix[2] * camDir[2],
            rotationMatrix[3] * camDir[0] + rotationMatrix[4] * camDir[1] + rotationMatrix[5] * camDir[2],
            rotationMatrix[6] * camDir[0] + rotationMatrix[7] * camDir[1] + rotationMatrix[8] * camDir[2]
        )
    }

    private fun emitProjections() {
        val w = viewportWidth.coerceAtLeast(1).toFloat()
        val h = viewportHeight.coerceAtLeast(1).toFloat()
        val aspect = w / h
        val tanHalfFovY = tan(verticalFovRad / 2f)
        val tanHalfFovX = tanHalfFovY * aspect

        val projected = anchors.map { item ->
            val basePt = projectWorldDir(item.worldDir, tanHalfFovX, tanHalfFovY, w, h)
            val elevatedScreenY = basePt?.let { (_, by) ->
                val pixelLift = (item.heightOffsetMeters / item.distanceMeters) * (h / (2f * tanHalfFovY))
                by - pixelLift
            }
            val visible = basePt != null && elevatedScreenY != null

            AnchoredObjectLabel(
                id = item.id,
                name = item.name,
                category = item.category,
                detail = item.detail,
                confidence = item.confidence,
                screenX = basePt?.first ?: -1000f,
                screenY = elevatedScreenY ?: -1000f,
                anchorScreenX = basePt?.first ?: -1000f,
                anchorScreenY = basePt?.second ?: -1000f,
                distanceMeters = item.distanceMeters,
                isVisible = visible,
                isTracking = true,
                heightOffsetMeters = item.heightOffsetMeters,
                createdAtMillis = item.createdAtMillis,
                isManual = item.isManual
            )
        }
        mainHandler.post { onLabelsUpdated(projected) }
    }

    private fun projectWorldDir(
        worldDir: FloatArray,
        tanHalfFovX: Float,
        tanHalfFovY: Float,
        w: Float,
        h: Float
    ): Pair<Float, Float>? {
        // camDir = R^T * worldDir
        val cx = rotationMatrix[0] * worldDir[0] + rotationMatrix[3] * worldDir[1] + rotationMatrix[6] * worldDir[2]
        val cy = rotationMatrix[1] * worldDir[0] + rotationMatrix[4] * worldDir[1] + rotationMatrix[7] * worldDir[2]
        val cz = rotationMatrix[2] * worldDir[0] + rotationMatrix[5] * worldDir[1] + rotationMatrix[8] * worldDir[2]

        if (cz >= -0.15f) return null

        val ndcX = (cx / -cz) / tanHalfFovX
        val ndcY = (cy / -cz) / tanHalfFovY
        if (ndcX < -1.35f || ndcX > 1.35f || ndcY < -1.35f || ndcY > 1.35f) {
            return null
        }

        val sx = (ndcX + 1f) * 0.5f * w
        val sy = (1f - ndcY) * 0.5f * h
        return sx to sy
    }

    private fun emitTelemetry() {
        mainHandler.post {
            onTelemetryUpdated(
                ArFrameTelemetry(
                    trackingStatus = ArTrackingStatus.TRACKING,
                    detectedPlanesCount = 0,
                    reticleSurfaceLocked = false,
                    reticleDistanceMeters = 1.35f,
                    viewportWidth = viewportWidth,
                    viewportHeight = viewportHeight
                )
            )
        }
    }

    private fun dotProduct(a: FloatArray, b: FloatArray): Float {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
    }
}
