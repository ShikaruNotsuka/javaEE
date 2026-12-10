package uy.cargauy.mobile.data.remote

import kotlinx.coroutines.delay
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response
import java.io.IOException
import java.util.Collections

/**
 * API del chofer simulada, para desarrollar y probar la app sin el backend.
 * Se activa con carga.useFakeApi=true en local.properties (valor por defecto en debug).
 *
 * [behavior] permite probar cada camino de la sincronización:
 * carga.fakeApiBehavior=OK | NO_TRIP | UNAUTHORIZED | FORBIDDEN | NETWORK_ERROR
 */
class FakeChoferApi(
    @Volatile var behavior: Behavior = Behavior.OK,
    private val latencyMillis: Long = 300L
) : ChoferApi {

    enum class Behavior {
        OK, NO_TRIP, UNAUTHORIZED, FORBIDDEN, NETWORK_ERROR;

        companion object {
            fun fromName(name: String): Behavior =
                entries.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) } ?: OK
        }
    }

    /** UUIDs ya recibidos: simula la idempotencia del servidor. */
    private val receivedIds: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    /** Viajes que ya no son del chofer: un lote con eventos de ellos recibe 403 FORBIDDEN_TRIP_ACCESS. */
    val unassignedTripIds: MutableSet<Long> = Collections.synchronizedSet(mutableSetOf())

    override suspend fun getAssignedTrip(): Response<AssignedTripDto> {
        simulateLatency()
        failIfNeeded<AssignedTripDto>()?.let { return it }
        if (behavior == Behavior.NO_TRIP) return Response.success<AssignedTripDto>(204, null)
        return Response.success(SAMPLE_TRIP)
    }

    override suspend fun sendEvents(request: EventBatchRequest): Response<EventBatchResponse> {
        simulateLatency()
        failIfNeeded<EventBatchResponse>()?.let { return it }
        if (request.events.any { it.tripId in unassignedTripIds }) {
            return Response.error(403, TRIP_ACCESS_ERROR_BODY.toResponseBody())
        }
        val results = request.events.map { event ->
            when {
                !receivedIds.add(event.id) ->
                    EventResultDto(event.id, EventResults.DUPLICATE, null)
                event.type == "INCIDENT" && event.description.isNullOrBlank() -> {
                    receivedIds.remove(event.id)
                    EventResultDto(event.id, EventResults.REJECTED, "INCIDENT_DESCRIPTION_REQUIRED")
                }
                else -> EventResultDto(event.id, EventResults.CREATED, null)
            }
        }
        return Response.success(EventBatchResponse(results))
    }

    private suspend fun simulateLatency() {
        if (latencyMillis > 0) delay(latencyMillis)
    }

    private fun <T> failIfNeeded(): Response<T>? = when (behavior) {
        Behavior.NETWORK_ERROR -> throw IOException("Sin conexión (simulado)")
        Behavior.UNAUTHORIZED -> Response.error(401, ERROR_BODY.toResponseBody())
        Behavior.FORBIDDEN -> Response.error(403, ERROR_BODY.toResponseBody())
        Behavior.OK, Behavior.NO_TRIP -> null
    }

    companion object {
        private const val ERROR_BODY = "{}"
        private const val TRIP_ACCESS_ERROR_BODY = "{\"error\":\"FORBIDDEN_TRIP_ACCESS\"}"

        val SAMPLE_TRIP = AssignedTripDto(
            tripId = 101L,
            guideId = 5001L,
            status = "ASSIGNED",
            version = 1L,
            origin = "Puerto de Montevideo",
            destination = "Planta Durazno - Ruta 5 Km 183",
            clientIndustry = "Forestal / Celulosa",
            cargoVolume = 28.5,
            guideAt = "2026-10-19T08:30:00-03:00",
            vehicle = VehicleDto(
                licensePlate = "ATP 1234",
                brand = "Scania",
                model = "R450",
                loadCapacity = 30.0
            )
        )
    }
}
