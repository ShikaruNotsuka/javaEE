package uy.cargauy.mobile.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import uy.cargauy.mobile.data.model.SyncState
import uy.cargauy.mobile.data.model.TripStatus

@Dao
interface TripDao {

    /** Viaje actual: el último descargado. */
    @Query("SELECT * FROM trips ORDER BY downloadedAt DESC LIMIT 1")
    fun observeCurrent(): Flow<TripEntity?>

    @Query("SELECT * FROM trips ORDER BY downloadedAt DESC LIMIT 1")
    suspend fun getCurrent(): TripEntity?

    @Query("SELECT * FROM trips WHERE tripId = :tripId")
    suspend fun getById(tripId: Long): TripEntity?

    @Upsert
    suspend fun upsert(trip: TripEntity)

    @Query("UPDATE trips SET status = :status WHERE tripId = :tripId")
    suspend fun updateStatus(tripId: Long, status: TripStatus)

    @Query("UPDATE trips SET cargoVolume = :cargoVolume WHERE tripId = :tripId")
    suspend fun updateCargoVolume(tripId: Long, cargoVolume: Double)

    /** Borra los viajes que ya no corresponden, salvo los que tienen eventos sin enviar. */
    @Query(
        "DELETE FROM trips WHERE tripId != :keepTripId AND tripId NOT IN " +
            "(SELECT DISTINCT tripId FROM trip_events WHERE syncState = 'PENDING')"
    )
    suspend fun deleteOthersWithoutPending(keepTripId: Long)

    @Query(
        "DELETE FROM trips WHERE tripId NOT IN " +
            "(SELECT DISTINCT tripId FROM trip_events WHERE syncState = 'PENDING')"
    )
    suspend fun deleteAllWithoutPending()
}

@Dao
interface TripEventDao {

    /** ABORT: un UUID repetido es un error de programación, nunca debe pisar un evento. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(event: TripEventEntity)

    @Query("SELECT * FROM trip_events WHERE syncState = :state ORDER BY createdAt ASC, id ASC")
    fun observeByState(state: SyncState): Flow<List<TripEventEntity>>

    @Query("SELECT * FROM trip_events WHERE tripId = :tripId ORDER BY createdAt DESC, id ASC")
    fun observeByTrip(tripId: Long): Flow<List<TripEventEntity>>

    @Query("SELECT * FROM trip_events WHERE tripId = :tripId ORDER BY createdAt ASC, id ASC")
    suspend fun getByTrip(tripId: Long): List<TripEventEntity>

    /** Pendientes en el orden estricto en que se registraron, para que el servidor los procese en orden. */
    @Query("SELECT * FROM trip_events WHERE syncState = 'PENDING' ORDER BY createdAt ASC, id ASC LIMIT :limit")
    suspend fun getPending(limit: Int): List<TripEventEntity>

    @Query("SELECT MAX(createdAt) FROM trip_events")
    suspend fun getMaxCreatedAt(): Long?

    @Query("SELECT COUNT(*) FROM trip_events WHERE tripId = :tripId AND syncState = 'PENDING'")
    suspend fun countPendingForTrip(tripId: Long): Int

    @Query("UPDATE trip_events SET syncState = 'SENT', lastError = NULL WHERE id IN (:ids)")
    suspend fun markSent(ids: List<String>)

    @Query("UPDATE trip_events SET syncState = 'REJECTED', lastError = :error WHERE id = :id")
    suspend fun markRejected(id: String, error: String)

    @Query("UPDATE trip_events SET attempts = attempts + 1, lastError = :error WHERE id IN (:ids)")
    suspend fun registerFailedAttempt(ids: List<String>, error: String)

    @Query("DELETE FROM trip_events WHERE syncState != 'PENDING' AND photoPendingUpload = 0")
    suspend fun deleteNonPendingEvents()
}
