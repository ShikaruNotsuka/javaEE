package uy.cargauy.mobile.di

import android.content.Context
import uy.cargauy.mobile.BuildConfig
import uy.cargauy.mobile.data.auth.AccessState
import uy.cargauy.mobile.data.auth.AuthRepository
import uy.cargauy.mobile.data.auth.EncryptedTokenStore
import uy.cargauy.mobile.data.auth.TokenStore
import uy.cargauy.mobile.data.local.CargaDatabase
import uy.cargauy.mobile.data.remote.ApiFactory
import uy.cargauy.mobile.data.remote.AuthApi
import uy.cargauy.mobile.data.remote.ChoferApi
import uy.cargauy.mobile.data.remote.FakeChoferApi
import uy.cargauy.mobile.data.repository.RoomTripRepository
import uy.cargauy.mobile.data.repository.TripRepository
import uy.cargauy.mobile.sync.EventSyncScheduler
import uy.cargauy.mobile.sync.EventSyncer
import uy.cargauy.mobile.sync.SharedPrefsSyncStatusStore
import uy.cargauy.mobile.sync.SyncStatusStore
import uy.cargauy.mobile.sync.WorkManagerEventSyncScheduler

/** Inyección de dependencias manual: un único lugar donde se arman las piezas de la app. */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    val tokenStore: TokenStore = EncryptedTokenStore(appContext)

    val syncStatusStore: SyncStatusStore = SharedPrefsSyncStatusStore(appContext)

    val accessState = AccessState()

    val database: CargaDatabase by lazy { CargaDatabase.build(appContext) }

    val authApi: AuthApi by lazy {
        ApiFactory.createAuthApi(BuildConfig.API_BASE_URL, tokenStore, accessState)
    }

    val authRepository: AuthRepository by lazy {
        AuthRepository(
            authApi = authApi,
            tokenStore = tokenStore,
            syncStatusStore = syncStatusStore,
            accessState = accessState,
            allowOfflineDemoFallback = BuildConfig.USE_FAKE_API
        )
    }

    val choferApi: ChoferApi by lazy {
        if (BuildConfig.USE_FAKE_API) {
            FakeChoferApi(FakeChoferApi.Behavior.fromName(BuildConfig.FAKE_API_BEHAVIOR))
        } else {
            ApiFactory.createChoferApi(BuildConfig.API_BASE_URL, tokenStore, accessState)
        }
    }

    val syncScheduler: EventSyncScheduler by lazy { WorkManagerEventSyncScheduler(appContext) }

    val eventSyncer: EventSyncer by lazy {
        EventSyncer(
            api = choferApi,
            eventDao = database.tripEventDao(),
            statusStore = syncStatusStore,
            tripDao = database.tripDao()
        )
    }

    val tripRepository: TripRepository by lazy {
        RoomTripRepository(database, choferApi, syncScheduler, syncStatusStore)
    }
}
