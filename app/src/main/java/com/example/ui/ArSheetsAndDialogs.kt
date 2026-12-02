package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Height
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ar.AnchoredObjectLabel
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.EmeraldLock
import com.example.ui.theme.FrostWhite
import com.example.ui.theme.HudGlassSubtleBorder
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.OpticalCyanBright
import com.example.ui.theme.SlateMist
import com.example.ui.theme.SlateMuted
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnchorInspectorSheet(
    label: AnchoredObjectLabel,
    onRename: (String) -> Unit,
    onHeightChange: (Float) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var editedName by remember(label.id) { mutableStateOf(label.name) }
    var heightOffset by remember(label.id) { mutableFloatStateOf(label.heightOffsetMeters) }

    val distanceText = if (label.distanceMeters < 1.0f) {
        String.format(Locale.FRANCE, "%d cm", (label.distanceMeters * 100).toInt())
    } else {
        String.format(Locale.FRANCE, "%.2f m", label.distanceMeters)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface,
        contentColor = FrostWhite,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (label.isManual) AmberPulse else OpticalCyan)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.inspector_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = FrostWhite
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_close_sheet),
                        tint = SlateMist
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Category + Live Distance telemetry chips
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = ObsidianElevated,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, HudGlassSubtleBorder)
                ) {
                    Text(
                        text = label.category,
                        style = MaterialTheme.typography.labelMedium,
                        color = OpticalCyanBright,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
                Surface(
                    color = ObsidianElevated,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, HudGlassSubtleBorder)
                ) {
                    Text(
                        text = "${stringResource(R.string.inspector_distance_label)} : $distanceText",
                        style = MaterialTheme.typography.labelMedium,
                        color = FrostWhite,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            if (label.detail.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = label.detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateMist
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Editable Name field
            OutlinedTextField(
                value = editedName,
                onValueChange = { editedName = it },
                label = { Text(stringResource(R.string.inspector_name_label)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = OpticalCyan,
                    unfocusedBorderColor = HudGlassSubtleBorder,
                    focusedLabelColor = OpticalCyan,
                    unfocusedLabelColor = SlateMist,
                    focusedTextColor = FrostWhite,
                    unfocusedTextColor = FrostWhite,
                    cursorColor = OpticalCyan
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("inspector_name_input")
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Elevation slider above object
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Height,
                        contentDescription = null,
                        tint = OpticalCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.inspector_height_label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = FrostWhite
                    )
                }
                Text(
                    text = "+${(heightOffset * 100).toInt()} cm",
                    style = MaterialTheme.typography.labelMedium,
                    color = OpticalCyanBright
                )
            }

            Slider(
                value = heightOffset,
                onValueChange = { newVal ->
                    heightOffset = newVal
                    onHeightChange(newVal)
                },
                valueRange = 0.04f..0.45f,
                colors = SliderDefaults.colors(
                    thumbColor = OpticalCyan,
                    activeTrackColor = OpticalCyan,
                    inactiveTrackColor = ObsidianElevated
                ),
                modifier = Modifier.testTag("inspector_height_slider")
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onDelete,
                    border = BorderStroke(1.dp, CoralAlert.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralAlert),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("inspector_delete_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = stringResource(R.string.cd_delete_anchor),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_delete))
                }

                Button(
                    onClick = {
                        if (editedName.isNotBlank()) {
                            onRename(editedName.trim())
                        }
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OpticalCyan,
                        contentColor = ObsidianVoid
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("inspector_save_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnchoredObjectsListSheet(
    labels: List<AnchoredObjectLabel>,
    onSelectLabel: (AnchoredObjectLabel) -> Unit,
    onDeleteLabel: (String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface,
        contentColor = FrostWhite,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.anchored_list_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = FrostWhite
                )
                if (labels.isNotEmpty()) {
                    TextButton(
                        onClick = onClearAll,
                        colors = ButtonDefaults.textButtonColors(contentColor = CoralAlert)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteSweep,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.action_clear_all))
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (labels.isEmpty()) {
                Surface(
                    color = ObsidianElevated,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, HudGlassSubtleBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.anchored_list_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SlateMist,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(labels, key = { it.id }) { item ->
                        AnchoredObjectRow(
                            label = item,
                            onClick = {
                                onDismiss()
                                onSelectLabel(item)
                            },
                            onDelete = { onDeleteLabel(item.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnchoredObjectRow(
    label: AnchoredObjectLabel,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val distText = if (label.distanceMeters < 1.0f) {
        String.format(Locale.FRANCE, "%d cm", (label.distanceMeters * 100).toInt())
    } else {
        String.format(Locale.FRANCE, "%.1f m", label.distanceMeters)
    }

    Surface(
        color = ObsidianElevated,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, HudGlassSubtleBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (label.isManual) AmberPulse else OpticalCyan)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = FrostWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${label.category} · $distText",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateMist
                    )
                    Icon(
                        imageVector = if (label.isVisible) Icons.Rounded.Visibility
                        else Icons.Rounded.VisibilityOff,
                        contentDescription = null,
                        tint = if (label.isVisible) EmeraldLock else SlateMuted,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = stringResource(R.string.cd_delete_anchor),
                    tint = SlateMist,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun ManualPinDialog(
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        titleContentColor = FrostWhite,
        textContentColor = SlateMist,
        icon = {
            Icon(
                imageVector = Icons.Outlined.PushPin,
                contentDescription = null,
                tint = AmberPulse
            )
        },
        title = {
            Text(
                text = stringResource(R.string.manual_pin_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text(stringResource(R.string.manual_pin_hint)) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = OpticalCyan,
                    unfocusedBorderColor = HudGlassSubtleBorder,
                    focusedTextColor = FrostWhite,
                    unfocusedTextColor = FrostWhite,
                    cursorColor = OpticalCyan
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("manual_pin_input")
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) onConfirm(name.trim())
                },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = OpticalCyan,
                    contentColor = ObsidianVoid
                ),
                modifier = Modifier.testTag("manual_pin_confirm_button")
            ) {
                Text(stringResource(R.string.manual_pin_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = SlateMist)
            }
        }
    )
}
