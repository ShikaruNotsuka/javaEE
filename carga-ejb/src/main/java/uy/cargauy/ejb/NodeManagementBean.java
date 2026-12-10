package uy.cargauy.ejb;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import uy.cargauy.ejb.dto.NodeCreateDto;
import uy.cargauy.ejb.dto.NodeResponseDto;
import uy.cargauy.ejb.dto.NodeUpdateDto;
import uy.cargauy.entity.PeripheralNode;
import uy.cargauy.entity.PeripheralNodeType;
import uy.cargauy.entity.AuditLog;
import uy.cargauy.common.NodeCredentials;
import uy.cargauy.entity.Vehicle;

@Stateless
public class NodeManagementBean {

    @PersistenceContext(unitName = "cargaPU")
    private EntityManager em;

    public List<NodeResponseDto> findAllNodes() {
        List<PeripheralNode> nodes = em.createQuery("SELECT n FROM PeripheralNode n", PeripheralNode.class)
                .getResultList();
        return nodes.stream().map(this::toDtoWithoutCredential).collect(Collectors.toList());
    }

    public NodeResponseDto findNodeById(Long id) {
        PeripheralNode node = em.find(PeripheralNode.class, id);
        if (node == null) {
            return null;
        }
        return toDtoWithoutCredential(node);
    }

public NodeResponseDto createNode(NodeCreateDto dto, String adminUser) {
        PeripheralNode node = new PeripheralNode();
        node.setName(dto.getName());
        
        if (dto.getNodeType() != null) {
            PeripheralNodeType type = PeripheralNodeType.valueOf(dto.getNodeType());
            node.setNodeType(type);
            
            // Validación de vehículo para nodos TRACKING vs SCALE
            if (type == PeripheralNodeType.SCALE && dto.getVehicleId() != null) {
                throw new IllegalArgumentException("Un nodo de tipo SCALE no puede tener un vehículo asociado.");
            }
            if (type == PeripheralNodeType.TRACKING) {
                if (dto.getVehicleId() == null) {
                    throw new IllegalArgumentException("Un nodo de tipo TRACKING requiere un vehicleId asociado.");
                }
                Vehicle vehicle = em.find(Vehicle.class, dto.getVehicleId());
                if (vehicle == null) {
                    throw new IllegalArgumentException("No existe un vehículo con ID: " + dto.getVehicleId());
                }
                node.setVehicle(vehicle);
            }
        }
        
        node.setBaseUrl(dto.getBaseUrl());
        node.setActive(true);

        em.persist(node);
        em.flush();

        String secret = NodeCredentials.newSecret();
        node.setCredentialHash(NodeCredentials.hash(secret));
        node.setCredentialUpdatedAt(OffsetDateTime.now());
        String rawCredential = NodeCredentials.format(node.getId(), secret);

        logAudit(adminUser, "NODE_CREATED", "Nodo creado con ID: " + node.getId() + ", tipo: " + node.getNodeType());

        NodeResponseDto response = toDtoWithoutCredential(node);
        response.setPlainCredential(rawCredential);
        return response;
    }

public NodeResponseDto updateNode(Long id, NodeUpdateDto dto, String adminUser) {
        PeripheralNode node = em.find(PeripheralNode.class, id);
        if (node == null) {
            return null;
        }

        if (dto.getName() != null) node.setName(dto.getName());
        if (dto.getBaseUrl() != null) node.setBaseUrl(dto.getBaseUrl());
        if (dto.getActive() != null) node.setActive(dto.getActive());

        if (dto.getVehicleId() != null) {
            if (node.getNodeType() != PeripheralNodeType.TRACKING) {
                throw new IllegalArgumentException("Solo se admite vehicleId en nodos de tipo TRACKING.");
            }
            Vehicle vehicle = em.find(Vehicle.class, dto.getVehicleId());
            if (vehicle == null) {
                throw new IllegalArgumentException("No existe un vehículo con ID: " + dto.getVehicleId());
            }
            node.setVehicle(vehicle);
        }

        em.merge(node);

        logAudit(adminUser, "NODE_UPDATED", "Nodo actualizado con ID: " + id);

        return toDtoWithoutCredential(node);
    }

    public boolean setNodeActiveStatus(Long id, boolean active, String adminUser) {
        PeripheralNode node = em.find(PeripheralNode.class, id);
        if (node == null) {
            return false;
        }

        node.setActive(active);
        em.merge(node);

        String eventType = active ? "NODE_ACTIVATED" : "NODE_DEACTIVATED";
        logAudit(adminUser, eventType, "Estado del nodo ID " + id + " cambiado a active=" + active);

        return true;
    }

	public NodeResponseDto rotateCredential(Long id, String adminUser) {
        PeripheralNode node = em.find(PeripheralNode.class, id);
        if (node == null) {
            return null;
        }

        String secret = NodeCredentials.newSecret();
        node.setCredentialHash(NodeCredentials.hash(secret));
        node.setCredentialUpdatedAt(OffsetDateTime.now());
        String rawCredential = NodeCredentials.format(node.getId(), secret);
        em.merge(node);

        logAudit(adminUser, "NODE_CREDENTIAL_ROTATED", "Credenciales rotadas para el nodo ID: " + id);

        NodeResponseDto response = toDtoWithoutCredential(node);
        response.setPlainCredential(rawCredential);
        return response;
    }

