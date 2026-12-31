package com.lineflash.pro.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lineflash.pro.flash.LogEntry
import com.lineflash.pro.ui.theme.AccentPurple
import com.lineflash.pro.ui.theme.BgElevated
import com.lineflash.pro.ui.theme.BgSurface
import com.lineflash.pro.ui.theme.BgSurfaceVariant
import com.lineflash.pro.ui.theme.BrandBlue
import com.lineflash.pro.ui.theme.BrandBlueBright
import com.lineflash.pro.ui.theme.BrandTeal
import com.lineflash.pro.ui.theme.BrandTealBright
import com.lineflash.pro.ui.theme.LogAmber
import com.lineflash.pro.ui.theme.LogBg
import com.lineflash.pro.ui.theme.LogGreen
import com.lineflash.pro.ui.theme.LogRed
import com.lineflash.pro.ui.theme.SuccessGreen
import com.lineflash.pro.ui.theme.TextPrimary
import com.lineflash.pro.ui.theme.TextSecondary
import com.lineflash.pro.ui.theme.TextTertiary

@Composable
fun StatusPill(connected: Boolean, label: String, modifier: Modifier = Modifier) {
    val dot = if (connected) SuccessGreen else TextTertiary
    val text = if (connected) "已连接" else "未连接"
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(BgElevated)
            .border(1.dp, BgSurfaceVariant, RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
        Text(
            "$label · $text",
            color = TextSecondary,
            style = MaterialTheme.typography.labelMedium
        )
    }
}

@Composable
fun HeroHeader(
    title: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(BrandBlue, AccentPurple, BrandTeal)))
            .padding(20.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, Modifier.size(26.dp), tint = Color.White)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = Color.White, style = MaterialTheme.typography.headlineMedium)
                Text(
                    subtitle,
                    color = Color.White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            trailing?.invoke()
        }
    }
}

@Composable
fun PanelCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(BgSurface)
            .border(1.dp, BgSurfaceVariant, RoundedCornerShape(20.dp))
            .padding(16.dp),
        content = content
    )
}

@Composable
fun GradientButton(
    text: String,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = BrandBlue,
            contentColor = Color.White
        ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp)
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun GhostButton(
    text: String,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
        border = BorderStroke(1.dp, BgSurfaceVariant),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text)
    }
}

@Composable
fun SelectChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (selected) BrandBlue.copy(alpha = 0.18f) else BgElevated
    val border = if (selected) BrandBlueBright else BgSurfaceVariant
    val foreground = if (selected) BrandBlueBright else TextSecondary
    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(
            label,
            color = foreground,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.labelMedium
        )
    }
}

@Composable
fun LogPanel(
    logs: List<LogEntry>,
    modifier: Modifier = Modifier,
    onClear: () -> Unit = {}
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(LogBg)
            .border(1.dp, BgSurfaceVariant, RoundedCornerShape(18.dp))
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Terminal, null, Modifier.size(16.dp), tint = LogGreen)
            Spacer(Modifier.width(8.dp))
            Text(
                "执行日志",
                color = LogGreen,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onClear, modifier = Modifier.size(28.dp)) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = "清空",
                    modifier = Modifier.size(16.dp),
                    tint = TextTertiary
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = BgSurfaceVariant)
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 320.dp)
                .verticalScroll(rememberScrollState())
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (logs.isEmpty()) {
                Text(
                    "等待操作…",
                    color = TextTertiary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            logs.forEach { entry ->
                val color = when (entry.level) {
                    LogEntry.Level.SUCCESS -> LogGreen
                    LogEntry.Level.ERROR -> LogRed
                    LogEntry.Level.WARN -> LogAmber
                    LogEntry.Level.COMMAND -> BrandBlueBright
                    LogEntry.Level.INFO -> Color(0xFFB0BEC5)
                }
                Text(
                    entry.text,
                    color = color,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 16.sp
                )
            }
        }
    }
}

@Composable
fun ProgressBar(progress: Float, visible: Boolean) {
    AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) {
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("传输进度", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                Text(
                    "${(progress * 100).toInt()}%",
                    color = BrandBlueBright,
                    style = MaterialTheme.typography.labelSmall
                )
            }
            Spacer(Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)),
                color = BrandTealBright,
                trackColor = BgSurfaceVariant
            )
        }
    }
}
