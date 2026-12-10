package uy.cargauy.common;

import jakarta.ejb.Local;
import java.util.List;
import uy.cargauy.common.dto.InspectionCaseCreateDto;
import uy.cargauy.common.dto.InspectionCaseDto;

@Local
public interface InspectionCaseService {

    /**
     * Registra un caso de fiscalización de forma idempotente: si ya existe un caso
     * con la misma clave de deduplicación ({@code dedupKey}), devuelve el caso
     * existente sin duplicarlo ni volver a generar acción.
     * Cuando el caso es nuevo, registra además la acción inicial en
     * {@code inspection_case_action} (pista de auditoría de solo agregado).
     *
     * @param actor usuario que origina el caso, o {@code null} si lo origina
     *              una detección automática del sistema.
     * @param data  datos del caso a crear.
     * @return el caso creado o el existente si {@code dedupKey} ya fue procesada.
     */
    InspectionCaseDto createOrGetCase(AuthenticatedUser actor, InspectionCaseCreateDto data);

    /**
     * Lista los casos de fiscalización, con filtros opcionales por estado, tipo de
     * caso o vehículo.
     */
    List<InspectionCaseDto> listCases(AuthenticatedUser caller, String status, String caseType, Long vehicleId);

    /**
     * Obtiene el detalle de un caso de fiscalización incluyendo su historial
     * inmutable de acciones ({@code inspection_case_action}).
     */
    InspectionCaseDto getCase(AuthenticatedUser caller, Long caseId);

    /**
     * CU-20 2.D: casos de fiscalización de los vehículos de una empresa, del más
     * reciente al más antiguo. Solo funcionario o autoridad.
     */
    List<InspectionCaseDto> listCasesForCompany(AuthenticatedUser caller, Long companyId);

    /**
     * CU-23: confirma un caso de fiscalización como infracción (estado CONFIRMED),
     * registrando la resolución en {@code inspection_resolution} y la acción en
     * {@code inspection_case_action}. Solo funcionario (OFFICIAL).
     * Si el caso ya fue resuelto, lanza conflicto 409 {@code CASE_ALREADY_RESOLVED}.
     */
    InspectionCaseDto submitDefense(AuthenticatedUser caller, Long caseId, String content);

    InspectionCaseDto confirmCase(AuthenticatedUser caller, Long caseId, String reason);

    /**
     * CU-23: desestima un caso de fiscalización (estado DISMISSED),
     * registrando la resolución en {@code inspection_resolution} y la acción en
     * {@code inspection_case_action}. Solo funcionario (OFFICIAL).
     * Si el caso ya fue resuelto, lanza conflicto 409 {@code CASE_ALREADY_RESOLVED}.
     */
    InspectionCaseDto dismissCase(AuthenticatedUser caller, Long caseId, String reason);
}
