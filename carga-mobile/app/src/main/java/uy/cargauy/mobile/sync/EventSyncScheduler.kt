package uy.cargauy.mobile.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * Punto de entrada para la sincronización de eventos pendientes hacia el componente central.
 */
interface EventSyncScheduler {
    fun scheduleSync()
}

object NoOpEventSyncScheduler : EventSyncScheduler {
    override fun scheduleSync() = Unit
}

/**
 * Encola un [SyncWorker] que espera a que haya red.
 * Usa [ExistingWorkPolicy.APPEND_OR_REPLACE] para evitar la condición de carrera de `KEEP`:
 * si un evento nuevo se registra justo cuando el worker en curso ya leyó el último lote y está
 * por terminar, `APPEND_OR_REPLACE` encadena una nueva pasada inmediatamente después (sin correr
 * dos workers en paralelo) o reemplaza la cadena si la anterior había fallado/detenido.
 */
class WorkManagerEventSyncScheduler(private val context: Context) : EventSyncScheduler {

    override fun scheduleSync() {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    private companion object {
        const val UNIQUE_WORK_NAME = "carga-event-sync"
        const val BACKOFF_SECONDS = 30L
    }
}
