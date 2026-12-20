package com.momentum.app.feature.vault

import com.momentum.app.data.vault.WrongVaultPasswordException
import com.momentum.app.data.vault.VaultSyncSetupException
import com.momentum.app.data.vault.VaultSyncStatus
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.momentum.app.data.vault.VaultEntry
import com.momentum.app.data.vault.VaultKind
import com.momentum.app.data.vault.VaultRepository
import com.momentum.app.data.vault.VaultSession
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.crypto.Cipher
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Puts text on the clipboard marked as sensitive, and clears it after a minute. */
@javax.inject.Singleton
class SensitiveClipboard @Inject constructor(@ApplicationContext private val context: Context) {
    private val handler = Handler(Looper.getMainLooper())

    fun copy(label: String, text: String, clearAfterMs: Long? = 60_000L) {
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
        val clip = ClipData.newPlainText(label, text)
        clip.description.extras = PersistableBundle().apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            } else {
                putBoolean("android.content.extra.IS_SENSITIVE", true)
            }
        }
        clipboard.setPrimaryClip(clip)
        if (clearAfterMs != null) {
            handler.postDelayed({
                val current = clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
                if (current == text) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) clipboard.clearPrimaryClip()
                    else clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
                }
            }, clearAfterMs)
        }
    }
}

@HiltViewModel
class VaultListViewModel @Inject constructor(
    repository: VaultRepository,
    private val session: VaultSession,
) : ViewModel() {
    val isUnlocked: StateFlow<Boolean> = session.isUnlocked
    val entries: StateFlow<List<VaultEntry>?> = repository.observeEntries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val syncStatus: StateFlow<VaultSyncStatus?> = repository.observeSyncStatus()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun unlock() = session.unlock()
    fun lock() = session.lock()
}

data class VaultDetailState(
    val revealed: String? = null,
    val secondsLeft: Int = 0,
    val message: String? = null,
)

@HiltViewModel
class VaultDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: VaultRepository,
    session: VaultSession,
    private val clipboard: SensitiveClipboard,
) : ViewModel() {
    private val entryId: String = checkNotNull(savedStateHandle["entryId"])
    val isUnlocked: StateFlow<Boolean> = session.isUnlocked
    val entry: StateFlow<VaultEntry?> = repository.observeEntry(entryId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val mutableState = MutableStateFlow(VaultDetailState())
    val state: StateFlow<VaultDetailState> = mutableState.asStateFlow()
    private var hideJob: Job? = null

    /** Null when the key could not be prepared; the message explains why. */
    fun prepareReveal(): Cipher? = try {
        repository.decryptCipher()
    } catch (exception: Exception) {
        mutableState.update { it.copy(message = exception.message ?: "Could not show the password.") }
        null
    }

    fun onRevealed(cipher: Cipher) {
        val current = entry.value ?: return
        try {
            val password = repository.reveal(current, cipher)
            viewModelScope.launch { runCatching { repository.sealIfMissing(current.id, password) } }
            mutableState.update { it.copy(revealed = password, secondsLeft = REVEAL_SECONDS, message = null) }
            hideJob?.cancel()
            hideJob = viewModelScope.launch {
                for (left in REVEAL_SECONDS downTo 1) {
                    mutableState.update { it.copy(secondsLeft = left) }
                    delay(1_000)
                }
                hide()
            }
        } catch (exception: Exception) {
            mutableState.update { it.copy(message = exception.message) }
        }
    }

    fun onAuthError(message: String?) {
        if (message != null) mutableState.update { it.copy(message = message) }
    }

    fun hide() {
        hideJob?.cancel()
        mutableState.update { it.copy(revealed = null, secondsLeft = 0) }
    }

    fun copyUsername() {
        val current = entry.value ?: return
        clipboard.copy("Username", current.username, clearAfterMs = null)
        mutableState.update { it.copy(message = "Username copied") }
    }

    fun copyPassword() {
        val password = state.value.revealed ?: return
        clipboard.copy("Password", password)
        mutableState.update { it.copy(message = "Password copied. It clears from the clipboard in 1 minute.") }
    }

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            repository.delete(entryId)
            onDone()
        }
    }

    override fun onCleared() {
        mutableState.update { VaultDetailState() }
        super.onCleared()
    }

    private companion object {
        const val REVEAL_SECONDS = 30
    }
}

data class VaultEditorState(
    val label: String = "",
    val username: String = "",
    val password: String = "",
    val kind: VaultKind = VaultKind.APP,
    val error: String? = null,
    val isSaving: Boolean = false,
)

