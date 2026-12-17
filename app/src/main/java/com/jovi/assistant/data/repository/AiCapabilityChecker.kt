package com.jovi.assistant.data.repository

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.StatFs
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.jovi.assistant.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AiCapability(
    val cloudReady: Boolean,
    val cloudDetail: String,
    val nanoStatus: Int?,
    val nanoDetail: String,
    val localHardwareSuitable: Boolean,
    val localModelPresent: Boolean,
    val localDetail: String
)

object AiCapabilityChecker {
    suspend fun inspect(context: Context): AiCapability = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val online = runCatching {
            val manager = appContext.getSystemService(ConnectivityManager::class.java)
            val network = manager?.activeNetwork
            val caps = if (manager != null && network != null) {
                manager.getNetworkCapabilities(network)
            } else null
            caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }.getOrDefault(false)

        val keyConfigured = BuildConfig.GEMINI_API_KEY.isNotBlank()
        val cloudReady = keyConfigured && online
        val cloudDetail = when {
            !keyConfigured -> "API key Gemini belum dimasukkan."
            !online -> "Tidak ada internet tervalidasi."
            else -> "Kunci dan internet tersedia; kuota/API key belum diuji."
        }

        val nanoStatusAndDetail = runCatching {
            val model = Generation.getClient()
            try {
                val status = model.checkStatus()
                val detail = when (status) {
                    FeatureStatus.AVAILABLE -> "Gemini Nano siap digunakan offline."
                    FeatureStatus.DOWNLOADABLE -> "Didukung; model dapat diunduh melalui AICore."
                    FeatureStatus.DOWNLOADING -> "Model Gemini Nano sedang diunduh."
                    else -> "Gemini Nano tidak tersedia pada perangkat/konfigurasi ini."
                }
                status to detail
            } finally {
                model.close()
            }
        }.getOrElse { null to "Pemeriksaan AICore gagal: ${it.localizedMessage ?: "layanan tidak tersedia"}" }

        val activityManager = appContext.getSystemService(ActivityManager::class.java)
        val memoryInfo = ActivityManager.MemoryInfo().also { activityManager?.getMemoryInfo(it) }
        val arm64 = Build.SUPPORTED_ABIS.any { it == "arm64-v8a" }
        val freeBytes = StatFs(appContext.filesDir.absolutePath).availableBytes
        val modelDir = appContext.getDir("models", Context.MODE_PRIVATE)
        val modelFile = modelDir.listFiles()?.any {
            it.isFile && it.extension.equals("litertlm", ignoreCase = true)
        } == true
        val memoryGb = memoryInfo.totalMem / (1024.0 * 1024 * 1024)
        val enoughStorage = freeBytes >= 1L * 1024 * 1024 * 1024
        val localHardwareSuitable = arm64 && memoryGb >= 4.0 && enoughStorage
        val localDetail = when {
            !arm64 -> "CPU bukan ARM64; model lokal tidak dapat dijalankan oleh runtime yang direncanakan."
            memoryGb < 4.0 -> "RAM di bawah rekomendasi awal 4 GB."
            !enoughStorage -> "Penyimpanan internal tersisa kurang dari 1 GB."
            !modelFile -> "Perangkat memenuhi syarat awal, tetapi file model .litertlm belum dipasang."
            else -> "File model ditemukan. Runtime LiteRT-LM belum diaktifkan di aplikasi."
        }

        AiCapability(
            cloudReady = cloudReady,
            cloudDetail = cloudDetail,
            nanoStatus = nanoStatusAndDetail.first,
            nanoDetail = nanoStatusAndDetail.second,
            localHardwareSuitable = localHardwareSuitable,
            localModelPresent = modelFile,
            localDetail = localDetail
        )
    }
}
