package com.jovi.assistant

import android.app.Application
import com.jovi.assistant.data.local.JoviPreferences
import com.jovi.assistant.data.repository.GeminiRepository
import com.jovi.assistant.data.repository.OpenAiRepository
import com.jovi.assistant.data.repository.GoogleWorkspaceManager
import com.jovi.assistant.data.repository.HealthConnectManager

class JoviApplication : Application() {

    lateinit var preferences: JoviPreferences
        private set

    lateinit var workspaceManager: GoogleWorkspaceManager
        private set

    lateinit var healthConnectManager: HealthConnectManager
        private set

    lateinit var geminiRepository: GeminiRepository
        private set

    lateinit var openAiRepository: OpenAiRepository
        private set

    override fun onCreate() {
        super.onCreate()
        preferences = JoviPreferences(this)
        workspaceManager = GoogleWorkspaceManager(this, preferences)
        healthConnectManager = HealthConnectManager(this, preferences)
        geminiRepository = GeminiRepository(this, workspaceManager)
        openAiRepository = OpenAiRepository()
    }
}