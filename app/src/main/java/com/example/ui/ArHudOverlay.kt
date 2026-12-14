package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoMode
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ar.ArTrackingStatus
import com.example.ar.ScanArUiState
import com.example.ar.ScanMode
import com.example.ar.ScanStatus
import com.example.ar.TrackingEngineMode
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.EmeraldLock
import com.example.ui.theme.FrostWhite
import com.example.ui.theme.HudGlassDark
import com.example.ui.theme.HudGlassSubtleBorder
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.OpticalCyanBright
import com.example.ui.theme.SlateMist
import java.util.Locale

@Composable
fun ArHudOverlay(
    uiState: ScanArUiState,
    onScanClick: () -> Unit,
    onScanModeChange: (ScanMode) -> Unit,
    onToggleAutoScan: () -> Unit,
    onOpenManualPin: () -> Unit,
    onOpenLabelsSheet: () -> Unit,
    onClearAll: () -> Unit,
    onDismissStatus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isScanning = uiState.scanStatus is ScanStatus.Capturing ||
        uiState.scanStatus is ScanStatus.Analyzing

    Box(modifier = modifier.fillMaxSize()) {
        // Subtle top & bottom gradient scrims so HUD text stays ultra-legible against bright rooms
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(ObsidianVoid.copy(alpha = 0.72f), Color.Transparent)
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, ObsidianVoid.copy(alpha = 0.85f))
                    )
                )
        )

        // Center Optical Viewfinder Reticle
        OpticalViewfinderReticle(
            isScanning = isScanning,
            isSurfaceLocked = uiState.telemetry.reticleSurfaceLocked,
            distanceMeters = uiState.telemetry.reticleDistanceMeters,
            trackingStatus = uiState.telemetry.trackingStatus,
            scanMode = uiState.scanMode,
            modifier = Modifier.align(Alignment.Center)
        )

        // Top Telemetry Bar
        TopTelemetryBar(
            uiState = uiState,
            onOpenLabelsSheet = onOpenLabelsSheet,
            onClearAll = onClearAll,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )

        // Bottom Controls & Feedback Toast
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 16.dp)
        ) {
            // Dynamic status feedback pill
            AnimatedVisibility(
                visible = uiState.scanStatus !is ScanStatus.Idle,
                enter = fadeIn(tween(180)) + slideInVertically { it / 2 },
                exit = fadeOut(tween(180)) + slideOutVertically { it / 2 }
            ) {
                ScanStatusBanner(
                    status = uiState.scanStatus,
                    onClick = onDismissStatus,
                    modifier = Modifier.padding(bottom = 14.dp)
                )
            }

            // Scan Mode Switcher (Objet vs Scène)
            ScanModeSelector(
                selectedMode = uiState.scanMode,
                onSelect = onScanModeChange,
                modifier = Modifier.padding(bottom = 16.dp)
            )

            // Main Tactile Control Dock
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
            ) {
                // Auto-Scan Toggle
                HudActionPillButton(
                    icon = Icons.Outlined.AutoMode,
                    label = stringResource(R.string.action_auto_scan),
                    active = uiState.autoScanEnabled,
                    contentDescription = stringResource(R.string.cd_auto_scan_toggle),
                    onClick = onToggleAutoScan,
                    modifier = Modifier.testTag("auto_scan_toggle")
                )

                // Hero Scan Shutter Button
                SpatialScanShutterButton(
                    isScanning = isScanning,
                    onClick = onScanClick,
                    modifier = Modifier.testTag("scan_button")
                )

                // Manual 3D Pin Button
                HudActionPillButton(
                    icon = Icons.Outlined.PushPin,
                    label = stringResource(R.string.action_manual_pin),
                    active = false,
                    contentDescription = stringResource(R.string.cd_manual_pin),
                    onClick = onOpenManualPin,
                    modifier = Modifier.testTag("manual_pin_button")
                )
            }
        }
    }
}

