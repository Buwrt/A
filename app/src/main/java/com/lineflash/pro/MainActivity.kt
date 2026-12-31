package com.lineflash.pro

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lineflash.pro.ui.screens.AboutScreen
import com.lineflash.pro.ui.screens.AdbScreen
import com.lineflash.pro.ui.screens.FastbootScreen
import com.lineflash.pro.ui.screens.HomeScreen
import com.lineflash.pro.ui.screens.LineFlashScreen
import com.lineflash.pro.ui.theme.BgDeep
import com.lineflash.pro.ui.theme.BgSurface
import com.lineflash.pro.ui.theme.BrandBlue
import com.lineflash.pro.ui.theme.BrandBlueBright
import com.lineflash.pro.ui.theme.LineFlashTheme
import com.lineflash.pro.ui.theme.TextPrimary
import com.lineflash.pro.ui.theme.TextTertiary
import com.lineflash.pro.viewmodel.DeviceViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(BgDeep.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(BgDeep.toArgb())
        )
        setContent {
            LineFlashTheme {
                LineFlashApp()
            }
        }
    }
}

private enum class Tab(val label: String, val icon: ImageVector) {
    HOME("首页", Icons.Rounded.Home),
    LINEFLASH("线刷", Icons.Rounded.DownloadForOffline),
    FASTBOOT("Fastboot", Icons.Rounded.Memory),
    ADB("ADB", Icons.Rounded.Terminal),
    ABOUT("关于", Icons.Rounded.Info)
}

@Composable
private fun LineFlashApp(vm: DeviceViewModel = viewModel()) {
    var tab by remember { mutableStateOf(Tab.HOME) }
    Scaffold(
        containerColor = BgDeep,
        bottomBar = { BottomBar(tab) { tab = it } }
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .background(BgDeep)
                .padding(padding)
        ) {
            when (tab) {
                Tab.HOME -> HomeScreen(vm)
                Tab.LINEFLASH -> LineFlashScreen(vm)
                Tab.FASTBOOT -> FastbootScreen(vm)
                Tab.ADB -> AdbScreen(vm)
                Tab.ABOUT -> AboutScreen()
            }
        }
    }
}

@Composable
private fun BottomBar(selected: Tab, onSelect: (Tab) -> Unit) {
    NavigationBar(
        containerColor = BgSurface,
        contentColor = TextPrimary,
        tonalElevation = 0.dp
    ) {
        Tab.entries.forEach { tab ->
            NavigationBarItem(
                selected = selected == tab,
                onClick = { onSelect(tab) },
                icon = {
                    Icon(
                        tab.icon,
                        contentDescription = tab.label,
                        modifier = Modifier.size(22.dp)
                    )
                },
                label = {
                    Text(tab.label, style = MaterialTheme.typography.labelSmall)
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = BrandBlueBright,
                    selectedTextColor = BrandBlueBright,
                    indicatorColor = BrandBlue.copy(alpha = 0.15f),
                    unselectedIconColor = TextTertiary,
                    unselectedTextColor = TextTertiary
                )
            )
        }
    }
}
