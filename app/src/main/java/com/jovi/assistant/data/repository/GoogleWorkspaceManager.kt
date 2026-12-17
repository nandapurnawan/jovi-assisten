package com.jovi.assistant.data.repository

import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.Scope
import com.google.api.client.googleapis.extensions.android.gms.auth.GoogleAccountCredential
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.gson.GsonFactory
import com.google.api.client.util.DateTime
import com.google.api.services.calendar.Calendar
import com.google.api.services.calendar.CalendarScopes
import com.google.api.services.tasks.Tasks
import com.google.api.services.tasks.TasksScopes
import com.google.api.services.tasks.model.Task
import com.jovi.assistant.data.local.JoviPreferences
import com.jovi.assistant.data.model.CalendarAgendaItem
import com.jovi.assistant.data.model.GoogleTaskItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class GoogleWorkspaceManager(
    private val context: Context,
    private val preferences: JoviPreferences
) {
    private val calendarScope = Scope(CalendarScopes.CALENDAR_EVENTS)
    private val tasksScope = Scope(TasksScopes.TASKS)

    private val signInOptions: GoogleSignInOptions by lazy {
        GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestScopes(calendarScope, tasksScope)
            .build()
    }

    private val signInClient: GoogleSignInClient by lazy {
        GoogleSignIn.getClient(context, signInOptions)
    }

    private val transport by lazy { NetHttpTransport() }
    private val jsonFactory by lazy { GsonFactory.getDefaultInstance() }

    fun getSignInIntent(): Intent = signInClient.signInIntent

    fun getSignedInAccount(): GoogleSignInAccount? =
        GoogleSignIn.getLastSignedInAccount(context)?.takeIf { account ->
            GoogleSignIn.hasPermissions(account, calendarScope, tasksScope)
        }

    suspend fun onSignInSuccess(account: GoogleSignInAccount) {
        preferences.saveGoogleAccount(account.email, account.displayName)
    }

    suspend fun signOut() {
        runCatching { signInClient.signOut().await() }
        preferences.saveGoogleAccount(null, null)
    }

    private fun credential(account: GoogleSignInAccount): GoogleAccountCredential =
        GoogleAccountCredential.usingOAuth2(
            context,
            listOf(CalendarScopes.CALENDAR_EVENTS, TasksScopes.TASKS)
        ).apply {
            selectedAccount = account.account
        }

    private fun calendar(account: GoogleSignInAccount): Calendar =
        Calendar.Builder(transport, jsonFactory, credential(account))
            .setApplicationName("Jovi Assisten")
            .build()

    private fun tasks(account: GoogleSignInAccount): Tasks =
        Tasks.Builder(transport, jsonFactory, credential(account))
            .setApplicationName("Jovi Assisten")
            .build()

    suspend fun fetchUpcomingEvents(maxResults: Int = 5): Result<List<CalendarAgendaItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val account = getSignedInAccount()
                    ?: error("Hubungkan akun Google dan berikan izin Calendar.")
                val now = DateTime(System.currentTimeMillis())
                val response = calendar(account).events()
                    .list("primary")
                    .setTimeMin(now)
                    .setMaxResults(maxResults.coerceIn(1, 50))
                    .setOrderBy("startTime")
                    .setSingleEvents(true)
                    .execute()
                val zone = ZoneId.systemDefault()
                val timeFormat =
                    DateTimeFormatter.ofPattern("EEE, dd MMM • HH:mm", Locale("id", "ID"))
                val dateFormat =
                    DateTimeFormatter.ofPattern("EEE, dd MMM • Seharian", Locale("id", "ID"))

                response.items.orEmpty().mapNotNull { event ->
                    val startValue = event.start?.dateTime?.value ?: event.start?.date?.value
                        ?: return@mapNotNull null
                    val endValue = event.end?.dateTime?.value ?: event.end?.date?.value
                        ?: startValue
                    val allDay = event.start?.dateTime == null
                    val start = Instant.ofEpochMilli(startValue).atZone(zone)
                    CalendarAgendaItem(
                        id = event.id ?: startValue.toString(),
                        title = event.summary?.takeIf { it.isNotBlank() } ?: "(Tanpa judul)",
                        startTimeMillis = startValue,
                        endTimeMillis = endValue,
                        formattedTime = start.format(if (allDay) dateFormat else timeFormat),
                        location = event.location,
                        isAllDay = allDay
                    )
                }
            }
        }

    suspend fun fetchTasks(maxResults: Int = 8): Result<List<GoogleTaskItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val account = getSignedInAccount()
                    ?: error("Hubungkan akun Google dan berikan izin Tasks.")
                tasks(account).tasks().list("@default")
                    .setMaxResults(maxResults.coerceIn(1, 100))
                    .setShowCompleted(false)
                    .execute()
                    .items.orEmpty()
                    .map { task ->
                        GoogleTaskItem(
                            id = task.id.orEmpty(),
                            title = task.title?.takeIf { it.isNotBlank() } ?: "Tugas tanpa judul",
                            dueDate = task.due?.take(10),
                            isCompleted = task.status == "completed"
                        )
                    }
            }
        }

    suspend fun addGoogleTask(
        title: String,
        dueDate: String? = null
    ): Result<GoogleTaskItem> = withContext(Dispatchers.IO) {
        runCatching {
            val account = getSignedInAccount()
                ?: error("Hubungkan akun Google dan berikan izin Tasks.")
            val task = Task().apply {
                this.title = title
                notes = "Ditambahkan dari Jovi Assisten"
                this.due = dueDate?.takeIf { it.isNotBlank() }
                    ?.let { "${it.take(10)}T00:00:00.000Z" }
            }
            val created = tasks(account).tasks().insert("@default", task).execute()
            GoogleTaskItem(
                id = created.id.orEmpty(),
                title = created.title ?: title,
                dueDate = created.due?.take(10),
                isCompleted = false
            )
        }
    }

    suspend fun completeTask(taskId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val account = getSignedInAccount()
                ?: error("Hubungkan akun Google dan berikan izin Tasks.")
            val service = tasks(account)
            val existing = service.tasks().get("@default", taskId).execute()
            existing.status = "completed"
            service.tasks().update("@default", taskId, existing).execute()
            Unit
        }
    }
}
