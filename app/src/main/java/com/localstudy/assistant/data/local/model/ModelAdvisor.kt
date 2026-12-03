package com.localstudy.assistant.data.local.model

import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ModelAdvisor @Inject constructor(
    private val capabilitiesProvider: DeviceCapabilitiesProvider,
) {

    fun device(): DeviceCapabilities = capabilitiesProvider.read()

    fun assess(spec: ModelSpec): ModelAssessment =
        ModelPolicy.assess(spec, capabilitiesProvider.read())

    fun recommendedStt(): ModelSpec? =
        ModelPolicy.recommendedStt(capabilitiesProvider.read())

    fun recommendedLlm(): ModelSpec? =
        ModelPolicy.recommendedLlm(capabilitiesProvider.read())

    fun recommendedVoice(): ModelSpec? =
        ModelPolicy.recommendedVoice(capabilitiesProvider.read())

    fun recommendedVad(): ModelSpec? =
        ModelPolicy.recommendedVad(capabilitiesProvider.read())
}
