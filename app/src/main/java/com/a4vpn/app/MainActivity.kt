package com.a4vpn.app

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.a4vpn.app.ui.LogScreen
import com.a4vpn.app.ui.MainScreen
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
                    vm.prepare()?.let { prepare.launch(it) } ?: vm.toggle()
                }
            }
        }
    }
}

private enum class AppPage { HOME, SETTINGS, LOGS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun A4App(vm: MainViewModel, onConnect: () -> Unit) {
    var page by remember { mutableStateOf(AppPage.HOME) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (page == AppPage.SETTINGS) "ဆက်တင်များ" else "A4") },
                navigationIcon = {
                    if (page != AppPage.HOME) {
                        IconButton(onClick = { page = AppPage.HOME }) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "နောက်သို့")
                        }
                    }
                },
                actions = {
                    if (page == AppPage.HOME) {
                        IconButton(onClick = { page = AppPage.SETTINGS }) {
                            Icon(Icons.Default.Settings, contentDescription = "ဆက်တင်များ")
                        }
                        IconButton(onClick = { page = AppPage.LOGS }) {
                            Icon(Icons.Default.BugReport, contentDescription = "မှတ်တမ်း")
                        }
                    }
                },
            )
        },
    ) { padding ->
        when (page) {
            AppPage.HOME -> MainScreen(vm, Modifier.padding(padding), onConnect)
            AppPage.SETTINGS -> SettingsScreen(
                darkTheme = vm.darkTheme.collectAsState().value,
                onThemeChanged = vm::setDarkTheme,
                githubToken = vm.githubToken.collectAsState().value,
                onGithubTokenChanged = vm::setGithubToken,
                modifier = Modifier.padding(padding),
            )
            AppPage.LOGS -> LogScreen(vm.logs) { page = AppPage.HOME }
        }
    }
}
