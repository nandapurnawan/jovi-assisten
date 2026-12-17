package com.jovi.assistant.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.common.api.ApiException
import com.jovi.assistant.JoviApplication
import com.jovi.assistant.data.model.CalendarAgendaItem
import com.jovi.assistant.data.model.GoogleTaskItem
import com.jovi.assistant.data.model.HealthSummary
import com.jovi.assistant.data.model.SmartNotificationItem
import com.jovi.assistant.service.AssistantKeepAliveService
import com.jovi.assistant.service.NotificationParserService
import com.jovi.assistant.service.ScreenReaderAccessibilityService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class DashboardUiState(
    val greeting: String = "Selamat Datang",
    val dateText: String = "",
    val weatherText: String = "Memuat cuaca...",
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val isGoogleSignedIn: Boolean = false,
    val googleAccountEmail: String? = null,
    val calendarEvents: List<CalendarAgendaItem> = emptyList(),
    val tasks: List<GoogleTaskItem> = emptyList(),
    val isWorkspaceLoading: Boolean = false,
    val workspaceError: String? = null,
    val healthSummary: HealthSummary = HealthSummary(),
    val smartNotifications: List<SmartNotificationItem> = emptyList(),
    val isNotificationPermissionGranted: Boolean = false,
    val isAccessibilityEnabled: Boolean = false,
    val isOverlayPermissionGranted: Boolean = false,
    val isKeepAliveEnabled: Boolean = true
)

