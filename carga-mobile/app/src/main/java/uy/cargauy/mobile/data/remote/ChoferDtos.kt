package uy.cargauy.mobile.data.remote

import uy.cargauy.mobile.data.local.TripEventEntity
import uy.cargauy.mobile.data.model.AssignedTrip
import uy.cargauy.mobile.data.model.TripStatus

// Contrato propuesto para docs/api/chofer.md (pendiente de confirmar con Dámaso).
// Los campos son nullable porque Gson no respeta la nulabilidad de Kotlin:
// lo que falte en la respuesta se detecta al mapear, no con un NullPointerException.

data class AssignedTripDto(
    val tripId: Long?,
    val guideId: Long?,
    val status: String?,
    val version: Long?,
    val origin: String?,
    val destination: String?,
    val clientIndustry: String?,
    val cargoVolume: Double?,
    val guideAt: String?,
    val vehicle: VehicleDto?
)

data class VehicleDto(
    val licensePlate: String?,
    val brand: String?,
    val model: String?,
    val loadCapacity: Double?
)

data class EventBatchRequest(val events: List<EventDto>)

data class EventDto(
    val id: String,
    val tripId: Long,
    val type: String,
    val eventAt: String,
    val volume: Double?,
    val description: String?
)

data class EventBatchResponse(val results: List<EventResultDto>?)

data class EventResultDto(
    val id: String?,
    /** CREATED | DUPLICATE | REJECTED */
    val result: String?,
    val error: String?
)

object EventResults {
    const val CREATED = "CREATED"
    const val DUPLICATE = "DUPLICATE"
    const val REJECTED = "REJECTED"
}

/** Devuelve null si faltan datos obligatorios. */
fun AssignedTripDto.toModelOrNull(): AssignedTrip? {
    val id = tripId ?: return null
    return AssignedTrip(
        tripId = id,
        guideId = guideId ?: 0L,
        origin = origin.orEmpty(),
        destination = destination.orEmpty(),
        clientIndustry = clientIndustry.orEmpty(),
        cargoVolume = cargoVolume ?: 0.0,
        guideAt = guideAt.orEmpty(),
        licensePlate = vehicle?.licensePlate.orEmpty(),
        vehicleModel = listOfNotNull(vehicle?.brand, vehicle?.model).joinToString(" "),
        status = parseTripStatus(status),
        version = version ?: 1L,
        loadCapacity = vehicle?.loadCapacity
    )
}

fun parseTripStatus(value: String?): TripStatus = when (value?.uppercase()) {
    "IN_PROGRESS" -> TripStatus.IN_PROGRESS
    "FINISHED", "COMPLETED" -> TripStatus.COMPLETED
    else -> TripStatus.ASSIGNED
}

fun TripEventEntity.toDto() = EventDto(
    id = id,
    tripId = tripId,
    type = type.name,
    eventAt = eventAt,
    volume = volume,
    description = description
)
