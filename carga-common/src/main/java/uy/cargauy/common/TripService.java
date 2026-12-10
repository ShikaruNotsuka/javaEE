package uy.cargauy.common;

import java.util.List;

import jakarta.ejb.Local;
import uy.cargauy.common.dto.TripDto;
import uy.cargauy.common.dto.TripCreateDto;
import uy.cargauy.common.dto.EventItemDto; 

@Local
public interface TripService {
    List<TripDto> list(AuthenticatedUser user);
    TripDto create (AuthenticatedUser user, TripCreateDto trip);
    List<TripDto.DriverRef> listDrivers (AuthenticatedUser user);
    List<EventItemDto> getTripEventsForCompanyResponsible(Long responsibleUserId, Long tripId);
}
