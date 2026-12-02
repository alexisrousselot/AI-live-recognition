package com.example.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.FrostWhite
import com.example.ui.theme.HudGlassSubtleBorder
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.OpticalCyanBright
import com.example.ui.theme.SlateMist

@Composable
fun CameraPermissionScreen(
    permanentlyDenied: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF0E2334), ObsidianVoid),
                    radius = 900f
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
        ) {
            SpatialOpticalEmblem(modifier = Modifier.size(164.dp))

            Spacer(modifier = Modifier.height(28.dp))

            Surface(
                color = OpticalCyan.copy(alpha = 0.14f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, OpticalCyan.copy(alpha = 0.45f))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ViewInAr,
                        contentDescription = null,
                        tint = OpticalCyanBright,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "ARCORE · VISION IA",
                        style = MaterialTheme.typography.labelMedium,
                        color = OpticalCyanBright
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = stringResource(R.string.permission_title),
                style = MaterialTheme.typography.displaySmall,
                color = FrostWhite,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = if (permanentlyDenied) {
                    stringResource(R.string.permission_denied_hint)
                } else {
                    stringResource(R.string.permission_subtitle)
                },
                style = MaterialTheme.typography.bodyLarge,
                color = SlateMist,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(32.dp))

            Button(
                onClick = if (permanentlyDenied) onOpenSettings else onRequestPermission,
                colors = ButtonDefaults.buttonColors(
                    containerColor = OpticalCyan,
                    contentColor = ObsidianVoid
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("grant_camera_button")
            ) {
                Icon(
                    imageVector = if (permanentlyDenied) Icons.Rounded.Settings
                    else Icons.Rounded.CameraAlt,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (permanentlyDenied) {
                        stringResource(R.string.permission_open_settings)
                    } else {
                        stringResource(R.string.permission_button_grant)
                    },
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    }
}

@Composable
fun ArCoreInstallScreen(
    onRequestInstall: () -> Unit,
    onContinueFallback: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp)
    ) {
        Surface(
            color = ObsidianSurface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, HudGlassSubtleBorder),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp)
            ) {
                SpatialOpticalEmblem(modifier = Modifier.size(120.dp))
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.arcore_install_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = FrostWhite,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.arcore_install_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateMist,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = onRequestInstall,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OpticalCyan,
                        contentColor = ObsidianVoid
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("install_arcore_button")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.arcore_install_action))
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onContinueFallback,
                    border = BorderStroke(1.dp, HudGlassSubtleBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = FrostWhite),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("continue_fallback_button")
                ) {
                    Text(stringResource(R.string.arcore_continue_fallback))
                }
            }
        }
    }
}

@Composable
private fun SpatialOpticalEmblem(modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "emblemAnim")
    val pulse by infinite.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "emblemPulse"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.54f
        val r = w * 0.25f

        // Ambient glow halo
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(OpticalCyan.copy(alpha = 0.28f), Color.Transparent),
                center = Offset(cx, cy),
                radius = w * 0.48f * pulse
            ),
            radius = w * 0.48f * pulse,
            center = Offset(cx, cy)
        )

        // Four optical viewfinder brackets
        val pad = w * 0.12f
        val cLen = w * 0.16f
        val bracketStroke = 3.5.dp.toPx()
        drawLine(OpticalCyan, Offset(pad, pad + cLen), Offset(pad, pad), bracketStroke, StrokeCap.Round)
        drawLine(OpticalCyan, Offset(pad, pad), Offset(pad + cLen, pad), bracketStroke, StrokeCap.Round)
        drawLine(OpticalCyan, Offset(w - pad - cLen, pad), Offset(w - pad, pad), bracketStroke, StrokeCap.Round)
        drawLine(OpticalCyan, Offset(w - pad, pad), Offset(w - pad, pad + cLen), bracketStroke, StrokeCap.Round)
        drawLine(OpticalCyan, Offset(pad, h - pad - cLen), Offset(pad, h - pad), bracketStroke, StrokeCap.Round)
        drawLine(OpticalCyan, Offset(pad, h - pad), Offset(pad + cLen, h - pad), bracketStroke, StrokeCap.Round)
        drawLine(OpticalCyan, Offset(w - pad - cLen, h - pad), Offset(w - pad, h - pad), bracketStroke, StrokeCap.Round)
        drawLine(OpticalCyan, Offset(w - pad, h - pad - cLen), Offset(w - pad, h - pad), bracketStroke, StrokeCap.Round)

        // Isometric wireframe 3D cube
        val dx = r * 0.866f
        val dy = r * 0.5f
        val top = Offset(cx, cy - r)
        val upperLeft = Offset(cx - dx, cy - dy)
        val upperRight = Offset(cx + dx, cy - dy)
        val center = Offset(cx, cy)
        val lowerLeft = Offset(cx - dx, cy + dy)
        val lowerRight = Offset(cx + dx, cy + dy)
        val bottom = Offset(cx, cy + r)

        val cubePath = Path().apply {
            moveTo(top.x, top.y)
            lineTo(upperRight.x, upperRight.y)
            lineTo(lowerRight.x, lowerRight.y)
            lineTo(bottom.x, bottom.y)
            lineTo(lowerLeft.x, lowerLeft.y)
            lineTo(upperLeft.x, upperLeft.y)
            close()
        }
        drawPath(cubePath, color = ObsidianElevated.copy(alpha = 0.75f))
        drawPath(cubePath, color = OpticalCyanBright, style = Stroke(width = 2.4.dp.toPx()))
        drawLine(OpticalCyanBright, upperLeft, center, 2.dp.toPx())
        drawLine(OpticalCyanBright, upperRight, center, 2.dp.toPx())
        drawLine(OpticalCyanBright, center, bottom, 2.dp.toPx())

        // Floating anchored tag pill above cube
        val pinBottom = Offset(cx, top.y - 6.dp.toPx())
        val pinTop = Offset(cx, pad + 6.dp.toPx())
        drawLine(OpticalCyan, pinBottom, pinTop, 2.dp.toPx(), StrokeCap.Round)
        drawCircle(OpticalCyanBright, radius = 5.dp.toPx(), center = pinTop)
    }
}
