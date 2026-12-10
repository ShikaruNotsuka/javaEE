package uy.cargauy.mobile.sync

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uy.cargauy.mobile.data.local.TripEventDao
import uy.cargauy.mobile.data.local.TripEventEntity
import uy.cargauy.mobile.data.model.SyncState
import uy.cargauy.mobile.data.model.SyncStatus
import uy.cargauy.mobile.data.model.TripEventType
import uy.cargauy.mobile.data.remote.FakeChoferApi
import java.util.UUID

class EventSyncerTest {

    private val dao = FakeTripEventDao()
    private val api = FakeChoferApi(latencyMillis = 0)
    private val status = InMemorySyncStatusStore()
    private val syncer = EventSyncer(api, dao, status, batchSize = 2)

    private fun pending(
        type: TripEventType = TripEventType.TRIP_START,
        description: String? = null,
        tripId: Long = 101L,
        photoLocalPath: String? = null,
        photoPendingUpload: Boolean = false
    ) =
        TripEventEntity(
            id = UUID.randomUUID().toString(),
            tripId = tripId,
            type = type,
            eventAt = "2026-10-19T09:00:00-03:00",
            volume = null,
            description = description,
            syncState = SyncState.PENDING,
            createdAt = System.nanoTime(),
            photoLocalPath = photoLocalPath,
            photoPendingUpload = photoPendingUpload
        )

    @Test
    fun `envia todos los pendientes en lotes y los marca enviados`() = runBlocking {
        repeat(5) { dao.insert(pending()) }

        assertEquals(EventSyncer.Outcome.DONE, syncer.syncPending())
        assertEquals(5, dao.count(SyncState.SENT))
        assertEquals(SyncStatus.OK, status.status.value)
    }

    @Test
    fun `un evento reenviado no se duplica y queda enviado`() = runBlocking {
        val event = pending()
        dao.insert(event)
        syncer.syncPending()

        // Simula que la respuesta se perdió: el evento vuelve a quedar pendiente con el mismo UUID
        dao.events[event.id] = dao.events.getValue(event.id).copy(syncState = SyncState.PENDING)

        assertEquals(EventSyncer.Outcome.DONE, syncer.syncPending())
        assertEquals(SyncState.SENT, dao.events.getValue(event.id).syncState)
        assertEquals(1, dao.events.size)
    }

    @Test
    fun `con 401 los eventos siguen pendientes y se pide login`() = runBlocking {
        dao.insert(pending())
        api.behavior = FakeChoferApi.Behavior.UNAUTHORIZED

        assertEquals(EventSyncer.Outcome.STOPPED, syncer.syncPending())
        assertEquals(1, dao.count(SyncState.PENDING))
        assertEquals(SyncStatus.NEEDS_LOGIN, status.status.value)
    }

    @Test
    fun `con 403 los eventos siguen pendientes y no se reintenta`() = runBlocking {
        dao.insert(pending())
        api.behavior = FakeChoferApi.Behavior.FORBIDDEN

        assertEquals(EventSyncer.Outcome.STOPPED, syncer.syncPending())
        assertEquals(1, dao.count(SyncState.PENDING))
        assertEquals(SyncStatus.FORBIDDEN, status.status.value)
    }

    @Test
    fun `sin red se reintenta y los eventos siguen pendientes`() = runBlocking {
        val event = pending()
        dao.insert(event)
        api.behavior = FakeChoferApi.Behavior.NETWORK_ERROR

        assertEquals(EventSyncer.Outcome.RETRY, syncer.syncPending())
        assertEquals(SyncState.PENDING, dao.events.getValue(event.id).syncState)
        assertEquals(1, dao.events.getValue(event.id).attempts)
    }

    @Test
    fun `un evento rechazado queda rechazado y no bloquea a los demas`() = runBlocking {
        val invalid = pending(TripEventType.INCIDENT, description = null)
        val valid = pending()
        dao.insert(invalid)
        dao.insert(valid)

        assertEquals(EventSyncer.Outcome.DONE, syncer.syncPending())
        assertEquals(SyncState.REJECTED, dao.events.getValue(invalid.id).syncState)
        assertEquals(SyncState.SENT, dao.events.getValue(valid.id).syncState)
    }

