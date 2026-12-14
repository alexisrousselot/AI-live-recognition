package com.example.ar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.ObjectRecognitionService
import com.example.ai.RecognitionResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

class ScanArViewModel(
    private val recognitionService: ObjectRecognitionService = ObjectRecognitionService()
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScanArUiState())
    val uiState: StateFlow<ScanArUiState> = _uiState.asStateFlow()

    private var spatialBridge: SpatialEngineBridge? = null
    private var scanJob: Job? = null
    private var autoScanJob: Job? = null
    private var statusResetJob: Job? = null

    fun attachSpatialBridge(bridge: SpatialEngineBridge?) {
        spatialBridge = bridge
    }

    fun setEngineMode(mode: TrackingEngineMode) {
        _uiState.update { it.copy(engineMode = mode, arErrorMessage = null) }
    }

    fun reportArError(message: String) {
        _uiState.update { it.copy(arErrorMessage = message) }
    }

    fun onLabelsProjected(labels: List<AnchoredObjectLabel>) {
        _uiState.update { state ->
            val selectedStillExists = state.selectedLabelId != null &&
                labels.any { it.id == state.selectedLabelId }
            state.copy(
                anchoredLabels = labels,
                selectedLabelId = if (selectedStillExists) state.selectedLabelId else null
            )
        }
    }

    fun onTelemetryUpdated(telemetry: ArFrameTelemetry) {
        _uiState.update { it.copy(telemetry = telemetry) }
    }

    fun setScanMode(mode: ScanMode) {
        _uiState.update { it.copy(scanMode = mode) }
    }

    fun toggleAutoScan() {
        val nextEnabled = !_uiState.value.autoScanEnabled
        _uiState.update { it.copy(autoScanEnabled = nextEnabled) }
        autoScanJob?.cancel()
        if (nextEnabled) {
            autoScanJob = viewModelScope.launch {
                while (isActive) {
                    val state = _uiState.value
                    val canScan = state.telemetry.trackingStatus == ArTrackingStatus.TRACKING &&
                        state.scanStatus !is ScanStatus.Capturing &&
                        state.scanStatus !is ScanStatus.Analyzing &&
                        !state.showManualPinDialog &&
                        !state.showLabelsSheet &&
                        state.selectedLabelId == null
                    if (canScan) {
                        triggerScan(0.5f, 0.5f, isAuto = true)
                    }
                    delay(5_500L)
                }
            }
        }
    }

    fun triggerScan(
        targetNormX: Float = 0.5f,
        targetNormY: Float = 0.5f,
        isAuto: Boolean = false
    ) {
        val bridge = spatialBridge ?: return
        if (scanJob?.isActive == true) return

        val activeMode = _uiState.value.scanMode
        statusResetJob?.cancel()

        scanJob = viewModelScope.launch {
            var tickerJob: Job? = null
            try {
                _uiState.update { it.copy(scanStatus = ScanStatus.Capturing) }

                val bitmap = withTimeoutOrNull(3_000L) {
                    suspendCancellableCoroutine { cont ->
                        bridge.requestFrameBitmap { bmp ->
                            if (cont.isActive) cont.resume(bmp)
                        }
                    }
                }

                if (bitmap == null) {
                    if (!isAuto) {
                        _uiState.update {
                            it.copy(
                                scanStatus = ScanStatus.Error(
                                    "Caméra en cours d'initialisation, réessayez dans un instant."
                                )
                            )
                        }
                        scheduleStatusReset()
                    } else {
                        _uiState.update { it.copy(scanStatus = ScanStatus.Idle) }
                    }
                    return@launch
                }

                _uiState.update { it.copy(scanStatus = ScanStatus.Analyzing(0)) }

                tickerJob = launch {
                    var secs = 0
                    while (isActive) {
                        delay(1_000L)
                        secs++
                        _uiState.update { state ->
                            if (state.scanStatus is ScanStatus.Analyzing) {
                                state.copy(scanStatus = ScanStatus.Analyzing(secs))
                            } else {
                                state
                            }
                        }
                    }
                }

                // Race the network/SDK call against a hard 35s wall-clock timeout so the UI
                // can never hang even if an underlying App Check / Play Services task blocks.
                val deferred = CompletableDeferred<RecognitionResult>()
                val workerJob = viewModelScope.launch(Dispatchers.IO) {
                    val r = try {
                        recognitionService.identifyObjects(
                            bitmap = bitmap,
                            scanMode = activeMode,
                            targetNormX = targetNormX,
                            targetNormY = targetNormY
                        )
                    } catch (t: Throwable) {
                        if (t is kotlinx.coroutines.CancellationException) throw t
                        RecognitionResult.Error(
                            t.localizedMessage ?: "Erreur inattendue lors de l'analyse."
                        )
                    }
                    deferred.complete(r)
                }

                val result = try {
                    withTimeoutOrNull(36_000L) { deferred.await() }
                } finally {
                    if (!deferred.isCompleted) {
                        workerJob.cancel()
                    }
                }
                if (result == null) {
                    _uiState.update {
                        it.copy(
                            scanStatus = ScanStatus.Error(
                                "Délai dépassé (35s) : aucune réponse de l'IA. Vérifiez votre connexion Internet."
                            )
                        )
                    }
                    scheduleStatusReset(5_000L)
                    return@launch
                }

                when (result) {
                    is RecognitionResult.Success -> {
                        if (result.objects.isEmpty()) {
                            if (!isAuto) {
                                _uiState.update {
                                    it.copy(
                                        scanStatus = ScanStatus.Error(
                                            "Aucun objet identifiable détecté. Rapprochez-vous ou réessayez."
                                        )
                                    )
                                }
                                scheduleStatusReset()
                            } else {
                                _uiState.update { it.copy(scanStatus = ScanStatus.Idle) }
                            }
                        } else {
                            bridge.anchorDetectedObjects(result.objects)
                            _uiState.update {
                                it.copy(
                                    scanStatus = ScanStatus.Success(
                                        count = result.objects.size,
                                        primaryName = result.objects.first().name
                                    )
                                )
                            }
                            scheduleStatusReset(2_800L)
                        }
                    }

                    is RecognitionResult.Error -> {
                        _uiState.update { it.copy(scanStatus = ScanStatus.Error(result.message)) }
                        scheduleStatusReset(5_000L)
                    }
                }
            } finally {
                tickerJob?.cancel()
                val current = _uiState.value.scanStatus
                if (current is ScanStatus.Capturing || current is ScanStatus.Analyzing) {
                    _uiState.update { it.copy(scanStatus = ScanStatus.Idle) }
                }
            }
        }
    }

    fun selectLabel(id: String?) {
        _uiState.update { it.copy(selectedLabelId = id) }
    }

    fun renameAnchor(id: String, newName: String) {
        spatialBridge?.updateAnchorName(id, newName)
    }

    fun updateAnchorHeight(id: String, heightOffsetMeters: Float) {
        spatialBridge?.updateAnchorHeightOffset(id, heightOffsetMeters)
    }

    fun removeAnchor(id: String) {
        spatialBridge?.removeAnchor(id)
        _uiState.update { state ->
            if (state.selectedLabelId == id) state.copy(selectedLabelId = null) else state
        }
    }

    fun clearAllAnchors() {
        spatialBridge?.clearAllAnchors()
        _uiState.update {
            it.copy(
                anchoredLabels = emptyList(),
                selectedLabelId = null,
                showLabelsSheet = false
            )
        }
    }

    fun openLabelsSheet(show: Boolean) {
        _uiState.update { it.copy(showLabelsSheet = show) }
    }

    fun openManualPinDialog(normX: Float = 0.5f, normY: Float = 0.5f) {
        _uiState.update {
            it.copy(
                showManualPinDialog = true,
                pendingPinNormalizedPoint = normX to normY
            )
        }
    }

    fun dismissManualPinDialog() {
        _uiState.update { it.copy(showManualPinDialog = false) }
    }

    fun confirmManualPin(name: String) {
        val (nx, ny) = _uiState.value.pendingPinNormalizedPoint
        spatialBridge?.createManualAnchor(name, nx, ny)
        _uiState.update {
            it.copy(
                showManualPinDialog = false,
                scanStatus = ScanStatus.Success(count = 1, primaryName = name.trim())
            )
        }
        scheduleStatusReset(2_400L)
    }

    fun dismissStatusBanner() {
        scanJob?.cancel()
        statusResetJob?.cancel()
        _uiState.update { it.copy(scanStatus = ScanStatus.Idle) }
    }

    private fun scheduleStatusReset(delayMillis: Long = 3_200L) {
        statusResetJob?.cancel()
        statusResetJob = viewModelScope.launch {
            delay(delayMillis)
            _uiState.update { it.copy(scanStatus = ScanStatus.Idle) }
        }
    }

    override fun onCleared() {
        autoScanJob?.cancel()
        scanJob?.cancel()
        statusResetJob?.cancel()
        super.onCleared()
    }
}
