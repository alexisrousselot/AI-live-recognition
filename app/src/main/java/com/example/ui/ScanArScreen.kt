package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ar.ScanArViewModel
import com.example.ar.TrackingEngineMode
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.OpticalCyan
import com.google.ar.core.ArCoreApk
import kotlinx.coroutines.delay

private const val TAG = "ScanArScreen"

@Composable
fun ScanArScreen(
    viewModel: ScanArViewModel = viewModel()
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasRequestedPermissionOnce by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        hasRequestedPermissionOnce = true
    }

    var tapPulsePoint by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var tapPulseSequence by remember { mutableIntStateOf(0) }
    var installRequestTrigger by remember { mutableIntStateOf(0) }

    // Close open sheets/dialogs gracefully on system Back press
    BackHandler(
        enabled = uiState.selectedLabelId != null ||
            uiState.showLabelsSheet ||
            uiState.showManualPinDialog
    ) {
        when {
            uiState.showManualPinDialog -> viewModel.dismissManualPinDialog()
            uiState.selectedLabelId != null -> viewModel.selectLabel(null)
            uiState.showLabelsSheet -> viewModel.openLabelsSheet(false)
        }
    }

    // Check ARCore availability and installation status once camera permission is granted
    LaunchedEffect(hasCameraPermission, installRequestTrigger) {
        if (!hasCameraPermission) return@LaunchedEffect

        val hasArCorePackage = isPackageInstalled(context, "com.google.ar.core")
        val hasPlayInstallService = canBindPlayStoreInstallService(context)

        // If neither ARCore Services nor Play Store's install service is available,
        // skip ARCore availability/install calls so we don't trigger InstallService bind errors.
        if (!hasArCorePackage && !hasPlayInstallService) {
            Log.i(TAG, "ARCore package and Play Store install service unavailable; activating 3DoF mode.")
            viewModel.setEngineMode(TrackingEngineMode.FALLBACK_3DOF)
            return@LaunchedEffect
        }

        try {
            var availability = ArCoreApk.getInstance().checkAvailability(context)
            var attempts = 0
            while (availability.isTransient && attempts < 10) {
                delay(200L)
                availability = ArCoreApk.getInstance().checkAvailability(context)
                attempts++
            }

            when (availability) {
                ArCoreApk.Availability.SUPPORTED_INSTALLED -> {
                    // ARCore is already installed; start session directly without binding Play Store.
                    viewModel.setEngineMode(TrackingEngineMode.ARCORE_ACTIVE)
                }

                ArCoreApk.Availability.SUPPORTED_APK_TOO_OLD,
                ArCoreApk.Availability.SUPPORTED_NOT_INSTALLED -> {
                    if (!hasPlayInstallService || activity == null) {
                        viewModel.setEngineMode(TrackingEngineMode.FALLBACK_3DOF)
                    } else if (installRequestTrigger > 0) {
                        val installStatus = runCatching {
                            ArCoreApk.getInstance().requestInstall(activity, true)
                        }.getOrNull()
                        when (installStatus) {
                            ArCoreApk.InstallStatus.INSTALLED -> {
                                viewModel.setEngineMode(TrackingEngineMode.ARCORE_ACTIVE)
                            }
                            ArCoreApk.InstallStatus.INSTALL_REQUESTED -> {
                                viewModel.setEngineMode(TrackingEngineMode.ARCORE_INSTALL_REQUIRED)
                            }
                            null -> {
                                viewModel.setEngineMode(TrackingEngineMode.FALLBACK_3DOF)
                            }
                        }
                    } else {
                        viewModel.setEngineMode(TrackingEngineMode.ARCORE_INSTALL_REQUIRED)
                    }
                }

                else -> {
                    Log.i(TAG, "ARCore unavailable ($availability), activating 3DoF camera mode.")
                    viewModel.setEngineMode(TrackingEngineMode.FALLBACK_3DOF)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "ARCore availability check failed; switching to 3DoF camera mode", e)
            viewModel.setEngineMode(TrackingEngineMode.FALLBACK_3DOF)
        }
    }

    if (!hasCameraPermission) {
        val showRationale = activity != null &&
            ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
        val permanentlyDenied = hasRequestedPermissionOnce && !showRationale

        CameraPermissionScreen(
            permanentlyDenied = permanentlyDenied,
            onRequestPermission = {
                permissionLauncher.launch(Manifest.permission.CAMERA)
            },
            onOpenSettings = {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                )
                context.startActivity(intent)
            }
        )
        return
    }

    when (uiState.engineMode) {
        TrackingEngineMode.CHECKING -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianVoid)
            ) {
                CircularProgressIndicator(color = OpticalCyan)
            }
        }

        TrackingEngineMode.ARCORE_INSTALL_REQUIRED -> {
            ArCoreInstallScreen(
                onRequestInstall = { installRequestTrigger++ },
                onContinueFallback = {
                    viewModel.setEngineMode(TrackingEngineMode.FALLBACK_3DOF)
                }
            )
        }

        TrackingEngineMode.ARCORE_ACTIVE,
        TrackingEngineMode.FALLBACK_3DOF -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianVoid)
            ) {
                val handleViewportTap: (Float, Float, Float, Float) -> Unit =
                    { normX, normY, pxX, pxY ->
                        tapPulsePoint = pxX to pxY
                        tapPulseSequence++
                        viewModel.triggerScan(targetNormX = normX, targetNormY = normY)
                    }

                if (uiState.engineMode == TrackingEngineMode.ARCORE_ACTIVE) {
                    ArCoreCameraViewport(
                        onBridgeReady = viewModel::attachSpatialBridge,
                        onLabelsUpdated = viewModel::onLabelsProjected,
                        onTelemetryUpdated = viewModel::onTelemetryUpdated,
                        onSessionError = { msg ->
                            Log.w(TAG, "ARCore session error ($msg); falling back to 3DoF mode")
                            viewModel.reportArError(msg)
                            viewModel.setEngineMode(TrackingEngineMode.FALLBACK_3DOF)
                        },
                        onViewportTap = handleViewportTap
                    )
                } else {
                    FallbackCameraXViewport(
                        onBridgeReady = viewModel::attachSpatialBridge,
                        onLabelsUpdated = viewModel::onLabelsProjected,
                        onTelemetryUpdated = viewModel::onTelemetryUpdated,
                        onViewportTap = handleViewportTap
                    )
                }

                // Real-time 3D-anchored floating object name labels
                ArSpatialLabelsOverlay(
                    labels = uiState.anchoredLabels,
                    selectedLabelId = uiState.selectedLabelId,
                    tapPulsePoint = tapPulsePoint,
                    tapPulseSequence = tapPulseSequence,
                    onLabelClick = { label -> viewModel.selectLabel(label.id) }
                )

                // Optical HUD controls & telemetry
                ArHudOverlay(
                    uiState = uiState,
                    onScanClick = { viewModel.triggerScan(0.5f, 0.5f) },
                    onScanModeChange = viewModel::setScanMode,
                    onToggleAutoScan = viewModel::toggleAutoScan,
                    onOpenManualPin = { viewModel.openManualPinDialog(0.5f, 0.5f) },
                    onOpenLabelsSheet = { viewModel.openLabelsSheet(true) },
                    onClearAll = viewModel::clearAllAnchors,
                    onDismissStatus = viewModel::dismissStatusBanner
                )

                // Selected anchor inspector sheet
                uiState.selectedLabel?.let { selected ->
                    AnchorInspectorSheet(
                        label = selected,
                        onRename = { newName -> viewModel.renameAnchor(selected.id, newName) },
                        onHeightChange = { h -> viewModel.updateAnchorHeight(selected.id, h) },
                        onDelete = { viewModel.removeAnchor(selected.id) },
                        onDismiss = { viewModel.selectLabel(null) }
                    )
                }

                // Anchored objects overview list sheet
                if (uiState.showLabelsSheet) {
                    AnchoredObjectsListSheet(
                        labels = uiState.anchoredLabels,
                        onSelectLabel = { label -> viewModel.selectLabel(label.id) },
                        onDeleteLabel = viewModel::removeAnchor,
                        onClearAll = viewModel::clearAllAnchors,
                        onDismiss = { viewModel.openLabelsSheet(false) }
                    )
                }

                // Manual custom 3D pin dialog
                if (uiState.showManualPinDialog) {
                    ManualPinDialog(
                        onConfirm = viewModel::confirmManualPin,
                        onDismiss = viewModel::dismissManualPinDialog
                    )
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun isPackageInstalled(context: Context, packageName: String): Boolean {
    return try {
        context.packageManager.getPackageInfo(packageName, 0)
        true
    } catch (_: Exception) {
        false
    }
}

private fun canBindPlayStoreInstallService(context: Context): Boolean {
    return try {
        val intent = Intent("com.google.android.play.core.install.BIND_INSTALL_SERVICE")
            .setPackage("com.android.vending")
        val resolved = context.packageManager.queryIntentServices(intent, 0)
        resolved.isNotEmpty()
    } catch (_: Exception) {
        false
    }
}

