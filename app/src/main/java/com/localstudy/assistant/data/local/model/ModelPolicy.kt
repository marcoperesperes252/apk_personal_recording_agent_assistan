package com.localstudy.assistant.data.local.model

import java.util.Locale

enum class ModelFit {
    RECOMMENDED,
    COMPATIBLE,
    NOT_RECOMMENDED,
    UNSUPPORTED,
}

data class ModelAssessment(
    val fit: ModelFit,
    val canDownload: Boolean,
    val reason: String? = null,
) {
    val isRecommended: Boolean get() = fit == ModelFit.RECOMMENDED
}

object ModelPolicy {

    private const val STORAGE_RESERVE_BYTES = 256L * 1024L * 1024L

    fun assess(spec: ModelSpec, device: DeviceCapabilities): ModelAssessment {
        if (device.totalRamGb < spec.minRamGb) {
            return ModelAssessment(
                fit = ModelFit.UNSUPPORTED,
                canDownload = false,
                reason = "Necesita al menos ${spec.minRamGb} GB de RAM; este dispositivo tiene " +
                    "${formatRam(device.totalRamGb)}.",
            )
        }

        val requiredStorage = spec.sizeBytes + STORAGE_RESERVE_BYTES
        if (device.availableStorageBytes < requiredStorage) {
            return ModelAssessment(
                fit = ModelFit.UNSUPPORTED,
                canDownload = false,
                reason = "Necesita ${formatBytes(requiredStorage)} libres; hay " +
                    "${formatBytes(device.availableStorageBytes)}.",
            )
        }

        if (spec.type == ModelType.LLM) {
            if (device.isLowRamDevice) {
                return ModelAssessment(
                    fit = ModelFit.NOT_RECOMMENDED,
                    canDownload = false,
                    reason = "Android ha marcado este equipo como de RAM baja. " +
                        "El resumen extractivo no necesita un LLM.",
                )
            }
            if (device.totalRamGb < spec.recommendedRamGb ||
                device.cpuCores < spec.recommendedCores
            ) {
                return ModelAssessment(
                    fit = ModelFit.NOT_RECOMMENDED,
                    canDownload = false,
                    reason = "Se recomiendan ${spec.recommendedRamGb} GB de RAM y " +
                        "${spec.recommendedCores} núcleos para un LLM; este dispositivo tiene " +
                        "${formatRam(device.totalRamGb)} y ${device.cpuCores} núcleos.",
                )
            }
        }

        if (device.totalRamGb >= spec.recommendedRamGb &&
            device.cpuCores >= spec.recommendedCores
        ) {
            return ModelAssessment(fit = ModelFit.RECOMMENDED, canDownload = true)
        }

        return ModelAssessment(
            fit = ModelFit.COMPATIBLE,
            canDownload = true,
            reason = "Funciona en este dispositivo, pero el modelo recomendado es más fluido.",
        )
    }

    fun recommendedStt(device: DeviceCapabilities): ModelSpec? =
        recommended(device, ModelType.STT, preferLargest = true)

    fun recommendedLlm(device: DeviceCapabilities): ModelSpec? =
        recommended(device, ModelType.LLM, preferLargest = false)

    fun recommendedVoice(device: DeviceCapabilities): ModelSpec? =
        recommended(device, ModelType.TTS_VOICE, preferLargest = true)

    fun recommendedVad(device: DeviceCapabilities): ModelSpec? =
        recommended(device, ModelType.VAD, preferLargest = true)

    private fun recommended(
        device: DeviceCapabilities,
        type: ModelType,
        preferLargest: Boolean,
    ): ModelSpec? {
        val candidates = ModelCatalog.entries.filter { spec ->
            spec.type == type && assess(spec, device).isRecommended
        }
        return if (preferLargest) {
            candidates.maxByOrNull { it.sizeBytes }
        } else {
            candidates.minByOrNull { it.sizeBytes }
        }
    }

    private fun formatRam(value: Double): String =
        String.format(Locale.getDefault(), "%.2f GB", value)

    private fun formatBytes(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024) {
            String.format(Locale.getDefault(), "%.2f GB", mb / 1024)
        } else {
            String.format(Locale.getDefault(), "%.0f MB", mb)
        }
    }
}
