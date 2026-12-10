package uy.cargauy.mobile.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import uy.cargauy.mobile.data.model.AssignedTrip
import uy.cargauy.mobile.data.model.SyncState
import uy.cargauy.mobile.data.model.TripEventRecord
import uy.cargauy.mobile.data.model.TripEventType
import uy.cargauy.mobile.data.model.TripStatus

class EventValidatorTest {

    private val trip = AssignedTrip(
        tripId = 1L,
        guideId = 10L,
        origin = "Montevideo",
        destination = "Durazno",
        clientIndustry = "Forestal",
        cargoVolume = 20.0,
        guideAt = "2026-10-19T08:30:00-03:00",
        licensePlate = "ATP 1234",
        vehicleModel = "Scania R450",
        status = TripStatus.ASSIGNED,
        loadCapacity = 30.0
    )

    private fun event(type: TripEventType, volume: Double? = null, state: SyncState = SyncState.PENDING) =
        TripEventRecord(tripId = trip.tripId, type = type, eventAt = "2026-10-19T09:00:00-03:00", volume = volume, syncState = state)

    private val started = listOf(event(TripEventType.TRIP_START))

    @Test
    fun `sin viaje asignado no se registra nada`() {
        assertNotNull(EventValidator.validate(null, emptyList(), TripEventType.TRIP_START, null, null))
    }

    @Test
    fun `iniciar un viaje asignado es valido`() {
        assertNull(EventValidator.validate(trip, emptyList(), TripEventType.TRIP_START, null, null))
    }

    @Test
    fun `no se puede iniciar dos veces`() {
        assertNotNull(EventValidator.validate(trip, started, TripEventType.TRIP_START, null, null))
    }

    @Test
    fun `no se puede registrar nada antes de iniciar`() {
        assertNotNull(EventValidator.validate(trip, emptyList(), TripEventType.TRIP_END, null, null))
        assertNotNull(EventValidator.validate(trip, emptyList(), TripEventType.PARTIAL_LOAD, 1.0, null))
    }

    @Test
    fun `no se puede registrar nada despues de finalizar`() {
        val finished = started + event(TripEventType.TRIP_END)
        assertNotNull(EventValidator.validate(trip, finished, TripEventType.INCIDENT, null, "Pinchazo"))
    }

    @Test
    fun `un evento rechazado por el servidor no cuenta`() {
        val rejectedStart = listOf(event(TripEventType.TRIP_START, state = SyncState.REJECTED))
        assertNull(EventValidator.validate(trip, rejectedStart, TripEventType.TRIP_START, null, null))
    }

    @Test
    fun `carga y descarga parcial requieren volumen mayor a cero`() {
        assertNotNull(EventValidator.validate(trip, started, TripEventType.PARTIAL_LOAD, null, null))
        assertNotNull(EventValidator.validate(trip, started, TripEventType.PARTIAL_UNLOAD, 0.0, null))
    }

    @Test
    fun `la carga no puede superar la capacidad del vehiculo`() {
        // Lleva 20 t de 30: puede cargar 10 pero no 10.5
        assertNull(EventValidator.validate(trip, started, TripEventType.PARTIAL_LOAD, 10.0, null))
        assertNotNull(EventValidator.validate(trip, started, TripEventType.PARTIAL_LOAD, 10.5, null))
    }

    @Test
    fun `no se puede descargar mas de lo que lleva`() {
        val afterUnload = started + event(TripEventType.PARTIAL_UNLOAD, volume = 15.0)
        // Lleva 20 - 15 = 5 t
        assertNull(EventValidator.validate(trip, afterUnload, TripEventType.PARTIAL_UNLOAD, 5.0, null))
        assertNotNull(EventValidator.validate(trip, afterUnload, TripEventType.PARTIAL_UNLOAD, 5.1, null))
    }

    @Test
    fun `eventos ya enviados (SENT) no se vuelven a sumar al cargoVolume actualizado del servidor`() {
        // El servidor ya actualizó cargoVolume de 20 a 25 tras procesar un PARTIAL_LOAD(5.0) marcado SENT
        val updatedTrip = trip.copy(cargoVolume = 25.0, status = TripStatus.IN_PROGRESS)
        val sentEvents = listOf(
            event(TripEventType.TRIP_START, state = SyncState.SENT),
            event(TripEventType.PARTIAL_LOAD, volume = 5.0, state = SyncState.SENT)
        )
        assertEquals(25.0, EventValidator.currentOnBoardVolume(updatedTrip, sentEvents), 0.001)
        // Como lleva 25 t de 30 t (y no 30 t duplicadas), todavía puede cargar 5 t más
        assertNull(EventValidator.validate(updatedTrip, sentEvents, TripEventType.PARTIAL_LOAD, 5.0, null))
        assertNotNull(EventValidator.validate(updatedTrip, sentEvents, TripEventType.PARTIAL_LOAD, 5.5, null))
    }

    @Test
    fun `un incidente requiere descripcion`() {
        assertNotNull(EventValidator.validate(trip, started, TripEventType.INCIDENT, null, "   "))
        assertNull(EventValidator.validate(trip, started, TripEventType.INCIDENT, null, "Pinchazo en Ruta 5"))
    }

    @Test
    fun `iniciar y finalizar cambian el estado del viaje`() {
        assertEquals(TripStatus.IN_PROGRESS, EventValidator.nextStatus(TripStatus.ASSIGNED, TripEventType.TRIP_START))
        assertEquals(TripStatus.COMPLETED, EventValidator.nextStatus(TripStatus.IN_PROGRESS, TripEventType.TRIP_END))
        assertEquals(TripStatus.IN_PROGRESS, EventValidator.nextStatus(TripStatus.IN_PROGRESS, TripEventType.INCIDENT))
    }
}
