package uy.cargauy.common;

import java.util.List;

import jakarta.ejb.Local;
import uy.cargauy.common.dto.VehicleDto;

@Local
public interface VehicleService {

    List<VehicleDto> list(AuthenticatedUser user);

    VehicleDto create(AuthenticatedUser user, VehicleDto data);

    VehicleDto update(AuthenticatedUser user, Long vehicleId, VehicleDto data);

    void delete(AuthenticatedUser user, Long vehicleId);
}