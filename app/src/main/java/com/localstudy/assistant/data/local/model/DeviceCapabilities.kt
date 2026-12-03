package com.localstudy.assistant.data.local.model

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class DeviceCapabilities(
    val deviceName: String,
    val totalRamGb: Double,
    val availableRamGb: Double,
    val availableStorageBytes: Long,
    val cpuCores: Int,
    val supportedAbis: List<String>,
    val androidSdk: Int,
    val isLowRamDevice: Boolean,
)

@Singleton
class DeviceCapabilitiesProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    fun read(): DeviceCapabilities {
        val activityManager = context.getSystemService(ActivityManager::class.java)
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memoryInfo)

        val storageDir = context.getExternalFilesDir(null) ?: context.filesDir
        val availableStorage = runCatching {
            StatFs(storageDir.path).availableBytes
        }.getOrElse { Long.MAX_VALUE }

        val manufacturer = Build.MANUFACTURER.trim()
        val model = Build.MODEL.trim()
        val deviceName = listOf(manufacturer, model)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { "este dispositivo" }

        return DeviceCapabilities(
            deviceName = deviceName,
            totalRamGb = memoryInfo.totalMem.toDouble() / BYTES_PER_GB,
            availableRamGb = memoryInfo.availMem.toDouble() / BYTES_PER_GB,
            availableStorageBytes = availableStorage,
            cpuCores = Runtime.getRuntime().availableProcessors(),
            supportedAbis = Build.SUPPORTED_ABIS.toList(),
            androidSdk = Build.VERSION.SDK_INT,
            isLowRamDevice = activityManager?.isLowRamDevice == true,
        )
    }

    private companion object {
        const val BYTES_PER_GB = 1_000_000_000.0
    }
}
