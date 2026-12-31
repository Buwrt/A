package com.lineflash.pro.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.UsbOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lineflash.pro.flash.FlashManager
import com.lineflash.pro.ui.components.GradientButton
import com.lineflash.pro.ui.components.HeroHeader
import com.lineflash.pro.ui.components.LogPanel
import com.lineflash.pro.ui.components.PanelCard
import com.lineflash.pro.ui.components.ProgressBar
import com.lineflash.pro.ui.components.StatusPill
import com.lineflash.pro.ui.theme.AccentPurple
import com.lineflash.pro.ui.theme.BgElevated
import com.lineflash.pro.ui.theme.BgSurface
import com.lineflash.pro.ui.theme.BgSurfaceVariant
import com.lineflash.pro.ui.theme.BrandBlue
import com.lineflash.pro.ui.theme.BrandBlueBright
import com.lineflash.pro.ui.theme.BrandTeal
import com.lineflash.pro.ui.theme.BrandTealBright
import com.lineflash.pro.ui.theme.LogAmber
import com.lineflash.pro.ui.theme.SuccessGreen
import com.lineflash.pro.ui.theme.TextPrimary
import com.lineflash.pro.ui.theme.TextSecondary
import com.lineflash.pro.ui.theme.TextTertiary
import com.lineflash.pro.usb.DeviceType
import com.lineflash.pro.viewmodel.DeviceViewModel
import com.lineflash.pro.viewmodel.UiState

private val COMMON_PARTITIONS = listOf(
    "boot", "init_boot", "vendor_boot", "dtbo", "vbmeta",
    "recovery", "system", "vendor", "product"
)

@Composable
fun HomeScreen(vm: DeviceViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        HeroHeader("LineFlash Pro", "免Root线刷 · OPPO / 真我 / 一加", Icons.Rounded.Bolt)
        PanelCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (state.attached) BrandTeal.copy(alpha = 0.15f) else BgElevated),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (state.attached) Icons.Rounded.Usb else Icons.Rounded.UsbOff,
                        null,
                        Modifier.size(24.dp),
                        tint = if (state.attached) BrandTealBright else TextTertiary
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (state.attached) state.devices.firstOrNull()?.label ?: "USB 设备" else "未检测到设备",
                        color = TextPrimary,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        when (state.deviceType) {
                            DeviceType.FASTBOOT -> "Fastboot 模式 · 可刷写"
                            DeviceType.ADB -> "ADB 模式 · 需重启到Bootloader"
                            DeviceType.UNKNOWN -> if (state.attached) "未知设备 (非ADB/Fastboot接口)" else "用OTG线连接目标设备"
                        },
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                StatusPill(
                    state.attached,
                    when (state.deviceType) {
                        DeviceType.FASTBOOT -> "Fastboot"
                        DeviceType.ADB -> "ADB"
                        DeviceType.UNKNOWN -> "USB"
                    }
                )
            }
            if (!state.permissionGranted && state.attached) {
                Spacer(Modifier.height(14.dp))
                GradientButton("授予USB权限", Icons.Rounded.LockOpen) { vm.requestPermission() }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            QuickTile("读取信息", Icons.Rounded.Info, BrandBlue, Modifier.weight(1f)) { vm.loadDeviceInfo() }
            QuickTile("解锁BL", Icons.Rounded.LockOpen, AccentPurple, Modifier.weight(1f)) { vm.unlockBootloader() }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            QuickTile("重启到BL", Icons.Rounded.RestartAlt, BrandTeal, Modifier.weight(1f)) {
                vm.reboot(FlashManager.RebootTarget.BOOTLOADER)
            }
            QuickTile("重启系统", Icons.Rounded.PowerSettingsNew, SuccessGreen, Modifier.weight(1f)) {
                vm.reboot(FlashManager.RebootTarget.SYSTEM)
            }
        }
        GradientButton(
            "重启到 FastbootD",
            Icons.Rounded.FlashOn,
            enabled = state.attached && !state.busy
        ) { vm.rebootToFastbootd() }
        VisualFlashCard(vm, state)
        if (state.deviceInfo.isNotEmpty()) {
            PanelCard {
                Text("设备信息", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                state.deviceInfo.forEach { (key, value) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(key, Modifier.weight(1f), color = TextTertiary, style = MaterialTheme.typography.bodySmall)
                        Text(value, Modifier.weight(1.4f), color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        ProgressBar(state.progress, state.busy)
        LogPanel(state.logs) { vm.clearLogs() }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun QuickTile(
    label: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(BgSurface)
            .clickable(onClick = onClick)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, Modifier.size(20.dp), tint = tint)
        }
        Text(
            label,
            color = TextPrimary,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.labelMedium
        )
    }
}

@Composable
private fun VisualFlashCard(vm: DeviceViewModel, state: UiState) {
    var selectedPartition by remember { mutableStateOf("boot") }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var expanded by remember { mutableStateOf(false) }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        selectedUri = it
    }
    val inFastboot = state.deviceType == DeviceType.FASTBOOT
    PanelCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Speed, null, Modifier.size(22.dp), tint = BrandBlueBright)
            Spacer(Modifier.width(10.dp))
            Text(
                "可视化刷写",
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.weight(1f))
            val modeColor = when {
                !state.attached -> TextTertiary
                inFastboot -> SuccessGreen
                else -> LogAmber
            }
            val modeText = when {
                !state.attached -> "未连接"
                inFastboot -> "Fastboot"
                state.deviceType == DeviceType.ADB -> "ADB"
                else -> "未知"
            }
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(modeColor.copy(alpha = 0.15f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    modeText,
                    color = modeColor,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("目标分区", color = TextTertiary, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(6.dp))
        Box {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(BgElevated)
                    .clickable { expanded = true }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    selectedPartition,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.weight(1f))
                Icon(Icons.Rounded.ArrowDropDown, null, tint = TextTertiary)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                COMMON_PARTITIONS.forEach { partition ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                partition,
                                color = if (partition == selectedPartition) BrandBlueBright else TextPrimary
                            )
                        },
                        onClick = {
                            selectedPartition = partition
                            expanded = false
                        }
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("镜像文件", color = TextTertiary, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(BgElevated)
                .clickable { imagePicker.launch(arrayOf("*/*")) }
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Rounded.UploadFile,
                null,
                Modifier.size(20.dp),
                tint = if (selectedUri != null) SuccessGreen else TextTertiary
            )
            Spacer(Modifier.width(10.dp))
            Text(
                displayName(selectedUri, "点击选择 .img 镜像文件"),
                Modifier.weight(1f),
                color = if (selectedUri == null) TextPrimary else TextTertiary,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Spacer(Modifier.height(14.dp))
        if (state.busy || state.progress > 0f) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        Modifier.size(18.dp),
                        color = BrandTealBright,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "刷写中… ${(state.progress * 100).toInt()}%",
                        color = BrandTealBright,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { state.progress },
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)),
                    color = BrandTealBright,
                    trackColor = BgSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
            }
        }
        GradientButton(
            "开始刷写 $selectedPartition",
            Icons.Rounded.Bolt,
            enabled = selectedUri != null && state.attached && !state.busy
        ) {
            selectedUri?.let { vm.visualFlash(selectedPartition, it) }
        }
    }
}
