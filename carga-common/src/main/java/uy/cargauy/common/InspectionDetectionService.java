package uy.cargauy.common;

import jakarta.ejb.Local;
import java.util.List;
import java.util.UUID;
import uy.cargauy.common.dto.InspectionCaseDto;

@Local
public interface InspectionDetectionService {

    String CASE_TYPE_OVERWEIGHT = "OVERWEIGHT";
    String CASE_TYPE_EXPIRED_PERMIT = "EXPIRED_PERMIT";
    String CASE_TYPE_UNDECLARED_TRIP = "UNDECLARED_TRIP";
    String CASE_TYPE_ROUTE_DEVIATION = "ROUTE_DEVIATION";

    String PARAM_OVERWEIGHT_TOLERANCE_KG = "OVERWEIGHT_TOLERANCE_KG";
    String PARAM_ROUTE_DEVIATION_TOLERANCE_KM = "ROUTE_DEVIATION_TOLERANCE_KM";

    /**
     * Evalúa sincrónicamente un pesaje registrado contra las tres reglas de
     * fiscalización automática:
     * <ul>
     *   <li>CU-08: Exceso de carga ({@code OVERWEIGHT})</li>
     *   <li>CU-09: Vehículo sin habilitación o ITV vigente ({@code EXPIRED_PERMIT})</li>
     *   <li>CU-10: Viaje sin guía ({@code UNDECLARED_TRIP})</li>
     * </ul>
     * Es idempotente: reprocesar el mismo pesaje no duplica casos ni acciones.
     */
    List<InspectionCaseDto> evaluateWeighing(AuthenticatedUser caller, Long weighingId);

    /**
     * Dispara de forma asincrónica la evaluación de un pesaje recién guardado
     * (R005, CU-08, CU-09 y CU-10), sin bloquear la recepción del pesaje en CU-07.
     */
    void evaluateWeighingAsync(Long weighingId);

    /**
     * Evalúa sincrónicamente una posición de tracking registrada contra:
     * <ul>
     *   <li>CU-09: Vehículo sin habilitación o ITV vigente ({@code EXPIRED_PERMIT})</li>
     *   <li>CU-10: Viaje sin guía ({@code UNDECLARED_TRIP})</li>
     * </ul>
     * Es idempotente ante reprocesamiento.
     */
    List<InspectionCaseDto> evaluateTrackingPosition(AuthenticatedUser caller, Long trackingPositionId);

    /**
     * Dispara de forma asincrónica la evaluación de una posición de tracking recién
     * recibida (R005, CU-09 y CU-10).
     */
    void evaluateTrackingPositionAsync(Long trackingPositionId);

    /**
     * Evalúa sincrónicamente un evento de viaje del chofer contra:
     * <ul>
     *   <li>CU-09: Vehículo sin habilitación o ITV vigente ({@code EXPIRED_PERMIT})</li>
     * </ul>
     * Es idempotente ante reprocesamiento.
     */
    List<InspectionCaseDto> evaluateTripEvent(AuthenticatedUser caller, UUID tripEventId);

    /**
     * Dispara de forma asincrónica la evaluación de un evento de viaje recién
     * registrado por el chofer (R005, CU-09).
     */
    void evaluateTripEventAsync(UUID tripEventId);

    /**
     * Ejecuta el motor de detección automática sobre todos los pesajes, posiciones
     * de tracking y eventos de viaje registrados en la base de datos.
     * Gracias a las claves de deduplicación ({@code dedup_key}), puede invocarse
     * múltiples veces (por ejemplo, tras correr el script de datos de prueba F1)
     * sin duplicar ningún caso ni acción.
     */
    List<InspectionCaseDto> evaluateAllPending(AuthenticatedUser caller);
}
