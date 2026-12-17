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
    val localModelReady: Boolean,
    val localDetail: String
)

/** Runtime checks for AI providers; device support is checked through ML Kit/AICore. */
object AiCapabilityChecker {
    suspend fun inspect(context: Context): AiCapability = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val online = runCatching {
            val manager = appContext.getSystemService(ConnectivityManager::class.java)
            val network = manager?.activeNetwork
            val caps = network?.let(manager::getNetworkCapabilities)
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
                    FeatureStatus.DOWNLOADABLE -> "Didukung; model perlu diunduh dahulu."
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
        val modelFile = modelDir.listFiles()?.firstOrNull {
            it.isFile && it.extension.equals("litertlm", ignoreCase = true)
        }
        val memoryGb = memoryInfo.totalMem / (1024.0 * 1024 * 1024)
        val localHardwarePlausible = arm64 && memoryGb >= 4.0 && freeBytes >= 1L * 1024 * 1024 * 1024
        val localReady = localHardwarePlausible && modelFile != null
        val localDetail = when {
            !arm64 -> "Perangkat bukan ARM64; runtime model lokal belum didukung."
            memoryGb < 4.0 -> "RAM perangkat di bawah rekomendasi 4 GB."
            freeBytes < 1L * 1024 * 1024 * 1024 -> "Penyimpanan internal tersisa kurang dari 1 GB."
            modelFile == null -> "Perangkat cukup untuk dicoba, tetapi model .litertlm belum dipasang."
            else -> "Model ditemukan; runtime LiteRT-LM perlu diintegrasikan sebelum inferensi."
        }

        AiCapability(
            cloudReady = cloudReady,
            cloudDetail = cloudDetail,
            nanoStatus = nanoStatusAndDetail.first,
            nanoDetail = nanoStatusAndDetail.second,
            localModelReady = localReady,
            localDetail = localDetail
        )
    }
}
