package uy.cargauy.mobile.sync

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import uy.cargauy.mobile.data.model.SyncStatus

/** Último estado de la sincronización, persistido para que sobreviva a reinicios de la app. */
interface SyncStatusStore {
    val status: StateFlow<SyncStatus>
    fun set(status: SyncStatus)
}

class SharedPrefsSyncStatusStore(context: Context) : SyncStatusStore {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _status = MutableStateFlow(read())
    override val status: StateFlow<SyncStatus> = _status.asStateFlow()

    override fun set(status: SyncStatus) {
        prefs.edit().putString(KEY, status.name).apply()
        _status.value = status
    }

    private fun read(): SyncStatus =
        prefs.getString(KEY, null)
            ?.let { name -> SyncStatus.entries.firstOrNull { it.name == name } }
            ?: SyncStatus.OK

    private companion object {
        const val PREFS = "carga_sync"
        const val KEY = "sync_status"
    }
}

class InMemorySyncStatusStore(initial: SyncStatus = SyncStatus.OK) : SyncStatusStore {
    private val _status = MutableStateFlow(initial)
    override val status: StateFlow<SyncStatus> = _status.asStateFlow()

    override fun set(status: SyncStatus) {
        _status.value = status
    }
}
