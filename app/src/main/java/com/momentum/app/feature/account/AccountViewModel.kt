package com.momentum.app.feature.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.momentum.app.domain.repository.AccountOperationException
import com.momentum.app.domain.repository.AccountRepository
import com.momentum.app.data.sync.SyncScheduler
import com.momentum.app.domain.repository.RemoteAccount
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AccountMode {
    SIGN_IN,
    REGISTER,
}

data class AccountUiState(
    val mode: AccountMode = AccountMode.SIGN_IN,
    val email: String = "",
    val displayName: String = "",
    val password: String = "",
    val account: RemoteAccount? = null,
    val isLoading: Boolean = true,
    val error: String? = null,
    val notice: String? = null,
)

@HiltViewModel
class AccountViewModel @Inject constructor(
    private val repository: AccountRepository,
    private val syncScheduler: SyncScheduler,
) : ViewModel() {
    private val mutableState = MutableStateFlow(AccountUiState())
    val state: StateFlow<AccountUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.currentAccount.collect { account ->
                mutableState.update { it.copy(account = account) }
            }
        }
        viewModelScope.launch {
            try {
                repository.restoreSession()
                if (repository.currentAccount.value != null) syncScheduler.enqueueNow()
            } catch (exception: AccountOperationException) {
                mutableState.update { it.copy(error = exception.message) }
            } finally {
                mutableState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun setMode(mode: AccountMode) {
        mutableState.update { it.copy(mode = mode, error = null, notice = null) }
    }

    fun updateEmail(value: String) {
        mutableState.update { it.copy(email = value, error = null) }
    }

    fun updateDisplayName(value: String) {
        mutableState.update { it.copy(displayName = value, error = null) }
    }

    fun updatePassword(value: String) {
        mutableState.update { it.copy(password = value, error = null) }
    }

    fun authenticate() {
        val form = mutableState.value
        if (form.email.isBlank() || !form.email.contains('@')) {
            mutableState.update { it.copy(error = "Enter a valid email address.") }
            return
        }
        if (form.password.isBlank()) {
            mutableState.update { it.copy(error = "Enter your password.") }
            return
        }
        if (form.mode == AccountMode.REGISTER && form.password.length < 10) {
            mutableState.update { it.copy(error = "Password must be at least 10 characters.") }
            return
        }
        if (form.mode == AccountMode.REGISTER && form.displayName.isBlank()) {
            mutableState.update { it.copy(error = "Enter a display name.") }
            return
        }

        mutableState.update { it.copy(isLoading = true, error = null, notice = null) }
        viewModelScope.launch {
            try {
                if (form.mode == AccountMode.REGISTER) {
                    repository.register(form.email, form.password, form.displayName)
                } else {
                    repository.signIn(form.email, form.password)
                }
                syncScheduler.enqueueNow()
                mutableState.update { it.copy(password = "", isLoading = false) }
            } catch (exception: AccountOperationException) {
                mutableState.update { it.copy(error = exception.message, isLoading = false) }
            }
        }
    }

    fun signOut() {
        mutableState.update { it.copy(isLoading = true, error = null, notice = null) }
        viewModelScope.launch {
            try {
                val warning = repository.signOut()
                mutableState.update { it.copy(isLoading = false, notice = warning) }
            } catch (exception: AccountOperationException) {
                mutableState.update { it.copy(isLoading = false, error = exception.message) }
            }
        }
    }
}
