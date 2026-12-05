package com.momentum.app.domain.usecase

import com.momentum.app.domain.model.ActivityCapabilities
import com.momentum.app.domain.model.HealthConnectAvailability
import com.momentum.app.domain.repository.ActivityPermissionChecker
import com.momentum.app.domain.repository.HealthConnectStepsSource
import com.momentum.app.domain.repository.StepCounterSource
import javax.inject.Inject

class ReadActivityCapabilities @Inject constructor(
    private val healthConnect: HealthConnectStepsSource,
    private val stepCounter: StepCounterSource,
    private val permissionChecker: ActivityPermissionChecker,
) {
    suspend operator fun invoke(): ActivityCapabilities {
        val availability = healthConnect.availability()
        val providerAvailable = availability == HealthConnectAvailability.AVAILABLE
        val canReadSteps = providerAvailable && healthConnect.hasReadPermission()
        val backgroundReadAvailable = providerAvailable && healthConnect.supportsBackgroundRead()
        val canReadInBackground = backgroundReadAvailable &&
            healthConnect.hasBackgroundReadPermission()

        return ActivityCapabilities(
            healthConnectAvailability = availability,
            canReadHealthConnectSteps = canReadSteps,
            canReadHealthConnectInBackground = canReadInBackground,
            healthConnectBackgroundReadAvailable = backgroundReadAvailable,
            hasStepCounterSensor = stepCounter.isAvailable,
            hasActivityRecognitionPermission = permissionChecker.hasActivityRecognitionPermission(),
        )
    }
}
