package app.leviatan.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDate

/** Marca de "mi ubicación" en un [Place] (se resuelve con el GPS al calcular la ruta). */
const val MY_LOCATION_LABEL = "Tu ubicación"

fun Place.isMyLocation() = label == MY_LOCATION_LABEL && subtitle == "gps"

fun myLocationPlace(lat: Double = 0.0, lon: Double = 0.0) = Place(MY_LOCATION_LABEL, lat, lon, "gps")

enum class TimeMode { NOW, DEPART, ARRIVE }

/** Lo que se está buscando en "¿A dónde vas?". */
data class TripRequest(
    val origin: Place = myLocationPlace(),
    val destination: Place? = null,
    val mode: TimeMode = TimeMode.NOW,
    /** null = hoy. */
    val date: LocalDate? = null,
    /** Minutos desde medianoche (para DEPART y ARRIVE). */
    val minutes: Int = 0,
)

/** Estado compartido del planificador entre Inicio, resultados y detalle. */
class TripState {
    private val _request = MutableStateFlow(TripRequest())
    val request: StateFlow<TripRequest> = _request.asStateFlow()

    fun update(block: (TripRequest) -> TripRequest) = _request.update(block)

    /** Últimos resultados calculados (para abrir el detalle). */
    @Volatile var results: List<Journey> = emptyList()
    /** Abrir la primera ruta al calcularlas (accesos directos «Llévame a…»). */
    @Volatile var autoOpenFirst = false
    @Volatile var resultsDate: LocalDate = TransitRepository.today()
    @Volatile var resultsOrigin: TripPoint? = null
    @Volatile var resultsDestination: TripPoint? = null
}