@HiltViewModel
class VaultEditorViewModel @Inject constructor(
    private val repository: VaultRepository,
    session: VaultSession,
) : ViewModel() {
    val isUnlocked: StateFlow<Boolean> = session.isUnlocked
    private val mutableState = MutableStateFlow(VaultEditorState())
    val state: StateFlow<VaultEditorState> = mutableState.asStateFlow()

    fun setLabel(value: String) = mutableState.update { it.copy(label = value, error = null) }
    fun setUsername(value: String) = mutableState.update { it.copy(username = value, error = null) }
    fun setPassword(value: String) = mutableState.update { it.copy(password = value, error = null) }
    fun setKind(value: VaultKind) = mutableState.update { it.copy(kind = value) }

    fun save(onSaved: () -> Unit) {
        val current = state.value
        val error = when {
            current.label.isBlank() -> "Enter the app or website name."
            current.password.isEmpty() -> "Enter the password."
            else -> null
        }
        if (error != null) {
            mutableState.update { it.copy(error = error) }
            return
        }
        mutableState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            runCatching {
                repository.save(
                    label = current.label,
                    source = current.label,
                    kind = current.kind,
                    username = current.username,
                    password = current.password,
                    savedAutomatically = false,
                )
            }.onSuccess {
                mutableState.update { VaultEditorState() }
                onSaved()
            }.onFailure { failure ->
                mutableState.update { it.copy(isSaving = false, error = failure.message ?: "Could not save.") }
            }
        }
    }
}

enum class VaultSyncStep { CHECKING, SIGN_IN, CREATE, ENTER, WORKING, DONE }

data class VaultSyncSetupState(
    val step: VaultSyncStep = VaultSyncStep.CHECKING,
    val password: String = "",
    val confirm: String = "",
    val error: String? = null,
)

/** The "set a vault password to turn on sync" step. */
@HiltViewModel
class VaultSyncSetupViewModel @Inject constructor(
    private val repository: VaultRepository,
    private val session: VaultSession,
) : ViewModel() {
    val isUnlocked: StateFlow<Boolean> = session.isUnlocked
    private val mutableState = MutableStateFlow(VaultSyncSetupState())
    val state: StateFlow<VaultSyncSetupState> = mutableState.asStateFlow()

    init { check() }

    fun check() {
        mutableState.value = VaultSyncSetupState(step = VaultSyncStep.CHECKING)
        viewModelScope.launch {
            mutableState.value = try {
                VaultSyncSetupState(
                    step = if (repository.accountHasVaultPassword()) VaultSyncStep.ENTER else VaultSyncStep.CREATE,
                )
            } catch (exception: VaultSyncSetupException) {
                VaultSyncSetupState(step = VaultSyncStep.SIGN_IN, error = exception.message)
            } catch (exception: Exception) {
                VaultSyncSetupState(step = VaultSyncStep.SIGN_IN, error = "Couldn't reach Momentum. Check your connection and try again.")
            }
        }
    }

    fun setPassword(value: String) = mutableState.update { it.copy(password = value, error = null) }
    fun setConfirm(value: String) = mutableState.update { it.copy(confirm = value, error = null) }

    fun submit() {
        val current = mutableState.value
        val creating = current.step == VaultSyncStep.CREATE
        if (creating) {
            val problem = when {
                current.password.length < MIN_LENGTH -> "Use at least $MIN_LENGTH characters."
                current.password != current.confirm -> "The passwords don't match."
                else -> null
            }
            if (problem != null) {
                mutableState.update { it.copy(error = problem) }
                return
            }
        } else if (current.password.isEmpty()) {
            mutableState.update { it.copy(error = "Enter your vault password.") }
            return
        }
        mutableState.update { it.copy(step = VaultSyncStep.WORKING, error = null) }
        viewModelScope.launch {
            val chars = current.password.toCharArray()
            try {
                withContext(Dispatchers.Default) {
                    if (creating) repository.turnOnSyncWithNewPassword(chars) else repository.turnOnSyncWithExistingPassword(chars)
                }
                mutableState.value = VaultSyncSetupState(step = VaultSyncStep.DONE)
            } catch (exception: Exception) {
                val message = when (exception) {
                    is WrongVaultPasswordException -> "That vault password isn't right."
                    is VaultSyncSetupException -> exception.message
                    else -> "Couldn't turn on sync. Check your connection and try again."
                }
                mutableState.update {
                    it.copy(step = if (creating) VaultSyncStep.CREATE else VaultSyncStep.ENTER, error = message)
                }
            } finally {
                chars.fill(' ')
            }
        }
    }

    private companion object {
        const val MIN_LENGTH = 10
    }
}

