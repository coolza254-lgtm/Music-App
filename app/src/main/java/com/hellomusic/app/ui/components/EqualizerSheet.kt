package com.hellomusic.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.hellomusic.app.audio.EqPresets
import com.hellomusic.app.audio.EqualizerUiState
import com.hellomusic.app.audio.OutputDeviceKind
import com.hellomusic.app.audio.OutputMonitorUiState
import com.hellomusic.app.ui.theme.EditorialColors
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerSheet(
    state: EqualizerUiState,
    showOutputMonitor: Boolean,
    outputMonitor: OutputMonitorUiState,
    onRequestBluetoothPermission: () -> Unit,
    onAssociateBluetoothDevice: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleAutoSwitch: (Boolean) -> Unit,
    onSelectPreset: (String) -> Unit,
    onBandLevelChange: (Int, Int) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onReset: () -> Unit,
    onOpenGalaxyWearable: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val device = state.currentDevice

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = EditorialColors.CardWhite
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Column {
                Text(
                    text = "หูฟัง & สัญญาณเสียง",
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Serif),
                    color = EditorialColors.Charcoal
                )
                Text(
                    text = "เสียงต้นฉบับ ไม่มี EQ หรือเอฟเฟกต์",
                    style = MaterialTheme.typography.bodySmall,
                    color = EditorialColors.MutedGray
                )
            }

            // Connected Output Device Card + Galaxy Wearable Shortcut
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (device.isGalaxyBuds) EditorialColors.TerracottaSoft else EditorialColors.Stone,
                border = BorderStroke(
                    0.8.dp,
                    if (device.isGalaxyBuds) EditorialColors.Terracotta.copy(alpha = 0.35f)
                    else EditorialColors.Hairline
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = EditorialColors.CardWhite,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                val icon = when (device.kind) {
                                    OutputDeviceKind.BLUETOOTH -> Icons.Rounded.BluetoothAudio
                                    OutputDeviceKind.WIRED -> Icons.Rounded.Headphones
                                    OutputDeviceKind.USB -> Icons.Rounded.Usb
                                    OutputDeviceKind.SPEAKER -> Icons.Rounded.Speaker
                                }
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (device.isGalaxyBuds) EditorialColors.Terracotta else EditorialColors.Charcoal
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = device.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = EditorialColors.Charcoal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    device.isGalaxyBudsCore && state.hasSavedProfileForCurrentDevice ->
                                        "พบ Galaxy Buds Core • โหลดโปรไฟล์ที่บันทึกไว้อัตโนมัติ"
                                    device.isGalaxyBudsCore ->
                                        "พบ Galaxy Buds Core • พร้อมโปรไฟล์แนะนำ Buds Core Hi-Fi"
                                    state.hasSavedProfileForCurrentDevice ->
                                        "ใช้โปรไฟล์ EQ ของอุปกรณ์นี้อัตโนมัติ"
                                    else ->
                                        "ปรับแต่งค่าเสียงเพื่อบันทึกแยกตามอุปกรณ์นี้ได้ทันที"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = EditorialColors.MutedGray
                            )
                        }
                    }

                    if (showOutputMonitor) {
                        HorizontalDivider(
                            thickness = 0.6.dp,
                            color = EditorialColors.Hairline.copy(alpha = 0.9f)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            if (outputMonitor.sourceSummary.isNotBlank()) {
                                SignalPathRow(
                                    label = "ต้นฉบับ",
                                    value = outputMonitor.sourceSummary,
                                    valueColor = EditorialColors.Charcoal
                                )
                            }
                            if (outputMonitor.outputSummary.isNotBlank()) {
                                SignalPathRow(
                                    label = "ขาออก",
                                    value = outputMonitor.outputSummary,
                                    valueColor = if (outputMonitor.isPlaying || outputMonitor.isDirectLossless) {
                                        EditorialColors.Terracotta
                                    } else {
                                        EditorialColors.Charcoal
                                    },
                                    bold = true
                                )
                            }
                            if (outputMonitor.capabilitySummary.isNotBlank()) {
                                SignalPathRow(
                                    label = "รองรับ",
                                    value = outputMonitor.capabilitySummary,
                                    valueColor = EditorialColors.MutedGray
                                )
                            }
                            if (outputMonitor.statusHint.isNotBlank()) {
                                Text(
                                    text = outputMonitor.statusHint,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EditorialColors.SoftGray,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                            if (outputMonitor.needsBluetoothPermissionPrompt) {
                                TextButton(
                                    onClick = onRequestBluetoothPermission,
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                                    modifier = Modifier.padding(top = 2.dp)
                                ) {
                                    Text(
                                        text = "อนุญาตสิทธิ์ Bluetooth เพื่ออ่าน Codec จริง",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = EditorialColors.Terracotta
                                    )
                                }
                            } else if (outputMonitor.needsCompanionAssociationPrompt) {
                                OutlinedButton(
                                    onClick = onAssociateBluetoothDevice,
                                    border = BorderStroke(0.9.dp, EditorialColors.Terracotta),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = EditorialColors.CardWhite,
                                        contentColor = EditorialColors.Terracotta
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp)
                                ) {
                                    Text(
                                        text = "เชื่อมโยง ${outputMonitor.shortDeviceName} เพื่ออ่าน Codec จริง",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onOpenGalaxyWearable,
                        border = BorderStroke(
                            0.8.dp,
                            if (device.isGalaxyBuds) EditorialColors.Terracotta.copy(alpha = 0.5f)
                            else EditorialColors.Hairline
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = EditorialColors.CardWhite,
                            contentColor = if (device.isGalaxyBuds) EditorialColors.Terracotta else EditorialColors.Charcoal
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (state.galaxyWearableInstalled) {
                                "เปิด Galaxy Wearable (ANC / Touch)"
                            } else {
                                "เปิดการตั้งค่า Bluetooth"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VerticalEqSlider(
    value: Float,
    enabled: Boolean,
    onValueChange: (Float) -> Unit
) {
    Slider(
        value = value,
        enabled = enabled,
        onValueChange = onValueChange,
        colors = SliderDefaults.colors(
            thumbColor = EditorialColors.Terracotta,
            activeTrackColor = EditorialColors.Terracotta,
            inactiveTrackColor = EditorialColors.Hairline,
            disabledThumbColor = EditorialColors.SoftGray,
            disabledActiveTrackColor = EditorialColors.Hairline
        ),
        modifier = Modifier
            .graphicsLayer {
                rotationZ = 270f
                transformOrigin = TransformOrigin(0f, 0f)
            }
            .layout { measurable, constraints ->
                val placeable = measurable.measure(
                    Constraints(
                        minWidth = constraints.minHeight,
                        maxWidth = constraints.maxHeight,
                        minHeight = constraints.minWidth,
                        maxHeight = constraints.maxWidth
                    )
                )
                layout(placeable.height, placeable.width) {
                    placeable.place(-placeable.width, 0)
                }
            }
            .width(142.dp)
            .height(36.dp)
    )
}

@Composable
private fun SignalPathRow(
    label: String,
    value: String,
    valueColor: Color,
    bold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = EditorialColors.SoftGray,
            modifier = Modifier.width(46.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = valueColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}
