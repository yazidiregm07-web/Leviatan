package app.leviatan.ui.stop

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.leviatan.LeviatanApp
import app.leviatan.data.LiveArrival
import app.leviatan.data.ScheduledDeparture
import app.leviatan.data.Stop
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StopUiState(
    val stop: Stop? = null,
    val live: List<LiveArrival> = emptyList(),
    /** Momento (ms) en que llegó el último directo correcto. */
    val liveAt: Long? = null,
    val liveError: String? = null,
    val scheduled: List<ScheduledDeparture> = emptyList(),
    val loading: Boolean = true,
)

class StopViewModel(private val stopId: String) : ViewModel() {

    private val app = LeviatanApp.instance
    private val repo = app.repo

    private val _state = MutableStateFlow(StopUiState(stop = repo.stop(stopId)))
    val state: StateFlow<StopUiState> = _state.asStateFlow()

    init {
        app.prefs.addRecent(stopId)
    }

    fun refresh() {
        val stop = repo.stop(stopId) ?: return
        _state.update { it.copy(stop = stop) }
        viewModelScope.launch {
            val sched = async { runCatching { repo.scheduled(stop) }.getOrDefault(emptyList()) }
            val live = runCatching { repo.liveArrivals(stop) }
            _state.update { s ->
                live.fold(
                    onSuccess = { s.copy(live = it, liveAt = System.currentTimeMillis(), liveError = null) },
                    onFailure = { s.copy(liveError = "Sin conexión con el directo") },
                ).copy(scheduled = sched.await(), loading = false)
            }
        }
    }
}