@Composable
private fun TopTelemetryBar(
    uiState: ScanArUiState,
    onOpenLabelsSheet: () -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isTracking = uiState.telemetry.trackingStatus == ArTrackingStatus.TRACKING
    val statusDotColor by animateColorAsState(
        targetValue = when {
            uiState.engineMode == TrackingEngineMode.FALLBACK_3DOF -> OpticalCyan
            isTracking -> EmeraldLock
            else -> AmberPulse
        },
        label = "trackingDotColor"
    )

    val engineLabel = when (uiState.engineMode) {
        TrackingEngineMode.ARCORE_ACTIVE -> stringResource(R.string.engine_arcore_6dof)
        TrackingEngineMode.FALLBACK_3DOF -> stringResource(R.string.engine_fallback_3dof)
        else -> stringResource(R.string.engine_checking)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
    ) {
        // Left: Tracking engine & surface telemetry pill
        Surface(
            color = HudGlassDark,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, HudGlassSubtleBorder)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(statusDotColor)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = engineLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = FrostWhite
                )
                if (uiState.telemetry.detectedPlanesCount > 0) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "• ${uiState.telemetry.detectedPlanesCount} plans",
                        style = MaterialTheme.typography.labelSmall,
                        color = OpticalCyan
                    )
                }
            }
        }

        // Right: Anchored objects count + Clear All
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (uiState.anchoredLabels.isNotEmpty()) {
                Surface(
                    color = HudGlassDark,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, CoralAlert.copy(alpha = 0.45f))
                ) {
                    IconButton(
                        onClick = onClearAll,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("clear_all_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteSweep,
                            contentDescription = stringResource(R.string.cd_clear_all),
                            tint = CoralAlert,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Surface(
                color = HudGlassDark,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(
                    1.dp,
                    if (uiState.anchoredLabels.isNotEmpty()) OpticalCyan.copy(alpha = 0.6f)
                    else HudGlassSubtleBorder
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onOpenLabelsSheet)
                    .testTag("anchored_list_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Layers,
                        contentDescription = stringResource(R.string.cd_anchored_list),
                        tint = OpticalCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${uiState.anchoredLabels.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = FrostWhite
                    )
                }
            }
        }
    }
}

@Composable
private fun OpticalViewfinderReticle(
    isScanning: Boolean,
    isSurfaceLocked: Boolean,
    distanceMeters: Float?,
    trackingStatus: ArTrackingStatus,
    scanMode: ScanMode,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "reticleAnim")
    val sweepFraction by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scanSweep"
    )

    val boxScale by animateFloatAsState(
        targetValue = when {
            isScanning -> 0.92f
            scanMode == ScanMode.SCENE -> 1.32f
            isSurfaceLocked -> 0.96f
            else -> 1.04f
        },
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 360f),
        label = "reticleScale"
    )

    val bracketColor by animateColorAsState(
        targetValue = when {
            isScanning -> OpticalCyanBright
            isSurfaceLocked -> OpticalCyan
            trackingStatus != ArTrackingStatus.TRACKING -> AmberPulse.copy(alpha = 0.85f)
            else -> FrostWhite.copy(alpha = 0.75f)
        },
        label = "bracketColor"
    )

    val guidanceText = when (trackingStatus) {
        ArTrackingStatus.INITIALIZING -> stringResource(R.string.tracking_initializing)
        ArTrackingStatus.LIMITED_MOTION -> stringResource(R.string.tracking_limited_motion)
        ArTrackingStatus.LIMITED_LIGHT -> stringResource(R.string.tracking_limited_light)
        ArTrackingStatus.LIMITED_FEATURES -> stringResource(R.string.tracking_limited_features)
        ArTrackingStatus.PAUSED -> stringResource(R.string.tracking_initializing)
        ArTrackingStatus.TRACKING -> null
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        val reticleSizeDp = (138f * boxScale).dp
        Canvas(modifier = Modifier.size(reticleSizeDp)) {
            val w = size.width
            val h = size.height
            val corner = w * 0.22f
            val stroke = 3.dp.toPx()

            // Top-left bracket
            drawLine(bracketColor, Offset(0f, corner), Offset(0f, 0f), stroke, StrokeCap.Round)
            drawLine(bracketColor, Offset(0f, 0f), Offset(corner, 0f), stroke, StrokeCap.Round)
            // Top-right bracket
            drawLine(bracketColor, Offset(w - corner, 0f), Offset(w, 0f), stroke, StrokeCap.Round)
            drawLine(bracketColor, Offset(w, 0f), Offset(w, corner), stroke, StrokeCap.Round)
            // Bottom-left bracket
            drawLine(bracketColor, Offset(0f, h - corner), Offset(0f, h), stroke, StrokeCap.Round)
            drawLine(bracketColor, Offset(0f, h), Offset(corner, h), stroke, StrokeCap.Round)
            // Bottom-right bracket
            drawLine(bracketColor, Offset(w - corner, h), Offset(w, h), stroke, StrokeCap.Round)
            drawLine(bracketColor, Offset(w, h - corner), Offset(w, h), stroke, StrokeCap.Round)

            // Center precision crosshair dot
            val cx = w * 0.5f
            val cy = h * 0.5f
            val cross = 6.dp.toPx()
            drawLine(
                bracketColor.copy(alpha = 0.7f),
                Offset(cx - cross, cy),
                Offset(cx + cross, cy),
                1.5.dp.toPx(),
                StrokeCap.Round
            )
            drawLine(
                bracketColor.copy(alpha = 0.7f),
                Offset(cx, cy - cross),
                Offset(cx, cy + cross),
                1.5.dp.toPx(),
                StrokeCap.Round
            )

            // Active laser scan sweep line when analyzing
            if (isScanning) {
                val y = h * (0.1f + 0.8f * sweepFraction)
                drawLine(
                    brush = Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            OpticalCyanBright,
                            Color.Transparent
                        )
                    ),
                    start = Offset(6.dp.toPx(), y),
                    end = Offset(w - 6.dp.toPx(), y),
                    strokeWidth = 2.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (guidanceText != null) {
            Surface(
                color = HudGlassDark,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, AmberPulse.copy(alpha = 0.45f))
            ) {
                Text(
                    text = guidanceText,
                    style = MaterialTheme.typography.bodySmall,
                    color = AmberPulse,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                        .widthIn(max = 260.dp)
                )
            }
        } else if (distanceMeters != null) {
            val distFormatted = if (distanceMeters < 1f) {
                String.format(Locale.FRANCE, "%d cm", (distanceMeters * 100).toInt())
            } else {
                String.format(Locale.FRANCE, "%.2f m", distanceMeters)
            }
            Surface(
                color = HudGlassDark.copy(alpha = 0.65f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(
                    1.dp,
                    if (isSurfaceLocked) OpticalCyan.copy(alpha = 0.5f) else HudGlassSubtleBorder
                )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = distFormatted,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSurfaceLocked) OpticalCyanBright else SlateMist
                    )
                    if (isSurfaceLocked) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "· ${stringResource(R.string.surface_locked_badge)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = OpticalCyan
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanModeSelector(
    selectedMode: ScanMode,
    onSelect: (ScanMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = HudGlassDark,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, HudGlassSubtleBorder),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(4.dp)
        ) {
            ModeChip(
                text = stringResource(R.string.action_scan_focus),
                icon = Icons.Rounded.CenterFocusStrong,
                selected = selectedMode == ScanMode.FOCUS,
                onClick = { onSelect(ScanMode.FOCUS) },
                modifier = Modifier.testTag("mode_focus_button")
            )
            Spacer(modifier = Modifier.width(4.dp))
            ModeChip(
                text = stringResource(R.string.action_scan_scene),
                icon = Icons.Rounded.ViewInAr,
                selected = selectedMode == ScanMode.SCENE,
                onClick = { onSelect(ScanMode.SCENE) },
                modifier = Modifier.testTag("mode_scene_button")
            )
        }
    }
}

