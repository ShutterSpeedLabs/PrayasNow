package app.shutterspeedlabs.prayasnow.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import app.shutterspeedlabs.prayasnow.notify.Notifications
import app.shutterspeedlabs.prayasnow.repository.ReminderRepository
import app.shutterspeedlabs.prayasnow.repository.ReminderSettings

data class RemindersUiState(
    val loading: Boolean = true,
    val permissionGranted: Boolean = false,
    /**
     * True once the student has refused the runtime prompt. Distinct from
     * [permissionGranted] being false on a fresh install: before anyone has been asked,
     * the screen shows the invitation, not a dead end. After a refusal it shows where to
     * change their mind.
     */
    val permissionDenied: Boolean = false,
    val dailyEnabled: Boolean = false,
    val streakEnabled: Boolean = true,
    val resumeEnabled: Boolean = true,
    val hour: Int = 19
)

/**
 * Reminder settings.
 *
 * Toggles are written through the repository, which is the same object the reminder worker
 * reads, so a change here takes effect on the next nudge without any other wiring.
 */
@HiltViewModel
class RemindersViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: ReminderRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(RemindersUiState())
    val uiState: StateFlow<RemindersUiState> = _uiState.asStateFlow()

    init {
        _uiState.update { it.copy(permissionGranted = Notifications.canPost(context)) }
        viewModelScope.launch {
            repository.settings.collect { settings ->
                _uiState.update { current -> current.with(settings) }
            }
        }
    }

    /**
     * Re-checks the runtime permission. The student can revoke it from system settings, and
     * this screen can outlive that change, so the toggles are re-evaluated on resume.
     *
     * Revoking in system settings counts as a denial for messaging purposes: the student has
     * said no, and pretending otherwise would show the invitation again.
     */
    fun refreshPermission() {
        val granted = Notifications.canPost(context)
        _uiState.update {
            it.copy(
                permissionGranted = granted,
                // Never clear a denial the student made in this session just because the
                // check ran again; only a grant clears it.
                permissionDenied = if (granted) false else it.permissionDenied
            )
        }
    }

    fun onPermissionResult(granted: Boolean) {
        _uiState.update {
            it.copy(permissionGranted = granted, permissionDenied = !granted)
        }
    }

    fun setDaily(enabled: Boolean) = persist { repository.setDaily(enabled) }

    fun setStreak(enabled: Boolean) = persist { repository.setStreak(enabled) }

    fun setResume(enabled: Boolean) = persist { repository.setResume(enabled) }

    fun setHour(hour: Int) = persist { repository.setHour(hour) }

    /** A toggle is meaningless without the permission, so writes are refused until it is granted. */
    private fun persist(block: suspend () -> Unit) {
        if (!_uiState.value.permissionGranted) return
        viewModelScope.launch { block() }
    }
}

private fun RemindersUiState.with(settings: ReminderSettings) = copy(
    loading = false,
    dailyEnabled = settings.dailyEnabled,
    streakEnabled = settings.streakEnabled,
    resumeEnabled = settings.resumeEnabled,
    hour = settings.hour
)