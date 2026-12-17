package com.novaai.app.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.novaai.app.core.AnswerStyle
import com.novaai.app.core.HabitLogic
import com.novaai.app.core.JoviMateDesign
import com.novaai.app.core.NotifSummary
import com.novaai.app.core.NotificationFilter
import com.novaai.app.core.Providers
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** API key dienkripsi AES-GCM dengan kunci di Android Keystore; tidak pernah di source/log. */
class SecretStore(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("nova_secrets", Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return gen.generateKey()
    }

    fun put(name: String, value: String) {
        if (value.isBlank()) { remove(name); return }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = cipher.iv
        val enc = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString("$name.iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            .putString("$name.data", Base64.encodeToString(enc, Base64.NO_WRAP))
            .apply()
    }

    fun get(name: String): String? {
        val ivB64 = prefs.getString("$name.iv", null) ?: return null
        val dataB64 = prefs.getString("$name.data", null) ?: return null
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(ivB64, Base64.NO_WRAP)))
            String(cipher.doFinal(Base64.decode(dataB64, Base64.NO_WRAP)), Charsets.UTF_8)
        } catch (e: Exception) { null }
    }

    fun has(name: String): Boolean = prefs.contains("$name.data")
    fun remove(name: String) { prefs.edit().remove("$name.iv").remove("$name.data").apply() }
    fun clearAll() { prefs.edit().clear().apply() }

    companion object { private const val ALIAS = "nova_ai_secret_kunci" }
}

data class ProviderSettings(
    val providerId: String = "gemini",
    val baseUrl: String = Providers.preset("gemini").baseUrl,
    val model: String = Providers.preset("gemini").defaultModel,
)

class AppPrefs(context: Context) {
    private val p: SharedPreferences = context.getSharedPreferences("nova_prefs", Context.MODE_PRIVATE)

    var userName: String
        get() = p.getString("user_name", "") ?: ""
        set(v) = p.edit().putString("user_name", v).apply()

    var systemPrompt: String
        get() = p.getString("system_prompt", DEFAULT_SYSTEM_PROMPT) ?: DEFAULT_SYSTEM_PROMPT
        set(v) = p.edit().putString("system_prompt", v).apply()

    var darkMode: Boolean?
        // v8: gelap AMOLED bawaan. null hanya bila pengguna memilih "Ikut HP".
        get() = JoviMateDesign.darkModePref(
            p.contains("dark_mode"), p.getBoolean("dark_mode", false),
            p.getBoolean("dark_mode_follow", false))
        set(v) {
            if (v == null) p.edit().remove("dark_mode").putBoolean("dark_mode_follow", true).apply()
            else p.edit().putBoolean("dark_mode", v).remove("dark_mode_follow").apply()
        }

    var ttsEnabled: Boolean
        get() = p.getBoolean("tts_enabled", false)
        set(v) = p.edit().putBoolean("tts_enabled", v).apply()

    var streamEnabled: Boolean
        get() = p.getBoolean("stream_enabled", true)
        set(v) = p.edit().putBoolean("stream_enabled", v).apply()

    fun provider(): ProviderSettings = ProviderSettings(
        providerId = p.getString("provider_id", "gemini") ?: "gemini",
        baseUrl = p.getString("provider_base_url", Providers.preset("gemini").baseUrl) ?: "",
        model = p.getString("provider_model", Providers.preset("gemini").defaultModel) ?: "",
    )

    fun saveProvider(s: ProviderSettings) {
        p.edit()
            .putString("provider_id", s.providerId)
            .putString("provider_base_url", s.baseUrl)
            .putString("provider_model", s.model)
            .apply()
    }

    var language: String
        get() = p.getString("language", "id") ?: "id"
        set(v) = p.edit().putString("language", v).apply()

    var memoryEnabled: Boolean
        get() = p.getBoolean("memory_enabled", true)
        set(v) = p.edit().putBoolean("memory_enabled", v).apply()

