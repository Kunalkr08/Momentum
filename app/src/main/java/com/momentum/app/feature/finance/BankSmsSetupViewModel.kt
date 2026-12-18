package com.momentum.app.feature.finance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.momentum.app.data.sms.SmsImportScheduler
import com.momentum.app.domain.repository.BankSmsRepository
import com.momentum.app.domain.repository.BankSmsSettings
import com.momentum.app.domain.repository.DetectedBank
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BankSmsSetupState(
    val settings: BankSmsSettings = BankSmsSettings(),
    val hasPermission: Boolean = false,
    val banks: List<DetectedBank> = emptyList(),
    val isScanning: Boolean = false,
) {
    val isConnected: Boolean get() = settings.trackingEnabled && hasPermission
}

@HiltViewModel
class BankSmsSetupViewModel @Inject constructor(
    private val repository: BankSmsRepository,
    private val importScheduler: SmsImportScheduler,
) : ViewModel() {
    private val hasPermission = MutableStateFlow(repository.hasSmsPermission())
    private val banks = MutableStateFlow<List<DetectedBank>>(emptyList())
    private val scanning = MutableStateFlow(false)

    val state: StateFlow<BankSmsSetupState> = combine(
        repository.observeSettings(),
        hasPermission,
        banks,
        scanning,
    ) { settings, permission, banks, scanning ->
        BankSmsSetupState(settings, permission, banks, scanning)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BankSmsSetupState(hasPermission = hasPermission.value))

    init {
        viewModelScope.launch { repository.markSetupSeen() }
        scanBanks()
    }

    /** Call when the screen comes back, e.g. after the system permission dialog or Settings. */
    fun refreshPermission() {
        val granted = repository.hasSmsPermission()
        if (granted != hasPermission.value) {
            hasPermission.value = granted
            scanBanks()
        }
    }

    fun onPermissionResult(granted: Boolean) {
        hasPermission.value = granted
        if (!granted) return
        viewModelScope.launch {
            repository.setTrackingEnabled(true)
            importScheduler.importNow()
        }
        scanBanks()
    }

    fun setBankEnabled(code: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.setBankEnabled(code, enabled)
            // A newly ticked bank brings in its last 90 days; already-imported payments are skipped.
            if (enabled && state.value.isConnected) importScheduler.importNow()
        }
    }

    fun importAgain() {
        importScheduler.importNow()
    }

    fun stopTracking() {
        viewModelScope.launch { repository.setTrackingEnabled(false) }
    }

    fun resumeTracking() {
        viewModelScope.launch {
            repository.setTrackingEnabled(true)
            importScheduler.importNow()
        }
    }

    private fun scanBanks() {
        if (!repository.hasSmsPermission()) return
        viewModelScope.launch {
            scanning.value = true
            banks.value = try {
                repository.detectBanks()
            } catch (exception: SecurityException) {
                emptyList()
            }
            scanning.value = false
        }
    }
}
