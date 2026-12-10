package uy.cargauy.ejb;

import java.time.OffsetDateTime;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import uy.cargauy.common.AuthenticatedNode;
import uy.cargauy.common.NodeAuthException;
import uy.cargauy.common.NodeAuthFailure;
import uy.cargauy.common.NodeAuthService;
import uy.cargauy.common.NodeCredentials;
import uy.cargauy.entity.PeripheralNode;

@Stateless
public class NodeAuthBean implements NodeAuthService {

    @PersistenceContext(unitName = "cargaPU")
    private EntityManager entityManager;

    @Override
    public AuthenticatedNode authenticate(String credential) {
        // 1. Formato "<id>.<secreto>"
        NodeCredentials.Parsed parsed = NodeCredentials.parse(credential);
        if (parsed == null) {
            throw new NodeAuthException(NodeAuthFailure.MISSING_NODE_CREDENTIAL,
                    "Falta la credencial del nodo o no tiene el formato <id>.<secreto>.");
        }

        // 2. El nodo no existe o el secreto no coincide (no se dice cuál de los dos falló, a propósito)
        PeripheralNode node = entityManager.find(PeripheralNode.class, parsed.nodeId());
        if (node == null || !NodeCredentials.matches(parsed.secret(), node.getCredentialHash())) {
            throw new NodeAuthException(NodeAuthFailure.INVALID_NODE_CREDENTIAL, "Credencial de nodo inválida.");
        }

        // 3. El nodo no está activo (U3: el estado se lee de la base en cada pedido)
        if (!node.isActive()) {
            throw new NodeAuthException(NodeAuthFailure.NODE_DISABLED, "El nodo está desactivado.");
        }

        // 4. Se comunicó ahora
        node.setLastSeenAt(OffsetDateTime.now());

        return new AuthenticatedNode(
                node.getId(),
                node.getName(),
                node.getNodeType().name(),
                node.getVehicle() == null ? null : node.getVehicle().getId());
    }
    @Override
    public boolean ownsVehicle(Long nodeVehicleId, String licensePlate) {
        // Un GPS sin camión asignado no puede reportar ninguna posición
        if (nodeVehicleId == null || licensePlate == null || licensePlate.isBlank()) {
            return false;
        }
        Long count = entityManager.createQuery(
                "select count(v) from Vehicle v where v.id = :vehicleId and upper(trim(v.licensePlate)) = :plate",
                Long.class)
                .setParameter("vehicleId", nodeVehicleId)
                .setParameter("plate", licensePlate.trim().toUpperCase())
                .getSingleResult();
        return count == 1;    	
    }
}