    var ttsRate: Float
        get() = p.getFloat("tts_rate", 1.0f)
        set(v) = p.edit().putFloat("tts_rate", v).apply()

    var weatherCity: String
        get() = p.getString("weather_city", "") ?: ""
        set(v) = p.edit().putString("weather_city", v).apply()

    var dailyReportEnabled: Boolean
        get() = p.getBoolean("daily_report", false)
        set(v) = p.edit().putBoolean("daily_report", v).apply()

    var dailyReportHour: Int
        get() = p.getInt("daily_report_hour", 7)
        set(v) = p.edit().putInt("daily_report_hour", v).apply()

    fun skillEnabled(skillId: String): Boolean = p.getBoolean("skill_$skillId", true)
    fun setSkillEnabled(skillId: String, enabled: Boolean) = p.edit().putBoolean("skill_$skillId", enabled).apply()

    fun toolEnabled(toolId: String): Boolean = p.getBoolean("tool_$toolId", true)
    fun setToolEnabled(toolId: String, enabled: Boolean) = p.edit().putBoolean("tool_$toolId", enabled).apply()

    // ---- v7 kemampuan: sakelar nyata yang menggerbangi fitur terkait ----
    fun capabilityEnabled(capabilityId: String): Boolean = when (capabilityId) {
        "ingatan" -> memoryEnabled
        "bacakan_jawaban" -> ttsEnabled
        "tombol_tepi" -> edgeEnabled
        else -> p.getBoolean("capability_$capabilityId", true)
    }

    fun setCapabilityEnabled(capabilityId: String, enabled: Boolean) {
        p.edit().putBoolean("capability_$capabilityId", enabled).apply()
        // Sinkronkan ke sakelar lama supaya perilaku lama ikut mati/nyala.
        when (capabilityId) {
            "ingatan" -> memoryEnabled = enabled
            "bacakan_jawaban" -> ttsEnabled = enabled
            "tombol_tepi" -> edgeEnabled = enabled
            "catatan" -> setToolEnabled("buat_catatan", enabled)
            "pengingat" -> {
                setToolEnabled("buat_pengingat", enabled)
                setToolEnabled("tambah_jadwal", enabled)
                setToolEnabled("tambah_tugas", enabled)
            }
            "cari_data" -> { setToolEnabled("cari_data", enabled); setSkillEnabled("ai_search", enabled) }
            "buka_aplikasi" -> setToolEnabled("buka_aplikasi", enabled)
            "kontrol_perangkat" -> setToolEnabled("kontrol_perangkat", enabled)
            "pindai_gambar" -> {
                setSkillEnabled("snap_note", enabled); setSkillEnabled("penglihatan gambar_qr", enabled)
                setSkillEnabled("translate_image", enabled)
            }
            "perekam" -> setSkillEnabled("ai_recorder", enabled)
            "dokumen" -> setSkillEnabled("doc_intel", enabled)
            "suara" -> setSkillEnabled("suara_assistant", enabled)
        }
    }

    // Automation endpoints (Belum diatur sampai diisi + diuji user)
    fun automationField(key: String): String = p.getString("auto_$key", "") ?: ""
    fun setAutomationField(key: String, value: String) = p.edit().putString("auto_$key", value).apply()

    // ---- v4 kebiasaan (lokal) ----
    fun waterMlToday(): Int =
        if (p.getString("water_day", "") == HabitLogic.dayKey()) p.getInt("water_ml", 0) else 0
    fun addWater(ml: Int): Int {
        val total = HabitLogic.addWater(waterMlToday(), ml)
        p.edit().putString("water_day", HabitLogic.dayKey()).putInt("water_ml", total).apply()
        return total
    }
    fun resetWater() { p.edit().putString("water_day", HabitLogic.dayKey()).putInt("water_ml", 0).apply() }

