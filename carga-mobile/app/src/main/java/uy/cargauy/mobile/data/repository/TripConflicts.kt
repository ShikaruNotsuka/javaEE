package uy.cargauy.mobile.data.repository

/**
 * Cambios del viaje en el servidor mientras el chofer tenía datos locales (M10).
 * Se detectan al actualizar el viaje y se muestran en "Mi viaje".
 */
sealed interface TripNotice {
    /** La empresa le asignó otro viaje. [pendingForPrevious]: eventos del viaje anterior sin enviar. */
    data class Reassigned(val pendingForPrevious: Int) : TripNotice

    /** El viaje ya no está asignado al chofer (cancelado o reasignado a otro chofer). */
    data class Unassigned(val pending: Int) : TripNotice

    /** La empresa modificó datos del viaje (origen, destino, rubro, fecha o vehículo). */
    data object Modified : TripNotice
}

/**
 * Datos del viaje que solo cambia la empresa. No se usa la `version` del servidor porque también
 * sube con cada evento del propio chofer, ni el volumen, que cambia con las cargas y descargas.
 */
data class TripSnapshot(
    val tripId: Long,
    val origin: String = "",
    val destination: String = "",
    val clientIndustry: String = "",
    val guideAt: String = "",
    val vehicle: String = ""
)

/**
 * Política de conflictos (M10):
 * - Viaje reasignado: el viaje nuevo pasa a ser el actual; los eventos pendientes del anterior se
 *   intentan enviar igual y, si el servidor responde que ya no es del chofer, quedan rechazados.
 * - Viaje cancelado o asignado a otro chofer: se conserva localmente mientras tenga eventos sin
 *   enviar, pero ya no se pueden registrar eventos nuevos en él.
 * - Viaje modificado: se toman los datos del servidor; si hay eventos sin enviar, se conserva el
 *   estado local hasta que el servidor los reciba.
 */
object TripConflicts {

    fun detect(local: TripSnapshot?, remote: TripSnapshot?, pendingForLocal: Int): TripNotice? = when {
        local == null -> null
        remote == null -> TripNotice.Unassigned(pendingForLocal).takeIf { pendingForLocal > 0 }
        remote.tripId != local.tripId -> TripNotice.Reassigned(pendingForLocal)
        remote != local -> TripNotice.Modified
        else -> null
    }
}
