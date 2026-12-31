package com.lineflash.pro.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lineflash.pro.flash.FlashManager
import com.lineflash.pro.flash.PartitionImage
import com.lineflash.pro.ui.components.GhostButton
import com.lineflash.pro.ui.components.GradientButton
import com.lineflash.pro.ui.components.HeroHeader
import com.lineflash.pro.ui.components.LogPanel
import com.lineflash.pro.ui.components.PanelCard
import com.lineflash.pro.ui.components.ProgressBar
import com.lineflash.pro.ui.components.StatusPill
import com.lineflash.pro.ui.theme.BgElevated
import com.lineflash.pro.ui.theme.BgSurfaceVariant
import com.lineflash.pro.ui.theme.BrandBlue
import com.lineflash.pro.ui.theme.BrandBlueBright
import com.lineflash.pro.ui.theme.BrandTealBright
import com.lineflash.pro.ui.theme.LogAmber
import com.lineflash.pro.ui.theme.SuccessGreen
import com.lineflash.pro.ui.theme.TextPrimary
import com.lineflash.pro.ui.theme.TextSecondary
import com.lineflash.pro.ui.theme.TextTertiary
import com.lineflash.pro.usb.DeviceType
import com.lineflash.pro.viewmodel.DeviceViewModel
import java.util.Locale

private val DATA_PARTITIONS = setOf(
    "userdata", "userdata_a", "userdata_b",
    "cache", "cache_a", "cache_b",
    "metadata", "metadata_a", "metadata_b"
)

