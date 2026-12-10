package uy.cargauy.mobile.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import uy.cargauy.mobile.data.model.AssignedTrip
import uy.cargauy.mobile.data.model.SyncState
import uy.cargauy.mobile.data.model.SyncStatus
import uy.cargauy.mobile.data.model.TripEventRecord
import uy.cargauy.mobile.data.model.TripEventType
import uy.cargauy.mobile.data.model.TripStatus
import java.time.OffsetDateTime

/**
 * Contrato de repositorio que consumen las pantallas de Compose (ui/).
 * La implementación real (offline-first y sincronización) es [RoomTripRepository].
 */
interface TripRepository {
    val assignedTrip: Flow<AssignedTrip?>
    val pendingEvents: Flow<List<TripEventRecord>>
    val rejectedEvents: Flow<List<TripEventRecord>> get() = flowOf(emptyList())
    /** Eventos registrados en el viaje actual (para mostrar el detalle y las fotos adjuntas en M8a). */
    val tripEvents: Flow<List<TripEventRecord>> get() = pendingEvents
    val syncStatus: Flow<SyncStatus> get() = flowOf(SyncStatus.OK)

    /** Aviso de cambios del viaje en el servidor (M10), o null si no hay nada que avisar. */
    val tripNotice: Flow<TripNotice?> get() = flowOf(null)

    /** Oculta el aviso actual (el chofer ya lo leyó). */
    fun dismissTripNotice() = Unit

    /**
     * Valida y guarda el evento en el dispositivo. Nunca requiere conexión:
     * el envío al componente central lo hace la sincronización en segundo plano.
     * En incidentes con foto (M8a), guarda la ruta local de la imagen comprimida
     * y la deja marcada como pendiente de subir al servidor (M12).
     */
    suspend fun registerEvent(
        type: TripEventType,
        volume: Double? = null,
        description: String? = null,
        photoLocalPath: String? = null
    ): RegisterEventResult

    /** Descarga el viaje asignado del servidor y lo guarda localmente. Sin conexión, deja lo guardado. */
    suspend fun refreshAssignedTrip(): RefreshResult = RefreshResult.UPDATED

    /** Limpia el estado local de sesión al cerrar sesión (conservando eventos aún pendientes de envío). */
    suspend fun onLogout() = Unit
}

sealed interface RegisterEventResult {
    data class Registered(val event: TripEventRecord) : RegisterEventResult
    data class Invalid(val message: String) : RegisterEventResult
}

enum class RefreshResult {
    UPDATED,
    NO_TRIP,
    OFFLINE,
    NEEDS_LOGIN,
    FORBIDDEN,
    ERROR
}

/**
 * Implementación en memoria (sin persistencia) para previews de Compose y pruebas de pantallas.
 */
object InMemoryTripRepository : TripRepository {

    private fun defaultDemoTrip() = AssignedTrip(
        tripId = 101L,
        guideId = 5001L,
        origin = "Puerto de Montevideo",
        destination = "Planta Durazno - Ruta 5 Km 183",
        clientIndustry = "Forestal / Celulosa",
        cargoVolume = 28.5,
        guideAt = "2026-10-18 08:30",
        licensePlate = "ATP 1234",
        vehicleModel = "Scania R450",
        status = TripStatus.ASSIGNED,
        loadCapacity = 30.0
    )

    private val _assignedTrip = MutableStateFlow<AssignedTrip?>(defaultDemoTrip())
    override val assignedTrip: StateFlow<AssignedTrip?> = _assignedTrip.asStateFlow()

    private val events = MutableStateFlow<List<TripEventRecord>>(emptyList())
    override val pendingEvents: Flow<List<TripEventRecord>> =
        events.map { list -> list.filter { it.syncState == SyncState.PENDING } }
    override val rejectedEvents: Flow<List<TripEventRecord>> =
        events.map { list -> list.filter { it.syncState == SyncState.REJECTED } }
    override val tripEvents: Flow<List<TripEventRecord>> =
        events.map { list -> list.reversed() }

    override suspend fun registerEvent(
        type: TripEventType,
        volume: Double?,
        description: String?,
        photoLocalPath: String?
    ): RegisterEventResult {
        val current = _assignedTrip.value
        EventValidator.validate(current, events.value, type, volume, description)?.let {
            return RegisterEventResult.Invalid(it)
        }
        val trip = checkNotNull(current)
        val cleanPhotoPath = photoLocalPath?.trim()?.takeIf { it.isNotEmpty() && type == TripEventType.INCIDENT }
        val newEvent = TripEventRecord(
            tripId = trip.tripId,
            type = type,
            eventAt = OffsetDateTime.now().toString(),
            volume = EventValidator.normalizedVolume(type, volume),
            description = EventValidator.normalizedDescription(description),
            photoLocalPath = cleanPhotoPath,
            photoPendingUpload = cleanPhotoPath != null
        )
        events.value = events.value + newEvent
        _assignedTrip.value = trip.copy(status = EventValidator.nextStatus(trip.status, type))
        return RegisterEventResult.Registered(newEvent)
    }

    override suspend fun onLogout() {
        events.value = events.value.filter { it.syncState == SyncState.PENDING || it.photoPendingUpload }
        _assignedTrip.value = defaultDemoTrip()
    }
}