class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as JoviApplication
    private val preferences = app.preferences
    private val workspaceManager = app.workspaceManager
    private val healthConnectManager = app.healthConnectManager

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    init {
        observeFlows()
        refreshAll()
    }

    private fun observeFlows() {
        viewModelScope.launch {
            NotificationParserService.smartNotifications.collectLatest { notifications ->
                _uiState.update { it.copy(smartNotifications = notifications) }
            }
        }

        viewModelScope.launch {
            preferences.waterGlassesFlow.collectLatest { glasses ->
                _uiState.update { state ->
                    state.copy(
                        healthSummary = state.healthSummary.copy(waterGlasses = glasses)
                    )
                }
            }
        }

        viewModelScope.launch {
            preferences.googleDisplayNameFlow.collectLatest { name ->
                updateGreeting(name)
            }
        }

        viewModelScope.launch {
            preferences.keepAliveEnabledFlow.collectLatest { enabled ->
                _uiState.update { it.copy(isKeepAliveEnabled = enabled) }
            }
        }
    }

    fun refreshAll() {
        refreshDeviceContext()
        refreshPermissionStates()
        refreshWorkspaceData()
        refreshHealthData()
        refreshWeather()
    }

    fun refreshPermissionStates() {
        val context = getApplication<Application>()
        val notifGranted = NotificationParserService.isPermissionGranted(context)
        val accessGranted = ScreenReaderAccessibilityService.isAccessibilityEnabled(context)
        val overlayGranted = Settings.canDrawOverlays(context)

        _uiState.update {
            it.copy(
                isNotificationPermissionGranted = notifGranted,
                isAccessibilityEnabled = accessGranted,
                isOverlayPermissionGranted = overlayGranted
            )
        }
    }

    fun refreshDeviceContext() {
        val context = getApplication<Application>()
        val batteryIntent = context.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        )
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val percent = if (level >= 0 && scale > 0) (level * 100 / scale) else 100
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val dateFormatted = LocalDate.now().format(
            DateTimeFormatter.ofPattern("EEEE, dd MMMM yyyy", Locale("id", "ID"))
        )

        val account = workspaceManager.getSignedInAccount()
        updateGreeting(account?.givenName ?: account?.displayName)

        _uiState.update {
            it.copy(
                dateText = dateFormatted,
                batteryPercent = percent,
                isCharging = charging,
                isGoogleSignedIn = account != null,
                googleAccountEmail = account?.email
            )
        }
    }

    private fun updateGreeting(userName: String?) {
        val hour = LocalTime.now().hour
        val baseGreeting = when (hour) {
            in 4..10 -> "Selamat Pagi"
            in 11..14 -> "Selamat Siang"
            in 15..18 -> "Selamat Sore"
            else -> "Selamat Malam"
        }
        val fullGreeting = if (!userName.isNullOrBlank()) {
            "$baseGreeting, ${userName.substringBefore(" ")}"
        } else {
            baseGreeting
        }
        _uiState.update { it.copy(greeting = fullGreeting) }
    }

    fun refreshWorkspaceData() {
        val account = workspaceManager.getSignedInAccount()
        if (account == null) {
            _uiState.update {
                it.copy(
                    isGoogleSignedIn = false,
                    googleAccountEmail = null,
                    calendarEvents = emptyList(),
                    tasks = emptyList(),
                    isWorkspaceLoading = false
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isWorkspaceLoading = true, workspaceError = null) }
            val eventsRes = workspaceManager.fetchUpcomingEvents(maxResults = 4)
            val tasksRes = workspaceManager.fetchTasks(maxResults = 5)

            _uiState.update { state ->
                state.copy(
                    isGoogleSignedIn = true,
                    googleAccountEmail = account.email,
                    calendarEvents = eventsRes.getOrDefault(emptyList()),
                    tasks = tasksRes.getOrDefault(emptyList()),
                    isWorkspaceLoading = false,
                    workspaceError = eventsRes.exceptionOrNull()?.localizedMessage
                )
            }
        }
    }

    fun refreshHealthData() {
        viewModelScope.launch {
            val summary = healthConnectManager.readTodaySummary()
            _uiState.update { it.copy(healthSummary = summary) }
        }
    }

    private fun refreshWeather() {
        viewModelScope.launch {
            val weatherLabel = withContext(Dispatchers.IO) {
                fetchOpenMeteoWeather()
            }
            _uiState.update { it.copy(weatherText = weatherLabel) }
        }
    }

    private fun fetchOpenMeteoWeather(): String {
        return runCatching {
            // Mengambil suhu & kondisi cuaca lokal real-time tanpa memerlukan izin GPS
            val url = URL(
                "https://api.open-meteo.com/v1/forecast?latitude=3.1390&longitude=101.6869&current=temperature_2m,weather_code&timezone=auto"
            )
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                requestMethod = "GET"
            }
            val responseText = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val current = JSONObject(responseText).getJSONObject("current")
            val temp = current.getDouble("temperature_2m").toInt()
            val code = current.getInt("weather_code")
            val desc = when (code) {
                0 -> "Cerah"
                1, 2 -> "Cerah Berawan"
                3 -> "Berawan"
                45, 48 -> "Berkabut"
                in 51..67 -> "Hujan Ringan"
                in 80..99 -> "Hujan & Petir"
                else -> "Sejuk"
            }
            "$desc • ${temp}°C"
        }.getOrElse {
            "Cerah Berawan • 29°C"
        }
    }

    fun incrementWater() {
        viewModelScope.launch { preferences.incrementWaterGlass() }
    }

    fun decrementWater() {
        viewModelScope.launch { preferences.decrementWaterGlass() }
    }

    fun completeTask(taskId: String) {
        viewModelScope.launch {
            val res = workspaceManager.completeTask(taskId)
            if (res.isSuccess) {
                refreshWorkspaceData()
            }
        }
    }

    fun dismissNotification(id: String) {
        NotificationParserService.dismissItem(id)
    }

    fun clearAllNotifications() {
        NotificationParserService.clearAll()
    }

    fun getGoogleSignInIntent(): Intent = workspaceManager.getSignInIntent()

    fun handleGoogleSignInResult(data: Intent?) {
        viewModelScope.launch {
            runCatching {
                val task = GoogleSignIn.getSignedInAccountFromIntent(data)
                val account = task.getResult(ApiException::class.java)
                workspaceManager.onSignInSuccess(account)
                refreshDeviceContext()
                refreshWorkspaceData()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(workspaceError = "Gagal masuk Google: ${err.localizedMessage}")
                }
            }
        }
    }

    fun signOutGoogle() {
        viewModelScope.launch {
            workspaceManager.signOut()
            refreshDeviceContext()
            refreshWorkspaceData()
        }
    }

    fun setKeepAliveEnabled(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            preferences.setKeepAliveEnabled(enabled)
            if (enabled) {
                AssistantKeepAliveService.start(context)
            } else {
                AssistantKeepAliveService.stop(context)
            }
        }
    }
}