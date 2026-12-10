package uy.cargauy.mobile.sync

import uy.cargauy.mobile.data.local.TripDao
import uy.cargauy.mobile.data.local.TripEventDao
import uy.cargauy.mobile.data.model.SyncStatus
import uy.cargauy.mobile.data.model.TripEventType
import uy.cargauy.mobile.data.remote.ChoferApi
import uy.cargauy.mobile.data.remote.EventBatchRequest
import uy.cargauy.mobile.data.remote.EventResults
import uy.cargauy.mobile.data.remote.toDto
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

/**
 * Envía los eventos pendientes al componente central, en el orden en que se registraron.
 *
 * Política ante cada respuesta:
 * - CREATED / DUPLICATE → el evento queda SENT (DUPLICATE: el servidor ya lo tenía, idempotencia).
 * - REJECTED            → queda REJECTED con el motivo; no se reintenta.
 * - 401                 → se pide volver a iniciar sesión; los eventos siguen PENDING.
 * - 403 FORBIDDEN_TRIP_ACCESS → el viaje ya no está asignado al chofer (reasignado o cancelado):
 *                         los eventos de ESE viaje quedan REJECTED y se sigue con los demás (M10).
 * - Otro 403            → sin permiso; los eventos siguen PENDING y no se reintenta.
 * - Sin red o 5xx       → se reintenta más tarde (backoff de WorkManager).
 *
 * Cada lote tiene eventos de un solo viaje: así un viaje que ya no es del chofer no frena el
 * envío de los demás, y el volumen a bordo se actualiza en el viaje correcto.
 */
class EventSyncer(
    private val api: ChoferApi,
    private val eventDao: TripEventDao,
    private val statusStore: SyncStatusStore,
    private val batchSize: Int = DEFAULT_BATCH_SIZE,
    private val tripDao: TripDao? = null
) {

    enum class Outcome {
        /** No quedan pendientes. */
        DONE,
        /** Error transitorio: reintentar más tarde. */
        RETRY,
        /** No tiene sentido reintentar sin intervención del chofer (login, permiso, error del servidor). */
        STOPPED
    }

    suspend fun syncPending(): Outcome {
        while (true) {
            val pending = eventDao.getPending(batchSize)
            if (pending.isEmpty()) {
                statusStore.set(SyncStatus.OK)
                return Outcome.DONE
            }
            // Un solo viaje por lote, respetando el orden en que se registraron los eventos.
            val tripId = pending.first().tripId
            val batch = pending.filter { it.tripId == tripId }
            val ids = batch.map { it.id }

            val response = try {
                api.sendEvents(EventBatchRequest(batch.map { it.toDto() }))
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                eventDao.registerFailedAttempt(ids, "Sin conexión")
                return Outcome.RETRY
            } catch (e: RuntimeException) {
                // Por ejemplo, una respuesta que no se pudo interpretar.
                eventDao.registerFailedAttempt(ids, "Respuesta inválida del servidor")
                return Outcome.RETRY
            }

            when {
                response.code() == 401 -> {
                    statusStore.set(SyncStatus.NEEDS_LOGIN)
                    return Outcome.STOPPED
                }
                response.code() == 403 -> {
                    val errorBody = runCatching { response.errorBody()?.string() }.getOrNull().orEmpty()
                    if (errorBody.contains(TRIP_NOT_ASSIGNED_CODE)) {
                        // El viaje ya no es del chofer: estos eventos no se van a aceptar nunca.
                        batch.forEach { eventDao.markRejected(it.id, TRIP_NOT_ASSIGNED_REASON) }
                        continue
                    }
                    statusStore.set(SyncStatus.FORBIDDEN)
                    return Outcome.STOPPED
                }
                response.code() >= 500 -> {
                    eventDao.registerFailedAttempt(ids, "Error del servidor (HTTP ${response.code()})")
                    return Outcome.RETRY
                }
                !response.isSuccessful -> {
                    eventDao.registerFailedAttempt(ids, "Pedido rechazado (HTTP ${response.code()})")
                    statusStore.set(SyncStatus.ERROR)
                    return Outcome.STOPPED
                }
            }

            val results = response.body()?.results.orEmpty()
                .filter { it.id != null }
                .associateBy { it.id!! }

            val sent = mutableListOf<String>()
            val unanswered = mutableListOf<String>()
            var volumeDelta = 0.0
            for (event in batch) {
                val result = results[event.id]
                when (result?.result) {
                    EventResults.CREATED -> {
                        sent += event.id
                        when (event.type) {
                            TripEventType.PARTIAL_LOAD -> volumeDelta += (event.volume ?: 0.0)
                            TripEventType.PARTIAL_UNLOAD -> volumeDelta -= (event.volume ?: 0.0)
                            else -> Unit
                        }
                    }
                    EventResults.DUPLICATE -> sent += event.id
                    EventResults.REJECTED -> eventDao.markRejected(event.id, result?.error ?: EventResults.REJECTED)
                    else -> unanswered += event.id
                }
            }
            if (sent.isNotEmpty()) {
                eventDao.markSent(sent)
                if (volumeDelta != 0.0 && tripDao != null) {
                    // El viaje de este lote, que no siempre es el actual (por ejemplo, tras una reasignación).
                    val trip = tripDao.getById(tripId)
                    if (trip != null) {
                        tripDao.updateCargoVolume(trip.tripId, trip.cargoVolume + volumeDelta)
                    }
                }
            }
            if (unanswered.isNotEmpty()) {
                // Sin respuesta para esos eventos: siguen PENDING y se reenvían con el mismo UUID.
                eventDao.registerFailedAttempt(unanswered, "Sin respuesta del servidor para el evento")
                return Outcome.RETRY
            }
            // Siguiente lote.
        }
    }

    companion object {
        private const val DEFAULT_BATCH_SIZE = 50

        /** Código que devuelve el servidor cuando el viaje ya no está asignado al chofer. */
        const val TRIP_NOT_ASSIGNED_CODE = "FORBIDDEN_TRIP_ACCESS"

        /** Motivo que se guarda en los eventos rechazados por ese caso. */
        const val TRIP_NOT_ASSIGNED_REASON = "TRIP_NOT_ASSIGNED"
    }
}
