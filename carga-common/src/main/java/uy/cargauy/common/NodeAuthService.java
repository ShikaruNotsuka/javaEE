package uy.cargauy.common;

import jakarta.ejb.Local;

@Local
public interface NodeAuthService {

    /**
     * Valida "<id>.<secreto>" contra la base y actualiza last_seen_at.
     * @throws NodeAuthException si falta, es inválida o el nodo está desactivado
     */
    AuthenticatedNode authenticate(String credential);
    
    boolean ownsVehicle(Long nodeVehicleId, String licensePlate);
}