    private NodeResponseDto toDtoWithoutCredential(PeripheralNode node) {
        NodeResponseDto dto = new NodeResponseDto();
        dto.setId(node.getId());
        dto.setName(node.getName());
        dto.setNodeType(node.getNodeType() != null ? node.getNodeType().name() : null);
        dto.setBaseUrl(node.getBaseUrl());
        dto.setActive(node.isActive());
        dto.setVehicleId(node.getVehicle() != null ? node.getVehicle().getId() : null);
        dto.setLastSeenAt(node.getLastSeenAt() != null ? node.getLastSeenAt().toString() : null);
        dto.setPlainCredential(null);
        return dto;
    }

    /**
     * Obtiene los viajes activos en tiempo real con su ruta esperada (OSRM) e historial de posiciones GPS
     * para visualización en el panel de nodos (Leaflet).
     */
    public List<Map<String, Object>> findActiveTripsForNodesView() {
        List<?> rows = em.createNativeQuery("""
                with trip_state as (
                    select trip_id,
                           min(event_at) filter (where event_type = 'TRIP_START') as started_at,
                           min(event_at) filter (where event_type = 'TRIP_END') as finished_at
                    from trip_event
                    where event_type in ('TRIP_START', 'TRIP_END')
                    group by trip_id
                )
                select t.id,
                       v.id as vehicle_id,
                       v.license_plate,
                       c.trade_name,
                       g.origin,
                       g.destination,
                       g.origin_lat,
                       g.origin_lon,
                       g.destination_lat,
                       g.destination_lon,
                       tr.polyline,
                       s.started_at,
                       pn.id as node_id,
                       pn.name as node_name
                from trip t
                join trip_state s on s.trip_id = t.id
                join vehicle v on v.id = t.vehicle_id
                join company c on c.id = v.company_id
                join guide g on g.id = t.guide_id
                left join trip_route tr on tr.trip_id = t.id
                left join peripheral_node pn on pn.vehicle_id = v.id and pn.node_type = 'TRACKING'
                where s.started_at is not null and s.finished_at is null
                order by s.started_at desc, t.id desc
                """).getResultList();

        List<Map<String, Object>> result = new ArrayList<>();
        for (Object rawRow : rows) {
            Object[] r = (Object[]) rawRow;
            Long tripId = r[0] != null ? ((Number) r[0]).longValue() : null;
            Long vehicleId = r[1] != null ? ((Number) r[1]).longValue() : null;

            List<?> posRows = em.createNativeQuery("""
                    select p.id, p.peripheral_node_id, n.name, p.latitude, p.longitude, p.recorded_at
                    from tracking_position p
                    left join peripheral_node n on n.id = p.peripheral_node_id
                    where (p.trip_id = ?1 or (p.trip_id is null and p.vehicle_id = ?2))
                    order by p.recorded_at asc, p.id asc
                    """)
                    .setParameter(1, tripId)
                    .setParameter(2, vehicleId)
                    .getResultList();

            List<Map<String, Object>> positions = new ArrayList<>();
            for (Object rawPos : posRows) {
                Object[] pr = (Object[]) rawPos;
                Map<String, Object> posMap = new LinkedHashMap<>();
                posMap.put("id", pr[0] != null ? ((Number) pr[0]).longValue() : null);
                posMap.put("nodeId", pr[1] != null ? ((Number) pr[1]).longValue() : null);
                posMap.put("nodeName", pr[2] != null ? pr[2].toString() : null);
                posMap.put("latitude", pr[3] != null ? ((Number) pr[3]).doubleValue() : null);
                posMap.put("longitude", pr[4] != null ? ((Number) pr[4]).doubleValue() : null);
                posMap.put("recordedAt", formatTime(pr[5]));
                positions.add(posMap);
            }

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("tripId", tripId);
            item.put("vehicleId", vehicleId);
            item.put("licensePlate", r[2] != null ? r[2].toString() : null);
            item.put("companyName", r[3] != null ? r[3].toString() : null);
            item.put("origin", r[4] != null ? r[4].toString() : null);
            item.put("destination", r[5] != null ? r[5].toString() : null);
            item.put("originLat", r[6] != null ? ((Number) r[6]).doubleValue() : null);
            item.put("originLon", r[7] != null ? ((Number) r[7]).doubleValue() : null);
            item.put("destinationLat", r[8] != null ? ((Number) r[8]).doubleValue() : null);
            item.put("destinationLon", r[9] != null ? ((Number) r[9]).doubleValue() : null);
            item.put("routePolyline", r[10] != null ? r[10].toString() : null);
            item.put("startedAt", formatTime(r[11]));
            item.put("nodeId", r[12] != null ? ((Number) r[12]).longValue() : null);
            item.put("nodeName", r[13] != null ? r[13].toString() : null);
            item.put("positions", positions);
            item.put("lastPosition", positions.isEmpty() ? null : positions.get(positions.size() - 1));
            result.add(item);
        }
        return result;
    }

    private static String formatTime(Object value) {
        if (value == null) return null;
        if (value instanceof OffsetDateTime dt) return dt.toString();
        if (value instanceof Timestamp ts) return ts.toInstant().atOffset(ZoneOffset.UTC).toString();
        if (value instanceof Instant inst) return inst.atOffset(ZoneOffset.UTC).toString();
        return value.toString();
    }

    
    /**
     * Registra la acción en audit_log con la misma entidad que usa el resto del sistema.
     * Sin SQL nativo ni try/catch: un error de la base aborta la transacción en PostgreSQL,
     * así que si la auditoría falla, la operación tiene que fallar con ella (y no dejar un 500 confuso después).
     */
    private void logAudit(String username, String actionType, String details) {
        String performedBy = (username == null || username.isBlank()) ? "system" : username;
        em.persist(new AuditLog(actionType, "PERIPHERAL_NODE", null, performedBy, details));
    }
}
