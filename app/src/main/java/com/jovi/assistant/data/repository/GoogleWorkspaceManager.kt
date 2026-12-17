package com.jovi.assistant.data.repository

import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.Scope
import com.google.api.services.calendar.CalendarScopes
import com.google.api.services.tasks.TasksScopes
import com.jovi.assistant.data.local.JoviPreferences
import com.jovi.assistant.data.model.CalendarAgendaItem
import com.jovi.assistant.data.model.GoogleTaskItem
import kotlinx.coroutines.tasks.await

/** Google account sign-in scaffold. Calendar/Tasks REST calls can be added after OAuth setup. */
class GoogleWorkspaceManager(
    private val context: Context,
    private val preferences: JoviPreferences
) {
    private val options by lazy {
        GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestScopes(Scope(CalendarScopes.CALENDAR), Scope(TasksScopes.TASKS))
            .build()
    }
    private val signInClient: GoogleSignInClient by lazy { GoogleSignIn.getClient(context, options) }

    fun getSignInIntent(): Intent = signInClient.signInIntent

    fun getSignedInAccount(): GoogleSignInAccount? =
        GoogleSignIn.getLastSignedInAccount(context)?.takeIf { account ->
            GoogleSignIn.hasPermissions(
                account,
                Scope(CalendarScopes.CALENDAR),
                Scope(TasksScopes.TASKS)
            )
        }

    suspend fun onSignInSuccess(account: GoogleSignInAccount) {
        preferences.saveGoogleAccount(account.email, account.displayName)
    }

    suspend fun signOut() {
        runCatching { signInClient.signOut().await() }
        preferences.saveGoogleAccount(null, null)
    }

    suspend fun fetchUpcomingEvents(maxResults: Int = 5): Result<List<CalendarAgendaItem>> =
        Result.failure(IllegalStateException("Google Calendar API belum diimplementasikan."))

    suspend fun fetchTasks(maxResults: Int = 8): Result<List<GoogleTaskItem>> =
        Result.failure(IllegalStateException("Google Tasks API belum diimplementasikan."))

    suspend fun completeTask(taskId: String): Result<Unit> =
        Result.failure(IllegalStateException("Google Tasks API belum diimplementasikan."))
}
