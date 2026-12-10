package uy.cargauy.common;

import uy.cargauy.common.dto.MonitoringTripDto;

public interface MonitoringService {
    MonitoringTripDto.Page list(AuthenticatedUser user, String status, String companyId,
            String from, String to, String page, String size);
    MonitoringTripDto.Detail detail(AuthenticatedUser user, Long tripId);
}
