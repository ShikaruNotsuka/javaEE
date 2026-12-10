package uy.cargauy.mobile.data.repository

import uy.cargauy.mobile.data.model.AssignedTrip
import uy.cargauy.mobile.data.model.SyncState
import uy.cargauy.mobile.data.model.TripEventRecord
import uy.cargauy.mobile.data.model.TripEventType
import uy.cargauy.mobile.data.model.TripStatus
import java.util.Locale

/**
 * Reglas que se validan en el dispositivo antes de guardar un evento, para no registrar
 * sin conexión algo que el servidor va a rechazar después. El servidor vuelve a validarlas.
 *
 * Reglas (documento de arquitectura, sección 2.2):
 * - El viaje se inicia una sola vez y nada se registra antes del inicio ni después del fin.
 * - Carga y descarga parcial llevan un volumen mayor a 0.
 * - Lo que lleva el vehículo no puede superar su capacidad de carga.
 * - No se puede descargar más de lo que lleva el vehículo.
 * - Un incidente lleva descripción.
 */
object EventValidator {

    private const val EPSILON = 0.0001

    /** Devuelve el mensaje de error para el chofer, o null si el evento es válido. */
    fun validate(
        trip: AssignedTrip?,
        previousEvents: List<TripEventRecord>,
        type: TripEventType,
        volume: Double?,
        description: String?
    ): String? {
        if (trip == null) return "No tenés un viaje asignado."

        val events = previousEvents.filter { it.tripId == trip.tripId && it.syncState != SyncState.REJECTED }
        val started = trip.status != TripStatus.ASSIGNED || events.any { it.type == TripEventType.TRIP_START }
        val finished = trip.status == TripStatus.COMPLETED || events.any { it.type == TripEventType.TRIP_END }

        if (finished) return "El viaje ya finalizó."
        if (type == TripEventType.TRIP_START && started) return "El viaje ya fue iniciado."
        if (type != TripEventType.TRIP_START && !started) return "Primero tenés que iniciar el viaje."

        return when (type) {
            TripEventType.PARTIAL_LOAD, TripEventType.PARTIAL_UNLOAD -> validateVolume(trip, events, type, volume)
            TripEventType.INCIDENT ->
                if (description.isNullOrBlank()) "Describí el incidente." else null
            TripEventType.TRIP_START, TripEventType.TRIP_END -> null
        }
    }

    /**
     * Calcula el volumen actual a bordo sumando/restando a [AssignedTrip.cargoVolume] únicamente
     * los eventos [SyncState.PENDING]. Los eventos [SyncState.SENT] ya están reflejados en el
     * `cargoVolume` del viaje (tanto al sincronizar como cuando el servidor actualiza el viaje).
     */
    fun currentOnBoardVolume(trip: AssignedTrip, events: List<TripEventRecord>): Double {
        val pendingForTrip = events.filter {
            it.tripId == trip.tripId && it.syncState == SyncState.PENDING
        }
        val loaded = pendingForTrip
            .filter { it.type == TripEventType.PARTIAL_LOAD }
            .sumOf { it.volume ?: 0.0 }
        val unloaded = pendingForTrip
            .filter { it.type == TripEventType.PARTIAL_UNLOAD }
            .sumOf { it.volume ?: 0.0 }
        return trip.cargoVolume + loaded - unloaded
    }

    private fun validateVolume(
        trip: AssignedTrip,
        events: List<TripEventRecord>,
        type: TripEventType,
        volume: Double?
    ): String? {
        if (volume == null || volume <= 0.0) return "Ingresá un volumen mayor a 0."

        val onBoard = currentOnBoardVolume(trip, events)

        if (type == TripEventType.PARTIAL_LOAD) {
            val capacity = trip.loadCapacity
            if (capacity != null && onBoard + volume > capacity + EPSILON) {
                return "Con esta carga el vehículo superaría su capacidad (${format(capacity)} t). " +
                    "Lleva ${format(onBoard)} t."
            }
        } else if (volume > onBoard + EPSILON) {
            return "No podés descargar más de lo que lleva el vehículo (${format(onBoard)} t)."
        }
        return null
    }

    fun nextStatus(current: TripStatus, type: TripEventType): TripStatus = when (type) {
        TripEventType.TRIP_START -> TripStatus.IN_PROGRESS
        TripEventType.TRIP_END -> TripStatus.COMPLETED
        else -> current
    }

    /** Solo carga y descarga parcial llevan volumen. */
    fun normalizedVolume(type: TripEventType, volume: Double?): Double? =
        volume.takeIf { type == TripEventType.PARTIAL_LOAD || type == TripEventType.PARTIAL_UNLOAD }

    fun normalizedDescription(description: String?): String? =
        description?.trim()?.takeIf { it.isNotEmpty() }

    private fun format(value: Double): String = String.format(Locale.ROOT, "%.2f", value)
}
