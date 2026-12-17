package com.jovi.assistant.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.jovi.assistant.data.local.JoviPreferences
import com.jovi.assistant.data.model.HealthSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

class HealthConnectManager(
    private val context: Context,
    private val preferences: JoviPreferences
) {
    val requiredPermissions: Set<String> = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class)
    )

    fun getSdkStatus(): Int = HealthConnectClient.getSdkStatus(context)
    fun isAvailable(): Boolean = getSdkStatus() == HealthConnectClient.SDK_AVAILABLE
    fun createRequestPermissionsContract() =
        PermissionController.createRequestPermissionResultContract()

    fun getHealthConnectInstallOrSettingsIntent(): Intent =
        if (getSdkStatus() == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED) {
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse("market://details?id=com.google.android.apps.healthdata")
            ).apply { setPackage("com.android.vending") }
        } else {
            Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)
        }

    suspend fun hasAllPermissions(): Boolean = withContext(Dispatchers.IO) {
        val client = getClientOrNull() ?: return@withContext false
        runCatching {
            client.permissionController.getGrantedPermissions().containsAll(requiredPermissions)
        }.getOrDefault(false)
    }

    suspend fun readTodaySummary(): HealthSummary = withContext(Dispatchers.IO) {
        val glasses = preferences.waterGlassesFlow.first()
        val available = isAvailable()
        if (!available) {
            return@withContext HealthSummary(
                waterGlasses = glasses,
                isHealthConnectAvailable = false
            )
        }

        val client = getClientOrNull()
            ?: return@withContext HealthSummary(
                waterGlasses = glasses,
                isHealthConnectAvailable = false
            )

        val granted = runCatching {
            client.permissionController.getGrantedPermissions()
        }.getOrDefault(emptySet())

        val stepsPermission = HealthPermission.getReadPermission(StepsRecord::class)
        val caloriesPermission =
            HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class)
        val hasStepsPermission = stepsPermission in granted
        val hasCaloriesPermission = caloriesPermission in granted

        if (!hasStepsPermission) {
            return@withContext HealthSummary(
                waterGlasses = glasses,
                isHealthConnectAvailable = true,
                hasPermission = false
            )
        }

        val zone = ZoneId.systemDefault()
        val start = LocalDate.now(zone).atStartOfDay(zone).toInstant()
        val end = java.time.Instant.now()
        val metrics = mutableSetOf(StepsRecord.COUNT_TOTAL)
        if (hasCaloriesPermission) {
            metrics += ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL
        }

        val aggregate = runCatching {
            client.aggregate(
                AggregateRequest(
                    metrics = metrics,
                    timeRangeFilter = TimeRangeFilter.between(start, end)
                )
            )
        }.getOrNull()

        val steps = aggregate?.get(StepsRecord.COUNT_TOTAL) ?: 0L
        val calories = if (hasCaloriesPermission) {
            aggregate?.get(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)?.inKilocalories ?: 0.0
        } else {
            0.0
        }

        HealthSummary(
            stepsToday = steps,
            stepGoal = 8000,
            activeCalories = calories,
            waterGlasses = glasses,
            waterGoal = 8,
            isHealthConnectAvailable = true,
            hasPermission = true
        )
    }

    private fun getClientOrNull(): HealthConnectClient? =
        if (isAvailable()) HealthConnectClient.getOrCreate(context) else null
}
