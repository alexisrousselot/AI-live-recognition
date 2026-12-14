package com.example.ar

import android.graphics.Bitmap

enum class TrackingEngineMode {
    CHECKING,
    ARCORE_ACTIVE,
    ARCORE_INSTALL_REQUIRED,
    FALLBACK_3DOF
}

enum class ArTrackingStatus {
    INITIALIZING,
    TRACKING,
    LIMITED_MOTION,
    LIMITED_LIGHT,
    LIMITED_FEATURES,
    PAUSED
}

enum class ScanMode {
    FOCUS,
    SCENE
}

data class DetectedObjectInfo(
    val name: String,
    val category: String,
    val detail: String,
    val confidence: Float,
    /** Normalized center X in viewport coordinates [0f..1f] */
    val centerX: Float,
    /** Normalized center Y in viewport coordinates [0f..1f] */
    val centerY: Float,
    /** Normalized top Y of bounding box [0f..1f] */
    val boxTop: Float,
    /** Normalized left X of bounding box [0f..1f] */
    val boxLeft: Float,
    /** Normalized bottom Y of bounding box [0f..1f] */
    val boxBottom: Float,
    /** Normalized right X of bounding box [0f..1f] */
    val boxRight: Float
)

data class AnchoredObjectLabel(
    val id: String,
    val name: String,
    val category: String,
    val detail: String,
    val confidence: Float,
    /** 2D projected screen X of the floating label above the object (pixels) */
    val screenX: Float,
    /** 2D projected screen Y of the floating label above the object (pixels) */
    val screenY: Float,
    /** 2D projected screen X of the 3D anchor point on the object (pixels) */
    val anchorScreenX: Float,
    /** 2D projected screen Y of the 3D anchor point on the object (pixels) */
    val anchorScreenY: Float,
    /** Real-time 3D Euclidean distance from camera to anchor in meters */
    val distanceMeters: Float,
    /** Whether the anchor is currently in front of the camera and within viewport bounds */
    val isVisible: Boolean,
    /** Whether the underlying ARCore anchor is actively tracking */
    val isTracking: Boolean,
    /** Vertical elevation offset in meters above the object anchor point */
    val heightOffsetMeters: Float = 0.14f,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val isManual: Boolean = false
)

sealed interface ScanStatus {
    data object Idle : ScanStatus
    data object Capturing : ScanStatus
    data class Analyzing(val elapsedSeconds: Int = 0) : ScanStatus
    data class Success(val count: Int, val primaryName: String) : ScanStatus
    data class Error(val message: String) : ScanStatus
}

data class ArFrameTelemetry(
    val trackingStatus: ArTrackingStatus = ArTrackingStatus.INITIALIZING,
    val detectedPlanesCount: Int = 0,
    val reticleSurfaceLocked: Boolean = false,
    val reticleDistanceMeters: Float? = null,
    val viewportWidth: Int = 0,
    val viewportHeight: Int = 0
)

interface SpatialEngineBridge {
    fun requestFrameBitmap(onResult: (Bitmap?) -> Unit)
    fun anchorDetectedObjects(objects: List<DetectedObjectInfo>)
    fun createManualAnchor(name: String, normalizedX: Float, normalizedY: Float)
    fun updateAnchorName(id: String, newName: String)
    fun updateAnchorHeightOffset(id: String, heightOffsetMeters: Float)
    fun removeAnchor(id: String)
    fun clearAllAnchors()
}

data class ScanArUiState(
    val engineMode: TrackingEngineMode = TrackingEngineMode.CHECKING,
    val telemetry: ArFrameTelemetry = ArFrameTelemetry(),
    val anchoredLabels: List<AnchoredObjectLabel> = emptyList(),
    val selectedLabelId: String? = null,
    val scanMode: ScanMode = ScanMode.FOCUS,
    val scanStatus: ScanStatus = ScanStatus.Idle,
    val autoScanEnabled: Boolean = false,
    val showLabelsSheet: Boolean = false,
    val showManualPinDialog: Boolean = false,
    val pendingPinNormalizedPoint: Pair<Float, Float> = 0.5f to 0.5f,
    val arErrorMessage: String? = null
) {
    val selectedLabel: AnchoredObjectLabel?
        get() = anchoredLabels.firstOrNull { it.id == selectedLabelId }
}
