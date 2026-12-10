package uy.cargauy.mobile.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import uy.cargauy.mobile.CargaUyApp

/** Trabajo de WorkManager que corre la sincronización cuando hay red, aunque la app esté cerrada. */
class SyncWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as CargaUyApp).container
        // M16: antes de sincronizar, confirmar que el chofer sigue habilitado. Si no, los
        // eventos quedan pendientes y la app avisa por qué (sin conexión se intenta igual).
        val access = container.authRepository.revalidateAccess()
        if (access.endsSession || access.blocksDriver) return Result.success()
        return when (container.eventSyncer.syncPending()) {
            EventSyncer.Outcome.DONE, EventSyncer.Outcome.STOPPED -> Result.success()
            EventSyncer.Outcome.RETRY -> Result.retry()
        }
    }
}
