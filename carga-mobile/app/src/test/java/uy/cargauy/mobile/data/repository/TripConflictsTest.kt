package uy.cargauy.mobile.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TripConflictsTest {

    private val local = TripSnapshot(101L, "Puerto de Montevideo", "Planta Durazno", "Forestal", "2026-10-19", "ATP 1234")

    @Test
    fun `sin viaje local no hay aviso`() {
        assertNull(TripConflicts.detect(null, local, pendingForLocal = 0))
        assertNull(TripConflicts.detect(null, null, pendingForLocal = 0))
    }

    @Test
    fun `mismo viaje con los mismos datos no hay aviso`() {
        assertNull(TripConflicts.detect(local, local.copy(), pendingForLocal = 3))
    }

    @Test
    fun `datos cambiados por la empresa avisan que el viaje cambio`() {
        assertEquals(TripNotice.Modified, TripConflicts.detect(local, local.copy(destination = "Fray Bentos"), pendingForLocal = 0))
        assertEquals(TripNotice.Modified, TripConflicts.detect(local, local.copy(vehicle = "OTR 0001"), pendingForLocal = 0))
    }

    @Test
    fun `otro viaje avisa la reasignacion con los pendientes del anterior`() {
        assertEquals(
            TripNotice.Reassigned(pendingForPrevious = 2),
            TripConflicts.detect(local, local.copy(tripId = 202L), pendingForLocal = 2)
        )
    }

    @Test
    fun `sin viaje en el servidor avisa solo si quedaron pendientes`() {
        assertEquals(TripNotice.Unassigned(pending = 1), TripConflicts.detect(local, null, pendingForLocal = 1))
        assertNull(TripConflicts.detect(local, null, pendingForLocal = 0))
    }
}