@Composable
fun LineFlashScreen(vm: DeviceViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.scanPackage(uri)
    }
    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.scanZipPackage(uri)
    }
    val inFastboot = state.deviceType == DeviceType.FASTBOOT

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        HeroHeader(
            "线刷全量包",
            "一键刷写完整固件 · 所有分区",
            Icons.Rounded.DownloadForOffline,
            trailing = { StatusPill(inFastboot, "Fastboot") }
        )
        if (!inFastboot) {
            PanelCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.WarningAmber, null, Modifier.size(22.dp), tint = LogAmber)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("当前非 Fastboot 模式", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "线刷需先进入 Bootloader 模式",
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                GradientButton(
                    "重启到 Bootloader",
                    Icons.Rounded.RestartAlt,
                    enabled = state.attached
                ) { vm.reboot(FlashManager.RebootTarget.BOOTLOADER) }
            }
        }
        PanelCard {
            Text("选择固件包", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                "选择 ZIP 线刷包（自动解压）或已解压的文件夹",
                color = TextTertiary,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(12.dp))
            if (state.packageImages.isEmpty()) {
                if (state.busy && state.progress > 0f && state.progress < 1f) {
                    Column(
                        Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(40.dp),
                            color = BrandBlueBright,
                            strokeWidth = 3.dp
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "正在解压 ZIP 固件包… ${(state.progress * 100).toInt()}%",
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { state.progress },
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)),
                            color = BrandBlueBright,
                            trackColor = BgSurfaceVariant
                        )
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PackageChoice(
                            "选择 ZIP 固件包",
                            "自动解压 .img",
                            Icons.Rounded.FolderZip,
                            BrandBlueBright,
                            Modifier.weight(1f)
                        ) {
                            zipPicker.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                        }
                        PackageChoice(
                            "选择已解压文件夹",
                            "扫描 .img 文件",
                            Icons.Rounded.FolderOpen,
                            BrandTealBright,
                            Modifier.weight(1f)
                        ) { folderPicker.launch(null) }
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Folder, null, Modifier.size(20.dp), tint = SuccessGreen)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "已扫描到 ${state.packageImages.size} 个分区镜像",
                        color = SuccessGreen,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { vm.clearPackage() }) {
                        Text(
                            "重新选择",
                            color = BrandBlueBright,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                state.packageImages.forEachIndexed { index, img ->
                    val isCurrent = state.busy && state.currentPartitionIndex == index + 1
                    val isDone = state.busy && state.currentPartitionIndex > index + 1
                    PartitionRow(img, index + 1, isCurrent, isDone)
                    if (index < state.packageImages.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 2.dp),
                            thickness = 1.dp,
                            color = BgSurfaceVariant
                        )
                    }
                }
            }
        }
        if (state.busy && state.totalPartitions > 0) {
            PanelCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = BrandTealBright,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "正在刷写：${state.currentPartition}",
                            color = TextPrimary,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            "进度 ${state.currentPartitionIndex} / ${state.totalPartitions}",
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Text(
                        "${(state.currentPartitionIndex / state.totalPartitions.toFloat() * 100).toInt()}%",
                        color = BrandBlueBright,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { state.currentPartitionIndex / state.totalPartitions.toFloat() },
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)),
                    color = BrandTealBright,
                    trackColor = BgSurfaceVariant
                )
            }
        }
        if (state.packageImages.isNotEmpty()) {
            val dataPartitions = remember(state.packageImages) {
                state.packageImages.filter { img ->
                    val base = img.partition.lowercase(Locale.ROOT).removeSuffix("_a").removeSuffix("_b")
                    base in DATA_PARTITIONS
                }
            }
            PanelCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (state.skipDataPartitions) Icons.Rounded.SkipNext else Icons.Rounded.Storage,
                        null,
                        Modifier.size(22.dp),
                        tint = if (state.skipDataPartitions) LogAmber else TextTertiary
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("跳过数据分区", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                        val desc = if (dataPartitions.isEmpty()) {
                            if (state.skipDataPartitions) {
                                "开启：将跳过 userdata/cache（如存在）"
                            } else {
                                "关闭：将刷写全部分区（含数据分区）"
                            }
                        } else {
                            val names = dataPartitions.joinToString(", ") { it.partition }
                            if (state.skipDataPartitions) {
                                "将跳过: $names（不清除用户数据）"
                            } else {
                                "将刷写: $names（会清除用户数据）"
                            }
                        }
                        Text(
                            desc,
                            color = if (state.skipDataPartitions) LogAmber else TextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = state.skipDataPartitions,
                        onCheckedChange = { vm.setSkipDataPartitions(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = BrandBlue,
                            checkedTrackColor = BrandBlue.copy(alpha = 0.4f)
                        )
                    )
                }
            }
            GradientButton(
                "一键线刷全量包",
                Icons.Rounded.Download,
                enabled = inFastboot && !state.busy
            ) { vm.flashFullPackage() }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton(
                    "重启到BL",
                    Icons.Rounded.RestartAlt,
                    enabled = state.attached && !state.busy,
                    modifier = Modifier.weight(1f)
                ) { vm.reboot(FlashManager.RebootTarget.BOOTLOADER) }
                GhostButton(
                    "重启系统",
                    Icons.Rounded.PowerSettingsNew,
                    enabled = state.attached && !state.busy,
                    modifier = Modifier.weight(1f)
                ) { vm.reboot(FlashManager.RebootTarget.SYSTEM) }
            }
        }
        ProgressBar(state.progress, state.busy)
        LogPanel(state.logs) { vm.clearLogs() }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun PackageChoice(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(BgElevated)
            .border(1.dp, BgSurfaceVariant, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, null, Modifier.size(32.dp), tint = tint)
        Spacer(Modifier.height(8.dp))
        Text(
            title,
            color = TextPrimary,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.bodyMedium
        )
        Text(subtitle, color = TextTertiary, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun PartitionRow(img: PartitionImage, index: Int, isCurrent: Boolean, isDone: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val iconTint = when {
            isDone -> SuccessGreen
            isCurrent -> BrandBlueBright
            else -> TextTertiary
        }
        val icon = when {
            isDone -> Icons.Rounded.CheckCircle
            isCurrent -> Icons.Rounded.Downloading
            else -> Icons.Rounded.Memory
        }
        Icon(icon, null, Modifier.size(18.dp), tint = iconTint)
        Spacer(Modifier.width(10.dp))
        Text(
            index.toString(),
            modifier = Modifier.width(24.dp),
            color = TextTertiary,
            style = MaterialTheme.typography.bodySmall
        )
        Column(Modifier.weight(1f)) {
            Text(
                img.partition,
                color = if (isCurrent) BrandBlueBright else TextPrimary,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                img.name,
                color = TextTertiary,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Text(
            formatSize(img.size),
            color = TextSecondary,
            style = MaterialTheme.typography.labelSmall
        )
        if (isCurrent) {
            Spacer(Modifier.width(6.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                color = BrandBlueBright,
                strokeWidth = 2.dp
            )
        }
    }
}
