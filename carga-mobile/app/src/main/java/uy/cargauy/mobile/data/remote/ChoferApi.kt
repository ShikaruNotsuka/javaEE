package uy.cargauy.mobile.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

/**
 * Endpoints del chofer en el componente central. Devuelven [Response] para poder distinguir
 * 204 (sin viaje), 401 (volver a iniciar sesión) y 403 (sin permiso).
 */
interface ChoferApi {

    @GET("chofer/viaje-asignado")
    suspend fun getAssignedTrip(): Response<AssignedTripDto>

    @POST("chofer/eventos")
    suspend fun sendEvents(@Body request: EventBatchRequest): Response<EventBatchResponse>
}
