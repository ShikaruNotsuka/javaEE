package uy.cargauy.common;

import jakarta.ejb.Local;
import java.util.List;
import uy.cargauy.common.dto.InspectionVehicleDto;

@Local
public interface InspectionVehicleService {

    List<InspectionVehicleDto> listVehicles(AuthenticatedUser caller, Long companyId, String sort);
}
