package com.hellomusic.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hellomusic.app.updater.ReleaseInfo
import com.hellomusic.app.updater.UpdateState
import java.io.File

@Composable
fun AppUpdateDialog(
    state: UpdateState,
    canInstallPackages: () -> Boolean,
    onCheckAgain: () -> Unit,
    onDownload: (ReleaseInfo) -> Unit,
    onInstall: (File) -> Unit,
    onOpenInstallSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    when (state) {
        UpdateState.Idle -> Unit

        UpdateState.Checking -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("ตรวจสอบอัปเดต") },
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                        Text("กำลังตรวจสอบเวอร์ชันล่าสุดจาก GitHub...")
                    }
                },
                confirmButton = {
                    TextButton(onClick = onDismiss) { Text("ปิด") }
                }
            )
        }

        is UpdateState.UpToDate -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                title = { Text("เป็นเวอร์ชันล่าสุดแล้ว") },
                text = { Text("Hello Music เวอร์ชัน ${state.currentVersion} เป็นเวอร์ชันล่าสุดในขณะนี้") },
                confirmButton = {
                    Button(onClick = onDismiss) { Text("ตกลง") }
                }
            )
        }

        is UpdateState.Available -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                title = { Text("มีเวอร์ชันใหม่ v${state.release.versionName}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "เวอร์ชันปัจจุบัน: v${state.currentVersion} • ขนาด ${formatFileSize(state.release.apkSizeBytes)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = state.release.releaseNotes,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { onDownload(state.release) },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("ดาวน์โหลดและอัปเดต")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text("ไว้ทีหลัง") }
                }
            )
        }

        is UpdateState.Downloading -> {
            val percent = (state.progress * 100).toInt().coerceIn(0, 100)
            AlertDialog(
                onDismissRequest = {},
                title = { Text("กำลังดาวน์โหลด v${state.release.versionName}") },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LinearProgressIndicator(
                            progress = { state.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "$percent%",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${formatFileSize(state.downloadedBytes)} / ${formatFileSize(state.totalBytes)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                confirmButton = {}
            )
        }

        is UpdateState.ReadyToInstall -> {
            val hasPermission = canInstallPackages()
            AlertDialog(
                onDismissRequest = onDismiss,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                title = { Text("พร้อมติดตั้ง v${state.release.versionName}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("ดาวน์โหลดไฟล์อัปเดตเสร็จเรียบร้อยแล้ว")
                        if (!hasPermission) {
                            Text(
                                text = "กรุณาอนุญาตสิทธิ์ \"ติดตั้งแอปที่ไม่รู้จัก\" ให้ Hello Music ก่อนติดตั้ง",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                confirmButton = {
                    if (hasPermission) {
                        Button(onClick = { onInstall(state.apkFile) }) {
                            Text("ติดตั้งตอนนี้")
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onOpenInstallSettings) {
                                Text("เปิดตั้งค่า")
                            }
                            Spacer(Modifier.width(2.dp))
                            Button(onClick = { onInstall(state.apkFile) }) {
                                Text("ติดตั้งเลย")
                            }
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text("ปิด") }
                }
            )
        }

        is UpdateState.Error -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("อัปเดตไม่สำเร็จ") },
                text = { Text(state.message) },
                confirmButton = {
                    Button(onClick = onCheckAgain) { Text("ลองใหม่") }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text("ปิด") }
                }
            )
        }
    }
}
