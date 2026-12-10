package uy.cargauy.mobile.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import uy.cargauy.mobile.data.local.CargaDatabase
import uy.cargauy.mobile.data.local.TripEntity
import uy.cargauy.mobile.data.local.toEntity
import uy.cargauy.mobile.data.local.toModel
import uy.cargauy.mobile.data.model.AssignedTrip
import uy.cargauy.mobile.data.model.SyncState
import uy.cargauy.mobile.data.model.SyncStatus
import uy.cargauy.mobile.data.model.TripEventRecord
import uy.cargauy.mobile.data.model.TripEventType
import uy.cargauy.mobile.data.remote.ChoferApi
import uy.cargauy.mobile.data.remote.toModelOrNull
import uy.cargauy.mobile.sync.EventSyncScheduler
import uy.cargauy.mobile.sync.SyncStatusStore
import java.io.IOException
import java.time.OffsetDateTime
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException

/**
 * Repositorio offline-first: las pantallas leen siempre de Room. La red solo se usa para
 * actualizar el viaje ([refreshAssignedTrip]) y, en segundo plano, para enviar eventos.
 */
class RoomTripRepository(
    private val database: CargaDatabase,
    private val api: ChoferApi,
    private val syncScheduler: EventSyncScheduler,
    private val statusStore: SyncStatusStore,
    private val now: () -> OffsetDateTime = { OffsetDateTime.now() }
) : TripRepository {

    private val tripDao = database.tripDao()
    private val eventDao = database.tripEventDao()

    override val assignedTrip: Flow<AssignedTrip?> =
        tripDao.observeCurrent().map { it?.toModel() }

    override val pendingEvents: Flow<List<TripEventRecord>> =
        eventDao.observeByState(SyncState.PENDING).map { list -> list.map { it.toModel() } }

    override val rejectedEvents: Flow<List<TripEventRecord>> =
        eventDao.observeByState(SyncState.REJECTED).map { list -> list.map { it.toModel() } }

    @OptIn(ExperimentalCoroutinesApi::class)
    override val tripEvents: Flow<List<TripEventRecord>> =
        tripDao.observeCurrent().flatMapLatest { currentTrip ->
            if (currentTrip == null) {
                flowOf(emptyList())
            } else {
                eventDao.observeByTrip(currentTrip.tripId).map { list -> list.map { it.toModel() } }
            }
        }

    override val syncStatus: Flow<SyncStatus> = statusStore.status

    private val _tripNotice = MutableStateFlow<TripNotice?>(null)
    override val tripNotice: StateFlow<TripNotice?> = _tripNotice.asStateFlow()

    /** Viajes que el servidor ya no asigna al chofer: se conservan por sus pendientes, pero no admiten eventos nuevos. */
    private val unassignedTripIds: MutableSet<Long> = ConcurrentHashMap.newKeySet()

    override fun dismissTripNotice() {
        _tripNotice.value = null
    }

    override suspend fun registerEvent(
        type: TripEventType,
        volume: Double?,
        description: String?,
        photoLocalPath: String?
    ): RegisterEventResult {
        val event = database.withTransaction {
            val trip = tripDao.getCurrent()?.toModel()
            if (trip != null && trip.tripId in unassignedTripIds) {
                return@withTransaction RegisterEventResult.Invalid(
                    "Este viaje ya no está asignado a vos. No se pueden registrar eventos nuevos; " +
                        "los que tenías sin enviar se van a intentar enviar igual."
                )
            }
            val previous = trip?.let { current -> eventDao.getByTrip(current.tripId).map { it.toModel() } }.orEmpty()

            EventValidator.validate(trip, previous, type, volume, description)?.let {
                return@withTransaction RegisterEventResult.Invalid(it)
            }
            val current = checkNotNull(trip)
            val cleanPhotoPath = photoLocalPath?.trim()?.takeIf { it.isNotEmpty() && type == TripEventType.INCIDENT }
            val newEvent = TripEventRecord(
                tripId = current.tripId,
                type = type,
                eventAt = now().toString(),
                volume = EventValidator.normalizedVolume(type, volume),
                description = EventValidator.normalizedDescription(description),
                photoLocalPath = cleanPhotoPath,
                photoPendingUpload = cleanPhotoPath != null
            )
            // Garantiza createdAt estrictamente creciente incluso si se registran dos eventos en el mismo ms
            val lastCreatedAt = eventDao.getMaxCreatedAt() ?: 0L
            val createdAt = maxOf(System.currentTimeMillis(), lastCreatedAt + 1L)
            eventDao.insert(newEvent.toEntity(createdAt = createdAt))

            val nextStatus = EventValidator.nextStatus(current.status, type)
            if (nextStatus != current.status) tripDao.updateStatus(current.tripId, nextStatus)

            RegisterEventResult.Registered(newEvent)
        }
        // Se encola siempre: WorkManager espera a que haya red.
        if (event is RegisterEventResult.Registered) syncScheduler.scheduleSync()
        return event
    }

    override suspend fun refreshAssignedTrip(): RefreshResult {
        val response = try {
            api.getAssignedTrip()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            return RefreshResult.OFFLINE
        } catch (e: RuntimeException) {
            return RefreshResult.ERROR
        }

        return when {
            response.code() == 401 -> {
                statusStore.set(SyncStatus.NEEDS_LOGIN)
                RefreshResult.NEEDS_LOGIN
            }
            response.code() == 403 -> {
                statusStore.set(SyncStatus.FORBIDDEN)
                RefreshResult.FORBIDDEN
            }
            response.code() == 204 -> {
                val local = tripDao.getCurrent()
                val pending = local?.let { eventDao.countPendingForTrip(it.tripId) } ?: 0
                if (local != null && pending > 0) unassignedTripIds += local.tripId
                notify(TripConflicts.detect(local?.snapshot(), null, pending))
                tripDao.deleteAllWithoutPending()
                RefreshResult.NO_TRIP
            }
            response.isSuccessful -> {
                val remote = response.body()?.toModelOrNull() ?: return RefreshResult.ERROR
                val local = tripDao.getCurrent()
                val pending = local?.let { eventDao.countPendingForTrip(it.tripId) } ?: 0
                if (local != null && local.tripId != remote.tripId && pending > 0) {
                    unassignedTripIds += local.tripId
                }
                unassignedTripIds -= remote.tripId
                notify(TripConflicts.detect(local?.snapshot(), remote.snapshot(), pending))
                saveRemoteTrip(remote)
                statusStore.set(SyncStatus.OK)
                RefreshResult.UPDATED
            }
            else -> RefreshResult.ERROR
        }
    }

    /** Solo reemplaza el aviso si hay uno nuevo: el anterior queda hasta que el chofer lo cierre. */
    private fun notify(notice: TripNotice?) {
        if (notice != null) _tripNotice.value = notice
    }

    private fun TripEntity.snapshot() =
        TripSnapshot(tripId, origin, destination, clientIndustry, guideAt, "$licensePlate $vehicleModel")

    private fun AssignedTrip.snapshot() =
        TripSnapshot(tripId, origin, destination, clientIndustry, guideAt, "$licensePlate $vehicleModel")

    override suspend fun onLogout() {
        _tripNotice.value = null
        database.withTransaction {
            tripDao.deleteAllWithoutPending()
            eventDao.deleteNonPendingEvents()
        }
        statusStore.set(SyncStatus.OK)
    }

    /**
     * Política provisoria de conflictos: si el viaje tiene eventos sin enviar, se conserva el
     * estado local (el servidor todavía no los recibió). El resto de los datos viene del servidor.
     */
    private suspend fun saveRemoteTrip(remote: AssignedTrip) = database.withTransaction {
        val local = tripDao.getCurrent()?.takeIf { it.tripId == remote.tripId }
        val hasPending = eventDao.countPendingForTrip(remote.tripId) > 0
        val status = if (hasPending && local != null) local.status else remote.status

        tripDao.upsert(remote.copy(status = status).toEntity(downloadedAt = System.currentTimeMillis()))
        tripDao.deleteOthersWithoutPending(remote.tripId)
    }
}
