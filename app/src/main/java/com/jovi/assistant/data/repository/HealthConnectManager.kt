package com.jovi.assistant.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.StepsRecord
import com.jovi.assistant.data.local.JoviPreferences
import com.jovi.assistant.data.model.HealthSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class HealthConnectManager(
    private val context: Context,
    private val preferences: JoviPreferences
) {
    val requiredPermissions: Set<String> = setOf(
        HealthPermission.getReadPermission(StepsRecord::class)
    )

    fun getSdkStatus(): Int = HealthConnectClient.getSdkStatus(context)
    fun isAvailable(): Boolean = getSdkStatus() == HealthConnectClient.SDK_AVAILABLE
    fun createRequestPermissionsContract() =
        PermissionController.createRequestPermissionResultContract()

    fun getHealthConnectInstallOrSettingsIntent(): Intent =
        if (getSdkStatus() == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED) {
            Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.apps.healthdata"))
        } else {
            Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)
        }

    suspend fun readTodaySummary(): HealthSummary = withContext(Dispatchers.IO) {
        val glasses = preferences.waterGlassesFlow.first()
        HealthSummary(
            waterGlasses = glasses,
            isHealthConnectAvailable = isAvailable(),
            hasPermission = false
        )
    }
}
