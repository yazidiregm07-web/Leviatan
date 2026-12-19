package app.leviatan.ui.stop

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.leviatan.LeviatanApp
import app.leviatan.data.LiveArrival
import app.leviatan.data.ScheduledDeparture
import app.leviatan.data.Stop
import app.leviatan.data.TransitRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class StopUiState(
    val stop: Stop? = null,
    val live: List<LiveArrival> = emptyList(),
    /** Momento (ms) en que llegó el último directo correcto. */
    val liveAt: Long? = null,
    val liveError: String? = null,
    val scheduled: List<ScheduledDeparture> = emptyList(),
    val loading: Boolean = true,
    /** Horario completo. */
    val dates: List<LocalDate> = emptyList(),
    val day: LocalDate = TransitRepository.today(),
    val dayDepartures: List<ScheduledDeparture>? = null,
)

class StopViewModel(private val stopId: String) : ViewModel() {

    private val app = LeviatanApp.instance
    private val repo = app.repo

    private val _state = MutableStateFlow(
        repo.cachedLive(stopId).let { cached ->
            StopUiState(
                stop = repo.stop(stopId),
                live = cached?.arrivals.orEmpty(),
                liveAt = cached?.at,
                loading = cached == null,
            )
        },
    )
    val state: StateFlow<StopUiState> = _state.asStateFlow()

    init {
        runCatching { LeviatanApp.instance.prefs.history.stopViewed(stopId) }
        app.prefs.addRecent(stopId)
        viewModelScope.launch {
            val today = TransitRepository.today()
            val dates = repo.serviceDates().filter { !it.isBefore(today) }.ifEmpty { listOf(today) }
            _state.update { it.copy(dates = dates) }
            loadDay(today)
        }
    }

    fun selectDay(day: LocalDate) {
        _state.update { it.copy(day = day, dayDepartures = null) }
        viewModelScope.launch { loadDay(day) }
    }

    private suspend fun loadDay(day: LocalDate) {
        val stop = repo.stop(stopId) ?: return
        val list = runCatching { repo.stopDay(stop, day) }.getOrDefault(emptyList())
        _state.update { if (it.day == day) it.copy(dayDepartures = list) else it }
    }

    fun refresh() {
        val stop = repo.stop(stopId) ?: return
        _state.update { it.copy(stop = stop) }
        viewModelScope.launch {
            val sched = async { runCatching { repo.scheduled(stop) }.getOrDefault(emptyList()) }
            val live = runCatching { repo.liveArrivals(stop) }
            _state.update { s ->
                live.fold(
                    onSuccess = { list ->
                        // Si el Concello aún no ha recalculado (mismos minutos), la cuenta atrás sigue
                        // sin saltos; cuando cambian los minutos, se vuelve a sincronizar.
                        val same = s.liveAt != null && System.currentTimeMillis() - s.liveAt < 60_000 && s.live?.map { it.line to it.minutes } == list.map { it.line to it.minutes }
                        s.copy(live = list, liveAt = if (same) s.liveAt else System.currentTimeMillis(), liveError = null)
                    },
                    onFailure = { s.copy(liveError = "Sin conexión con el directo") },
                ).copy(scheduled = sched.await(), loading = false)
            }
        }
    }
}
