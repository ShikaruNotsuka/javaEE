package uy.cargauy.mobile

import android.app.Application
import uy.cargauy.mobile.di.AppContainer

class CargaUyApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Si quedaron eventos pendientes de una ejecución anterior, se envían cuando haya red.
        container.syncScheduler.scheduleSync()
    }
}
