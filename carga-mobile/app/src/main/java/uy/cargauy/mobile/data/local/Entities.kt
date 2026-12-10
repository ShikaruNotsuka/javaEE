package uy.cargauy.mobile.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import uy.cargauy.mobile.data.model.AssignedTrip
import uy.cargauy.mobile.data.model.SyncState
import uy.cargauy.mobile.data.model.TripEventRecord
import uy.cargauy.mobile.data.model.TripEventType
import uy.cargauy.mobile.data.model.TripStatus

/** Copia local del viaje asignado (guía + vehículo), disponible sin conexión una vez descargada. */
@Entity(tableName = "trips")
data class TripEntity(
    @PrimaryKey val tripId: Long,
    val guideId: Long,
    val origin: String,
    val destination: String,
    val clientIndustry: String,
    val cargoVolume: Double,
    val guideAt: String,
    val licensePlate: String,
    val vehicleModel: String,
    val loadCapacity: Double?,
    val status: TripStatus,
    /** Versión del viaje en el servidor, para la política de conflictos. */
    val version: Long,
    val downloadedAt: Long
)

/**
 * Evento registrado por el chofer. El [id] es un UUID generado en el dispositivo:
 * el servidor lo usa para no duplicar el evento si llega más de una vez.
 */
@Entity(
    tableName = "trip_events",
    indices = [Index("tripId"), Index("syncState")]
)
data class TripEventEntity(
    @PrimaryKey val id: String,
    val tripId: Long,
    val type: TripEventType,
    val eventAt: String,
    val volume: Double?,
    val description: String?,
    val syncState: SyncState,
    val attempts: Int = 0,
    val lastError: String? = null,
    val createdAt: Long,
    val photoLocalPath: String? = null,
    val photoPendingUpload: Boolean = false
)

fun TripEntity.toModel() = AssignedTrip(
    tripId = tripId,
    guideId = guideId,
    origin = origin,
    destination = destination,
    clientIndustry = clientIndustry,
    cargoVolume = cargoVolume,
    guideAt = guideAt,
    licensePlate = licensePlate,
    vehicleModel = vehicleModel,
    status = status,
    version = version,
    loadCapacity = loadCapacity
)

fun AssignedTrip.toEntity(downloadedAt: Long) = TripEntity(
    tripId = tripId,
    guideId = guideId,
    origin = origin,
    destination = destination,
    clientIndustry = clientIndustry,
    cargoVolume = cargoVolume,
    guideAt = guideAt,
    licensePlate = licensePlate,
    vehicleModel = vehicleModel,
    loadCapacity = loadCapacity,
    status = status,
    version = version,
    downloadedAt = downloadedAt
)

fun TripEventEntity.toModel() = TripEventRecord(
    id = id,
    tripId = tripId,
    type = type,
    eventAt = eventAt,
    volume = volume,
    description = description,
    syncState = syncState,
    lastError = lastError,
    photoLocalPath = photoLocalPath,
    photoPendingUpload = photoPendingUpload
)

fun TripEventRecord.toEntity(createdAt: Long) = TripEventEntity(
    id = id,
    tripId = tripId,
    type = type,
    eventAt = eventAt,
    volume = volume,
    description = description,
    syncState = syncState,
    lastError = lastError,
    createdAt = createdAt,
    photoLocalPath = photoLocalPath,
    photoPendingUpload = photoPendingUpload
)
