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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lineflash.pro.flash.FlashManager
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
import com.lineflash.pro.ui.theme.LogAmber
import com.lineflash.pro.ui.theme.SuccessGreen
import com.lineflash.pro.ui.theme.TextPrimary
import com.lineflash.pro.ui.theme.TextSecondary
import com.lineflash.pro.ui.theme.TextTertiary
import com.lineflash.pro.usb.DeviceType
import com.lineflash.pro.viewmodel.DeviceViewModel

private data class PartitionOption(val id: String, val name: String, val description: String)

private val PARTITIONS = listOf(
    PartitionOption("boot", "boot", "内核引导"),
    PartitionOption("init_boot", "init_boot", "GKI 通用内核"),
    PartitionOption("recovery", "recovery", "恢复模式"),
    PartitionOption("vendor_boot", "vendor_boot", "厂商引导"),
    PartitionOption("vbmeta", "vbmeta", "验证元数据"),
    PartitionOption("dtbo", "dtbo", "设备树覆盖")
)

@Composable
fun FastbootScreen(vm: DeviceViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val selectedImage by vm.selectedImage.collectAsStateWithLifecycle()
    val selectedPartition by vm.selectedPartition.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        vm.selectImage(it)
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
            "Fastboot 刷写",
            "boot · init_boot · recovery · vbmeta",
            Icons.Rounded.Memory,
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
                            "请将设备重启到 Bootloader 后再刷写",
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
            Text("选择分区", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                "init_boot 适用于 Android 13+ 设备；老机型请选 boot",
                color = TextTertiary,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PARTITIONS.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { option ->
                            PartitionCard(
                                option.name,
                                option.description,
                                selectedPartition == option.id,
                                Modifier.weight(1f)
                            ) { vm.selectPartition(option.id) }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        PanelCard {
            Text("镜像文件", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(BgElevated)
                    .border(1.dp, BgSurfaceVariant, RoundedCornerShape(14.dp))
                    .clickable { picker.launch(arrayOf("*/*")) }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.FileOpen, null, Modifier.size(22.dp), tint = BrandBlueBright)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        displayName(selectedImage, "点击选择 .img 镜像文件"),
                        color = if (selectedImage == null) TextPrimary else TextTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "支持 boot.img / init_boot.img 等",
                        color = TextTertiary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (selectedImage != null) {
                    Icon(Icons.Rounded.CheckCircle, null, Modifier.size(20.dp), tint = SuccessGreen)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GradientButton(
                "刷入 $selectedPartition",
                Icons.Rounded.Download,
                enabled = inFastboot && selectedImage != null && !state.busy,
                modifier = Modifier.weight(1f)
            ) { vm.flashSelected() }
            GhostButton(
                "临时引导",
                Icons.Rounded.PlayArrow,
                enabled = inFastboot && selectedImage != null && !state.busy,
                modifier = Modifier.weight(1f)
            ) { vm.bootTemporary() }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton(
                "擦除 $selectedPartition",
                Icons.Rounded.DeleteOutline,
                enabled = inFastboot && !state.busy,
                modifier = Modifier.weight(1f)
            ) { vm.eraseCurrent() }
            GhostButton(
                "重启系统",
                Icons.Rounded.PowerSettingsNew,
                enabled = state.attached && !state.busy,
                modifier = Modifier.weight(1f)
            ) { vm.reboot(FlashManager.RebootTarget.SYSTEM) }
        }
        ProgressBar(state.progress, state.busy)
        LogPanel(state.logs) { vm.clearLogs() }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun PartitionCard(
    name: String,
    desc: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val borderColor = if (selected) BrandBlueBright else BgSurfaceVariant
    val background = if (selected) BrandBlue.copy(alpha = 0.12f) else BgElevated
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(background)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                name,
                color = if (selected) BrandBlueBright else TextPrimary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.weight(1f))
            RadioButton(
                selected = selected,
                onClick = onClick,
                colors = RadioButtonDefaults.colors(selectedColor = BrandBlueBright)
            )
        }
        Text(desc, color = TextTertiary, style = MaterialTheme.typography.bodySmall)
    }
}