@Composable
private fun ModeChip(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg by animateColorAsState(
        targetValue = if (selected) OpticalCyan.copy(alpha = 0.22f) else Color.Transparent,
        label = "modeChipBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) OpticalCyanBright else SlateMist,
        label = "modeChipContent"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor
        )
    }
}

@Composable
private fun SpatialScanShutterButton(
    isScanning: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "shutterPulse")
    val pulseScale by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(700, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "shutterScale"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(80.dp)
            .clip(CircleShape)
            .clickable(enabled = !isScanning, onClick = onClick)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = (size.minDimension * 0.46f) * if (isScanning) pulseScale else 1f
            drawCircle(
                color = OpticalCyan.copy(alpha = if (isScanning) 0.45f else 0.9f),
                radius = radius,
                style = Stroke(width = 3.dp.toPx())
            )
        }

        Surface(
            color = if (isScanning) OpticalCyan.copy(alpha = 0.28f) else OpticalCyan,
            shape = CircleShape,
            modifier = Modifier.size(62.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (isScanning) {
                    CircularProgressIndicator(
                        color = OpticalCyanBright,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(28.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.CenterFocusStrong,
                        contentDescription = stringResource(R.string.cd_scan_button),
                        tint = ObsidianVoid,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HudActionPillButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor by animateColorAsState(
        targetValue = if (active) OpticalCyan else HudGlassSubtleBorder,
        label = "pillBorder"
    )
    val tint by animateColorAsState(
        targetValue = if (active) OpticalCyanBright else FrostWhite,
        label = "pillTint"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Surface(
            color = if (active) OpticalCyan.copy(alpha = 0.2f) else HudGlassDark,
            shape = CircleShape,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.size(48.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = tint,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) OpticalCyanBright else SlateMist
        )
    }
}

@Composable
private fun ScanStatusBanner(
    status: ScanStatus,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (text, accent, icon) = when (status) {
        ScanStatus.Idle -> return
        ScanStatus.Capturing -> Triple(
            stringResource(R.string.status_capturing),
            OpticalCyan,
            null
        )
        is ScanStatus.Analyzing -> Triple(
            if (status.elapsedSeconds > 0) {
                "${stringResource(R.string.status_analyzing)} (${status.elapsedSeconds}s · Annuler)"
            } else {
                stringResource(R.string.status_analyzing)
            },
            OpticalCyanBright,
            null
        )
        is ScanStatus.Success -> Triple(
            if (status.count == 1) {
                stringResource(R.string.status_anchored_single, status.primaryName)
            } else {
                stringResource(R.string.status_anchored_multiple, status.count)
            },
            EmeraldLock,
            Icons.Rounded.CheckCircle
        )
        is ScanStatus.Error -> Triple(
            status.message,
            CoralAlert,
            Icons.Rounded.ErrorOutline
        )
    }

    Surface(
        color = HudGlassDark,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
        modifier = modifier
            .widthIn(max = 340.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            } else {
                CircularProgressIndicator(
                    color = accent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = FrostWhite
            )
        }
    }
}