    @Test
    fun `si el viaje ya no es del chofer sus eventos quedan rechazados y se envian los del viaje nuevo`() = runBlocking {
        val old = pending(tripId = 101L)
        val new = pending(tripId = 202L)
        dao.insert(old)
        dao.insert(new)
        api.unassignedTripIds += 101L

        assertEquals(EventSyncer.Outcome.DONE, syncer.syncPending())
        assertEquals(SyncState.REJECTED, dao.events.getValue(old.id).syncState)
        assertEquals(EventSyncer.TRIP_NOT_ASSIGNED_REASON, dao.events.getValue(old.id).lastError)
        assertEquals(SyncState.SENT, dao.events.getValue(new.id).syncState)
        assertEquals(SyncStatus.OK, status.status.value)
    }

    @Test
    fun `cada lote lleva eventos de un solo viaje`() = runBlocking {
        dao.insert(pending(tripId = 101L))
        dao.insert(pending(tripId = 202L))
        dao.insert(pending(tripId = 101L))
        // Si el lote mezclara viajes, el 403 del viaje 202 rechazaría también los del 101.
        api.unassignedTripIds += 202L

        assertEquals(EventSyncer.Outcome.DONE, syncer.syncPending())
        assertEquals(2, dao.events.values.count { it.tripId == 101L && it.syncState == SyncState.SENT })
        assertEquals(SyncState.REJECTED, dao.events.values.single { it.tripId == 202L }.syncState)
    }

    @Test
    fun `incidente con foto conserva photoLocalPath y photoPendingUpload tras sincronizar el evento`() = runBlocking {
        val incidentWithPhoto = pending(
            type = TripEventType.INCIDENT,
            description = "Pinchazo en Ruta 5",
            photoLocalPath = "/data/user/0/uy.cargauy.mobile/files/incident_photos/incident_1.jpg",
            photoPendingUpload = true
        )
        dao.insert(incidentWithPhoto)

        assertEquals(EventSyncer.Outcome.DONE, syncer.syncPending())
        val stored = dao.events.getValue(incidentWithPhoto.id)
        assertEquals(SyncState.SENT, stored.syncState)
        assertEquals("/data/user/0/uy.cargauy.mobile/files/incident_photos/incident_1.jpg", stored.photoLocalPath)
        assertTrue(stored.photoPendingUpload)
    }
}

/** DAO en memoria para probar la sincronización sin Room ni emulador. */
private class FakeTripEventDao : TripEventDao {

    val events = linkedMapOf<String, TripEventEntity>()
    private val changes = MutableStateFlow(0)

    fun count(state: SyncState) = events.values.count { it.syncState == state }

    private fun changed() {
        changes.value++
    }

    override suspend fun insert(event: TripEventEntity) {
        check(!events.containsKey(event.id)) { "UUID repetido" }
        events[event.id] = event
        changed()
    }

    override fun observeByState(state: SyncState): Flow<List<TripEventEntity>> =
        changes.map { events.values.filter { it.syncState == state } }

    override fun observeByTrip(tripId: Long): Flow<List<TripEventEntity>> =
        changes.map {
            events.values.filter { it.tripId == tripId }
                .sortedWith(compareByDescending<TripEventEntity> { it.createdAt }.thenBy { it.id })
        }

    override suspend fun getByTrip(tripId: Long) =
        events.values.filter { it.tripId == tripId }.sortedWith(compareBy({ it.createdAt }, { it.id }))

    override suspend fun getPending(limit: Int) =
        events.values.filter { it.syncState == SyncState.PENDING }
            .sortedWith(compareBy({ it.createdAt }, { it.id }))
            .take(limit)

    override suspend fun getMaxCreatedAt(): Long? =
        events.values.maxOfOrNull { it.createdAt }

    override suspend fun countPendingForTrip(tripId: Long) =
        events.values.count { it.tripId == tripId && it.syncState == SyncState.PENDING }

    override suspend fun markSent(ids: List<String>) {
        ids.forEach { id -> events[id]?.let { events[id] = it.copy(syncState = SyncState.SENT, lastError = null) } }
        changed()
    }

    override suspend fun markRejected(id: String, error: String) {
        events[id]?.let { events[id] = it.copy(syncState = SyncState.REJECTED, lastError = error) }
        changed()
    }

    override suspend fun registerFailedAttempt(ids: List<String>, error: String) {
        ids.forEach { id -> events[id]?.let { events[id] = it.copy(attempts = it.attempts + 1, lastError = error) } }
        changed()
    }

    override suspend fun deleteNonPendingEvents() {
        val pendingOnly = events.filterValues { it.syncState == SyncState.PENDING || it.photoPendingUpload }
        events.clear()
        events.putAll(pendingOnly)
        changed()
    }
}
