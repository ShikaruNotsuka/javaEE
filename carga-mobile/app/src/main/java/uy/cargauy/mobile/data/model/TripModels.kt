package uy.cargauy.mobile.data.model

import java.util.UUID

enum class TripStatus {
    ASSIGNED,
    IN_PROGRESS,
    COMPLETED
}

enum class TripEventType(val label: String) {
    TRIP_START("Iniciar viaje"),
    PARTIAL_LOAD("Carga parcial"),
    PARTIAL_UNLOAD("Descarga parcial"),
    INCIDENT("Incidente en ruta"),
    TRIP_END("Finalizar viaje")
}

enum class SyncState {
    PENDING,
    SENT,
    /** El servidor lo rechazó (transición inválida, volumen excedido, etc.). No se reintenta. */
    REJECTED
}

/** Estado general de la sincronización, para que la UI pueda avisarle al chofer. */
enum class SyncStatus {
    OK,
    /** El token venció o es inválido: hay que volver a iniciar sesión. Los eventos siguen pendientes. */
    NEEDS_LOGIN,
    /** El usuario no tiene permiso (por ejemplo, ya no tiene el rol DRIVER). No se reintenta. */
    FORBIDDEN,
    /** El servidor respondió un error inesperado. */
    ERROR
}

data class AssignedTrip(
    val tripId: Long,
    val guideId: Long,
    val origin: String,
    val destination: String,
    val clientIndustry: String,
    val cargoVolume: Double,
    val guideAt: String,
    val licensePlate: String,
    val vehicleModel: String,
    val status: TripStatus,
    val version: Long = 1L,
    /** Capacidad de carga del vehículo, para validar volúmenes sin conexión. */
    val loadCapacity: Double? = null
)

data class TripEventRecord(
    val id: String = UUID.randomUUID().toString(),
    val tripId: Long,
    val type: TripEventType,
    val eventAt: String,
    val volume: Double? = null,
    val description: String? = null,
    val syncState: SyncState = SyncState.PENDING,
    /** Motivo del último error de envío o del rechazo del servidor. */
    val lastError: String? = null,
    /** Ruta local de la foto comprimida en el dispositivo (M8a). */
    val photoLocalPath: String? = null,
    /** Indica si la foto adjunta queda pendiente de subir al servidor (M8a / M12). */
    val photoPendingUpload: Boolean = false
)