    fun stepsManualToday(): Int =
        if (p.getString("steps_day", "") == HabitLogic.dayKey()) p.getInt("steps_manual", 0) else 0
    fun setStepsManual(v: Int) {
        p.edit().putString("steps_day", HabitLogic.dayKey()).putInt("steps_manual", v.coerceIn(0, 200000)).apply()
    }
    /** Baseline sensor langkah per hari; -1 bila belum ada hari ini. */
    fun stepBaseline(): Long =
        if (p.getString("step_base_day", "") == HabitLogic.dayKey()) p.getLong("step_base", -1L) else -1L
    fun setStepBaseline(v: Long) {
        p.edit().putString("step_base_day", HabitLogic.dayKey()).putLong("step_base", v).apply()
    }

    // ---- v4 ringkasan notifikasi (hanya bila user mengaktifkan listener) ----
    fun notifSummaries(): List<NotifSummary> {
        val raw = p.getString("notif_summaries", "") ?: ""
        val items = raw.lineSequence().mapNotNull { NotifSummary.deserialize(it) }.toList()
        return NotificationFilter.prune(items, System.currentTimeMillis())
    }
    fun addNotifSummary(item: NotifSummary) {
        val merged = NotificationFilter.prune(listOf(item) + notifSummaries(), System.currentTimeMillis())
        p.edit().putString("notif_summaries", merged.joinToString("\n") { it.serialize() }).apply()
    }
    fun clearNotifSummaries() { p.edit().remove("notif_summaries").apply() }

    // ---- v6 gaya jawaban (SANTAI / FORMAL / SINGKAT) ----
    var answerStyle: String
        get() = AnswerStyle.fromName(p.getString("answer_style", AnswerStyle.SANTAI.name)).name
        set(v) = p.edit().putString("answer_style", AnswerStyle.fromName(v).name).apply()

    // ---- v6 tombol tepi layar ----
    var edgeEnabled: Boolean
        get() = p.getBoolean("edge_enabled", false)
        set(v) = p.edit().putBoolean("edge_enabled", v).apply()

    /** "kiri" atau "kanan". */
    var edgeSide: String
        get() = if (p.getString("edge_side", "kanan") == "kiri") "kiri" else "kanan"
        set(v) = p.edit().putString("edge_side", if (v.trim().lowercase() == "kiri") "kiri" else "kanan").apply()

    /** Posisi vertikal tombol tepi, 0.0 (atas) .. 1.0 (bawah). */
    var edgeY: Float
        get() = p.getFloat("edge_y_ratio", 0.5f).coerceIn(0f, 1f)
        set(v) = p.edit().putFloat("edge_y_ratio", v.coerceIn(0f, 1f)).apply()

    // ---- v6 webhook n8n (hanya alamatnya; bukan tempat menyimpan kunci rahasia) ----
    var webhookUrl: String
        get() = p.getString("webhook_url", "") ?: ""
        set(v) = p.edit().putString("webhook_url", v.trim()).apply()

    // ---- v6 teks layar terakhir (hasil "Baca Layar Ini") ----
    var lastScreenText: String
        get() = p.getString("last_screen_text", "") ?: ""
        set(v) = p.edit().putString("last_screen_text", v).apply()

    var lastScreenAtMillis: Long
        get() = p.getLong("last_screen_at", 0L)
        set(v) = p.edit().putLong("last_screen_at", v).apply()

    fun saveLastScreenText(text: String, atMillis: Long = System.currentTimeMillis()) {
        p.edit()
            .putString("last_screen_text", text)
            .putLong("last_screen_at", atMillis)
            .apply()
    }

    fun clearLastScreenText() {
        p.edit().remove("last_screen_text").remove("last_screen_at").apply()
    }

    fun clearAll() { p.edit().clear().apply() }

    companion object {
        const val DEFAULT_SYSTEM_PROMPT =
            "Kamu adalah Jovi Mate, asisten pribadi berbahasa Indonesia yang sopan, santai, dan singkat. " +
            "Jangan menjanjikan uang, harga, janji bertemu, atau deadline atas nama pengguna. " +
            "Jangan membagikan data pribadi pengguna. Bila permintaan butuh keputusan pengguna, sarankan pengguna memutuskan sendiri."
    }
}
