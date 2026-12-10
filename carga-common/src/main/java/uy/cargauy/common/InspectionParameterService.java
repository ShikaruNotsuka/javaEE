package uy.cargauy.common;

import jakarta.ejb.Local;
import java.math.BigDecimal;
import java.util.List;
import uy.cargauy.common.dto.InspectionParameterDto;
import uy.cargauy.common.dto.InspectionParameterUpdateDto;

@Local
public interface InspectionParameterService {

    String PARAM_DEFENSE_PERIOD_DAYS = "DEFENSE_PERIOD_DAYS";
    BigDecimal DEFAULT_DEFENSE_PERIOD_DAYS = BigDecimal.TEN;

    String PARAM_OVERWEIGHT_TOLERANCE_KG = InspectionDetectionService.PARAM_OVERWEIGHT_TOLERANCE_KG;
    String PARAM_ROUTE_DEVIATION_TOLERANCE_KM = "ROUTE_DEVIATION_TOLERANCE_KM";

    BigDecimal MIN_OVERWEIGHT_TOLERANCE_KG = BigDecimal.ZERO;
    BigDecimal MAX_OVERWEIGHT_TOLERANCE_KG = new BigDecimal("45000");

    BigDecimal MIN_ROUTE_DEVIATION_TOLERANCE_KM = BigDecimal.ZERO;
    BigDecimal MAX_ROUTE_DEVIATION_TOLERANCE_KM = new BigDecimal("571");

    List<InspectionParameterDto> listParameters(AuthenticatedUser caller);

    InspectionParameterDto getParameter(AuthenticatedUser caller, String key);

    InspectionParameterDto updateParameter(AuthenticatedUser caller, String key, InspectionParameterUpdateDto dto);
}
