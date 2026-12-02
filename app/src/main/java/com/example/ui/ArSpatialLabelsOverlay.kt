package com.example.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ar.AnchoredObjectLabel
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.FrostWhite
import com.example.ui.theme.HudGlassDark
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.OpticalCyanBright
import com.example.ui.theme.SlateMist
import java.util.Locale

/**
 * Renders 3D-projected floating object name tags and luminous anchor stems at 60fps
 * directly above each tracked physical object.
 */
@Composable
fun ArSpatialLabelsOverlay(
    labels: List<AnchoredObjectLabel>,
    selectedLabelId: String?,
    tapPulsePoint: Pair<Float, Float>?,
    tapPulseSequence: Int,
    onLabelClick: (AnchoredObjectLabel) -> Unit,
    modifier: Modifier = Modifier
) {
    val visibleLabels = remember(labels) {
        labels.filter { it.isVisible }
    }

    val tapRippleProgress = remember { Animatable(1f) }
    LaunchedEffect(tapPulseSequence) {
        if (tapPulsePoint != null && tapPulseSequence > 0) {
            tapRippleProgress.snapTo(0f)
            tapRippleProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing)
            )
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Layer 1: 3D Anchor pins, vertical luminous tether lines, and tap scan ripple
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Tap-to-scan ripple ring
            if (tapPulsePoint != null && tapRippleProgress.value < 1f) {
                val p = tapRippleProgress.value
                val center = Offset(tapPulsePoint.first, tapPulsePoint.second)
                val radius = (18f + p * 68f)
                val alpha = (1f - p).coerceIn(0f, 1f)
                drawCircle(
                    color = OpticalCyan.copy(alpha = alpha * 0.7f),
                    radius = radius,
                    center = center,
                    style = Stroke(width = 3.5f * (1f - p * 0.5f))
                )
                drawCircle(
                    color = OpticalCyanBright.copy(alpha = alpha * 0.9f),
                    radius = 6f * (1f - p * 0.4f),
                    center = center
                )
            }

            // Anchor stems and ground/surface anchor dots
            for (label in visibleLabels) {
                val isSelected = label.id == selectedLabelId
                val accent = when {
                    isSelected -> OpticalCyanBright
                    label.isManual -> AmberPulse
                    else -> OpticalCyan
                }

                val anchorPt = Offset(label.anchorScreenX, label.anchorScreenY)
                val labelPt = Offset(label.screenX, label.screenY)

                // Luminous tether stem connecting the 3D object anchor to the hovering label above
                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.85f),
                            accent.copy(alpha = 0.25f)
                        ),
                        start = anchorPt,
                        end = labelPt
                    ),
                    start = anchorPt,
                    end = labelPt,
                    strokeWidth = if (isSelected) 3.5f else 2.2f
                )

                // Outer translucent halo around 3D anchor point
                drawCircle(
                    color = accent.copy(alpha = if (isSelected) 0.35f else 0.22f),
                    radius = if (isSelected) 22f else 15f,
                    center = anchorPt
                )

                // Crisp ring
                drawCircle(
                    color = accent.copy(alpha = 0.9f),
                    radius = if (isSelected) 11f else 8f,
                    center = anchorPt,
                    style = Stroke(width = 2.2f)
                )

                // Solid center dot locked to the 3D surface
                drawCircle(
                    color = FrostWhite,
                    radius = 4f,
                    center = anchorPt
                )
            }
        }

        // Layer 2: GPU-accelerated floating frosted-glass name tags
        for (label in visibleLabels) {
            key(label.id) {
                FloatingSpatialLabelPill(
                    label = label,
                    isSelected = label.id == selectedLabelId,
                    onClick = { onLabelClick(label) }
                )
            }
        }
    }
}

@Composable
private fun FloatingSpatialLabelPill(
    label: AnchoredObjectLabel,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    var pillWidth by remember { mutableIntStateOf(0) }
    var pillHeight by remember { mutableIntStateOf(0) }

    val depthScale = remember(label.distanceMeters, isSelected) {
        val raw = (1.18f - (label.distanceMeters * 0.085f)).coerceIn(0.84f, 1.08f)
        if (isSelected) (raw * 1.07f).coerceAtMost(1.14f) else raw
    }

    val accentColor = when {
        isSelected -> OpticalCyanBright
        label.isManual -> AmberPulse
        else -> OpticalCyan
    }

    val distanceText = remember(label.distanceMeters) {
        if (label.distanceMeters < 1.0f) {
            String.format(Locale.FRANCE, "%d cm", (label.distanceMeters * 100).toInt())
        } else {
            String.format(Locale.FRANCE, "%.1f m", label.distanceMeters)
        }
    }

    Box(
        modifier = Modifier
            .onSizeChanged { size ->
                pillWidth = size.width
                pillHeight = size.height
            }
            .graphicsLayer {
                // Center horizontally on screenX, anchor bottom edge directly at screenY
                translationX = label.screenX - (pillWidth * 0.5f)
                translationY = label.screenY - pillHeight.toFloat()
                scaleX = depthScale
                scaleY = depthScale
            }
    ) {
        Surface(
            color = HudGlassDark,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = accentColor.copy(alpha = if (isSelected) 0.95f else 0.55f)
            ),
            shadowElevation = if (isSelected) 10.dp else 4.dp,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onClick)
                .testTag("spatial_label_${label.id}")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .widthIn(max = 220.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = label.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = FrostWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = distanceText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected) OpticalCyanBright else SlateMist,
                    modifier = Modifier
                        .background(
                            color = Color.White.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
        }
    }
}
