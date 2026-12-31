package com.lineflash.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lineflash.pro.flash.FlashManager
import com.lineflash.pro.ui.components.GhostButton
import com.lineflash.pro.ui.components.GradientButton
import com.lineflash.pro.ui.components.HeroHeader
import com.lineflash.pro.ui.components.LogPanel
import com.lineflash.pro.ui.components.PanelCard
import com.lineflash.pro.ui.components.StatusPill
import com.lineflash.pro.ui.theme.BgElevated
import com.lineflash.pro.ui.theme.BgSurfaceVariant
import com.lineflash.pro.ui.theme.BrandBlueBright
import com.lineflash.pro.ui.theme.LogAmber
import com.lineflash.pro.ui.theme.LogBg
import com.lineflash.pro.ui.theme.LogGreen
import com.lineflash.pro.ui.theme.TextPrimary
import com.lineflash.pro.ui.theme.TextSecondary
import com.lineflash.pro.ui.theme.TextTertiary
import com.lineflash.pro.usb.DeviceType
import com.lineflash.pro.viewmodel.DeviceViewModel

@Composable
fun AdbScreen(vm: DeviceViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val shellOutput by vm.shellOutput.collectAsStateWithLifecycle()
    var cmd by remember { mutableStateOf("getprop ro.product.model") }
    val inAdb = state.deviceType == DeviceType.ADB

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        HeroHeader(
            "ADB Shell",
            "内置ADB · 免Root执行",
            Icons.Rounded.Terminal,
            trailing = { StatusPill(inAdb, "ADB") }
        )
        if (!inAdb) {
            PanelCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.WarningAmber, null, Modifier.size(22.dp), tint = LogAmber)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("当前非 ADB 模式", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "需在系统设置开启 USB 调试并授权",
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
        PanelCard {
            Text("命令输入", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = cmd,
                onValueChange = { cmd = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("输入 shell 命令…", color = TextTertiary) },
                trailingIcon = {
                    IconButton(
                        onClick = { if (!state.busy) vm.runAdbShell(cmd) },
                        enabled = inAdb && !state.busy
                    ) {
                        Icon(Icons.Rounded.Send, "执行", tint = BrandBlueBright)
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                shape = RoundedCornerShape(14.dp),
                colors = TextFieldDefaults.colors(
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedContainerColor = BgElevated,
                    unfocusedContainerColor = BgElevated,
                    cursorColor = BrandBlueBright,
                    focusedIndicatorColor = BrandBlueBright,
                    unfocusedIndicatorColor = BgSurfaceVariant
                )
            )
            Spacer(Modifier.height(10.dp))
            GradientButton(
                "执行",
                Icons.Rounded.PlayArrow,
                enabled = inAdb && !state.busy
            ) { vm.runAdbShell(cmd) }
            Spacer(Modifier.height(8.dp))
            Text("快捷命令", color = TextTertiary, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(6.dp))
            val quick = listOf(
                "getprop ro.product.model" to "机型",
                "getprop ro.build.version.release" to "安卓版本",
                "getprop ro.boot.slot_suffix" to "当前槽位",
                "uname -a" to "内核信息",
                "ls /dev/block/by-name/" to "分区列表"
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                quick.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (command, label) ->
                            AssistChip(
                                onClick = { cmd = command },
                                label = {
                                    Text(
                                        label,
                                        color = TextSecondary,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(50),
                                colors = AssistChipDefaults.assistChipColors(containerColor = BgElevated)
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton(
                "重启到BL",
                Icons.Rounded.RestartAlt,
                enabled = inAdb && !state.busy,
                modifier = Modifier.weight(1f)
            ) { vm.reboot(FlashManager.RebootTarget.BOOTLOADER) }
            GhostButton(
                "重启Fastbootd",
                Icons.Rounded.FastForward,
                enabled = inAdb && !state.busy,
                modifier = Modifier.weight(1f)
            ) { vm.reboot(FlashManager.RebootTarget.FASTBOOTD) }
        }
        PanelCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "输出",
                    color = TextPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                if (shellOutput.isNotBlank()) {
                    IconButton(onClick = { vm.clearShell() }, modifier = Modifier.size(28.dp)) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "清空",
                            modifier = Modifier.size(16.dp),
                            tint = TextTertiary
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 80.dp, max = 200.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(LogBg)
                    .padding(12.dp)
            ) {
                if (shellOutput.isBlank()) {
                    Text(
                        "等待命令输出…",
                        color = TextTertiary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                } else {
                    Text(
                        shellOutput,
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        color = LogGreen,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
        LogPanel(state.logs) { vm.clearLogs() }
        Spacer(Modifier.height(4.dp))
    }
}
