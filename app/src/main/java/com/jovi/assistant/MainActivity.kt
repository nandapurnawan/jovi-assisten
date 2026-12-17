package com.jovi.assistant

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.jovi.assistant.service.AssistantKeepAliveService
import com.jovi.assistant.ui.screens.AssistantOverlaySheet
import com.jovi.assistant.ui.screens.DashboardScreen
import com.jovi.assistant.ui.screens.SettingsPermissionScreen
import com.jovi.assistant.ui.screens.VisionScreen
import com.jovi.assistant.ui.theme.JoviTheme
import com.jovi.assistant.viewmodel.AssistantViewModel
import com.jovi.assistant.viewmodel.DashboardViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JoviTheme {
                val app = application as JoviApplication
                val nav = rememberNavController()
                val dashboardVm: DashboardViewModel = viewModel()
                val assistantVm: AssistantViewModel = viewModel()
                val dashboard by dashboardVm.uiState.collectAsStateWithLifecycle()
                val assistant by assistantVm.uiState.collectAsStateWithLifecycle()
                var showAssistant by remember { mutableStateOf(false) }

                val signIn = rememberLauncherForActivityResult(
                    ActivityResultContracts.StartActivityForResult()
                ) { dashboardVm.handleGoogleSignInResult(it.data) }
                val health = rememberLauncherForActivityResult(
                    app.healthConnectManager.createRequestPermissionsContract()
                ) { dashboardVm.refreshHealthData() }
                val mic = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { granted ->
                    if (granted) {
                        showAssistant = true
                        assistantVm.startVoiceListening()
                    }
                }

                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                    dashboardVm.refreshPermissionStates()
                    dashboardVm.refreshDeviceContext()
                }

                NavHost(navController = nav, startDestination = "home") {
                    composable("home") {
                        DashboardScreen(
                            uiState = dashboard,
                            onOpenAssistant = { voice ->
                                showAssistant = true
                                if (voice) {
                                    if (ContextCompat.checkSelfPermission(
                                            this@MainActivity, Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                    ) assistantVm.startVoiceListening()
                                    else mic.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            onOpenVision = { nav.navigate("vision") },
                            onOpenSettings = { nav.navigate("settings") },
                            onConnectGoogle = { signIn.launch(dashboardVm.getGoogleSignInIntent()) },
                            onRequestHealthConnect = {
                                if (application.healthConnectManager.isAvailable()) {
                                    health.launch(application.healthConnectManager.requiredPermissions)
                                } else {
                                    startActivity(application.healthConnectManager.getHealthConnectInstallOrSettingsIntent())
                                }
                            },
                            onRefresh = { dashboardVm.refreshAll() },
                            onIncrementWater = { dashboardVm.incrementWater() },
                            onDecrementWater = { dashboardVm.decrementWater() },
                            onCompleteTask = { dashboardVm.completeTask(it) },
                            onDismissNotification = { dashboardVm.dismissNotification(it) },
                            onQuickToolCommand = {
                                showAssistant = true
                                assistantVm.sendPrompt(it)
                            }
                        )
                    }
                    composable("vision") { VisionScreen(onBack = { nav.popBackStack() }) }
                    composable("settings") {
                        SettingsPermissionScreen(
                            uiState = dashboard,
                            onBack = { nav.popBackStack() },
                            onConnectGoogle = { signIn.launch(dashboardVm.getGoogleSignInIntent()) },
                            onSignOutGoogle = { dashboardVm.signOutGoogle() },
                            onToggleKeepAlive = { dashboardVm.setKeepAliveEnabled(this@MainActivity, it) }
                        )
                    }
                }

                if (showAssistant) {
                    Box(Modifier.fillMaxSize()) {
                        AssistantOverlaySheet(
                            uiState = assistant,
                            onInputChange = assistantVm::updateInputText,
                            onSendPrompt = { assistantVm.sendPrompt(it) },
                            onAnalyzeScreen = assistantVm::analyzeCurrentScreen,
                            onToggleVoice = {
                                if (assistant.isListening) assistantVm.stopVoiceListening()
                                else if (ContextCompat.checkSelfPermission(
                                        this@MainActivity, Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                ) assistantVm.startVoiceListening()
                                else mic.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            onDismiss = {
                                assistantVm.stopVoiceListening()
                                showAssistant = false
                            }
                        )
                    }
                }
            }
        }
    }
}
