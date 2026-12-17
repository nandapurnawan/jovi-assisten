package com.jovi.assistant.data.model

import java.util.UUID

data class CalendarAgendaItem(
    val id: String,
    val title: String,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val formattedTime: String,
    val location: String? = null,
    val isAllDay: Boolean = false
)

data class GoogleTaskItem(
    val id: String,
    val title: String,
    val dueDate: String? = null,
    val isCompleted: Boolean = false
)

enum class NotificationCategory(val label: String) {
    OTP("Kode OTP"),
    TRAVEL("Perjalanan"),
    DELIVERY("Pengiriman"),
    BILL("Tagihan"),
    REMINDER("Pengingat"),
    MESSAGE("Pesan Penting")
}

data class SmartNotificationItem(
    val id: String,
    val packageName: String,
    val appName: String,
    val category: NotificationCategory,
    val title: String,
    val summary: String,
    val otpCode: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

data class HealthSummary(
    val stepsToday: Long = 0L,
    val stepGoal: Int = 8000,
    val activeCalories: Double = 0.0,
    val waterGlasses: Int = 0,
    val waterGoal: Int = 8,
    val isHealthConnectAvailable: Boolean = false,
    val hasPermission: Boolean = false
)

enum class MessageRole { USER, ASSISTANT, SYSTEM_ACTION }

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: MessageRole,
    val text: String,
    val actionBadges: List<String> = emptyList(),
    val timestamp: Long = System.currentTimeMillis()
)

data class ToolExecutionResult(
    val toolName: String,
    val displayLabel: String,
    val success: Boolean,
    val detail: String
)
