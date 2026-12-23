package com.a4vpn.app

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.a4vpn.app.ui.AppStrings
import com.a4vpn.app.ui.LogScreen
import com.a4vpn.app.ui.MainScreen
import com.a4vpn.app.ui.ServerSelectionScreen
import com.a4vpn.app.ui.SettingsScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: MainViewModel = viewModel()
            val darkTheme by vm.darkTheme.collectAsState()
            MaterialTheme(colorScheme = if (darkTheme) darkColorScheme() else lightColorScheme()) {
                val prepare = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                    if (it.resultCode == Activity.RESULT_OK) vm.toggle()
                }
                A4App(vm) {
                    if (vm.selected.value?.isVip == true && !vm.vipActive.value) {
                        vm.toggle()
                    } else {
                        vm.prepare()?.let { prepare.launch(it) } ?: vm.toggle()
                    }
                }
            }
        }
    }
}

private enum class AppPage { HOME, SERVERS, SETTINGS, LOGS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun A4App(vm: MainViewModel, onConnect: () -> Unit) {
    var page by remember { mutableStateOf(AppPage.HOME) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, vm) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.checkVipStatus(manual = true)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val darkTheme by vm.darkTheme.collectAsState()
    val language by vm.language.collectAsState()
    val vipActive by vm.vipActive.collectAsState()
    val vipExpiresAt by vm.vipExpiresAt.collectAsState()
    val vipChecking by vm.vipChecking.collectAsState()
    val vipStatusMessage by vm.vipStatusMessage.collectAsState()
    val vipCheckDetail by vm.vipCheckDetail.collectAsState()
    val t: (String) -> String = { AppStrings.text(it, language) }
    val homeChrome = page == AppPage.HOME

    Scaffold(
        containerColor = if (homeChrome) Color(0xFF090617) else MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(when (page) {
                    AppPage.HOME -> "A4 VPN"
                    AppPage.SERVERS -> t("servers")
                    AppPage.SETTINGS -> t("settings")
                    AppPage.LOGS -> t("logs")
                }) },
                actions = {
                    if (page != AppPage.LOGS) {
                        IconButton(onClick = { page = AppPage.LOGS }) {
                            Icon(Icons.Default.BugReport, contentDescription = t("logs"))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = if (homeChrome) Color(0xFF090617) else MaterialTheme.colorScheme.surface,
                    titleContentColor = if (homeChrome) Color(0xFFF2EEFF) else MaterialTheme.colorScheme.onSurface,
                    actionIconContentColor = if (homeChrome) Color(0xFFBDB5DA) else MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        },
        bottomBar = {
            if (page != AppPage.LOGS) {
                NavigationBar(containerColor = Color(0xFF181330), contentColor = Color(0xFFA78BFA), tonalElevation = 0.dp) {
                    NavigationBarItem(
                        selected = page == AppPage.HOME,
                        onClick = { page = AppPage.HOME },
                        icon = { NavigationIcon(Icons.Default.Home, page == AppPage.HOME) },
                        label = { Text(t("home")) },
                        colors = homeNavigationColors(),
                    )
                    NavigationBarItem(
                        selected = page == AppPage.SERVERS,
                        onClick = { page = AppPage.SERVERS },
                        icon = { NavigationIcon(Icons.Default.Public, page == AppPage.SERVERS) },
                        label = { Text(t("servers")) },
                        colors = homeNavigationColors(),
                    )
                    NavigationBarItem(
                        selected = page == AppPage.SETTINGS,
                        onClick = { page = AppPage.SETTINGS },
                        icon = { NavigationIcon(Icons.Default.Settings, page == AppPage.SETTINGS) },
                        label = { Text(t("settings")) },
                        colors = homeNavigationColors(),
                    )
                }
            }
        },
    ) { padding ->
        when (page) {
            AppPage.HOME -> MainScreen(vm, Modifier.padding(padding), onConnect)
            AppPage.SERVERS -> ServerSelectionScreen(vm, Modifier.padding(padding))
            AppPage.SETTINGS -> SettingsScreen(
                darkTheme = darkTheme,
                onThemeChanged = vm::setDarkTheme,
                language = language,
                onLanguageChanged = vm::setLanguage,
                vipActive = vipActive,
                vipExpiresAt = vipExpiresAt,
                vipChecking = vipChecking,
                vipStatusMessage = vipStatusMessage,
                vipCheckDetail = vipCheckDetail,
                onCheckVip = { vm.checkVipStatus() },
                modifier = Modifier.padding(padding),
            )
            AppPage.LOGS -> LogScreen(vm.logs, language) { page = AppPage.HOME }
        }
    }
}

@Composable
private fun NavigationIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, selected: Boolean) {
    Box(Modifier.width(28.dp).height(32.dp)) {
        if (selected) {
            Box(
                Modifier.align(Alignment.TopCenter).width(28.dp).height(6.dp)
                    .background(Color(0x44A78BFA), RoundedCornerShape(50)),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.width(20.dp).height(2.dp).background(Color(0xFFA78BFA), RoundedCornerShape(50)))
            }
        }
        Icon(icon, contentDescription = null, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun homeNavigationColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = Color(0xFFA78BFA),
    selectedTextColor = Color(0xFFA78BFA),
    unselectedIconColor = Color(0xFF817A9A),
    unselectedTextColor = Color(0xFF817A9A),
    indicatorColor = Color.Transparent,
)
