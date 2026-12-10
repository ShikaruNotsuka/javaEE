package uy.cargauy.ejb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import uy.cargauy.common.AuthenticatedNode;
import uy.cargauy.common.NodeAuthException;
import uy.cargauy.common.NodeAuthFailure;
import uy.cargauy.common.NodeCredentials;
import uy.cargauy.entity.PeripheralNode;
import uy.cargauy.entity.PeripheralNodeType;
import uy.cargauy.entity.Vehicle;

/**
 * CU-14: tests de NodeAuthBean, sin WildFly (docs/decision-nodos.md, sección 3.3).
 * La "base" son los mapas nodes y vehiclePlates, que consulta un EntityManager de mentira.
 */
class NodeAuthBeanTest {

    private static final String GPS_SECRET = NodeCredentials.newSecret();
    private static final String SCALE_SECRET = NodeCredentials.newSecret();

    /** Nodos y vehículos tal como están en la base. */
    private final Map<Long, PeripheralNode> nodes = new HashMap<>();
    private final Map<Long, String> vehiclePlates = new HashMap<>();

    private NodeAuthBean bean;
    private PeripheralNode gps;
    private PeripheralNode scale;

    @BeforeEach
    void setUp() {
        nodes.clear();
        vehiclePlates.clear();
        vehiclePlates.put(7L, "ATP 1234");
        vehiclePlates.put(8L, "SBC 9999");

        gps = node(101L, PeripheralNodeType.TRACKING, GPS_SECRET, true, 7L);
        scale = node(201L, PeripheralNodeType.SCALE, SCALE_SECRET, true, null);

        bean = new NodeAuthBean();
        inject(bean, "entityManager", entityManager());
    }

    // ------------------------------------------------------------------
    // authenticate
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Credencial correcta: devuelve el nodo con su vehículo y actualiza last_seen_at")
    void validCredential() {
        OffsetDateTime before = OffsetDateTime.now();

        AuthenticatedNode result = bean.authenticate(NodeCredentials.format(101, GPS_SECRET));

        assertEquals(101L, result.id());
        assertEquals("Nodo 101", result.name());
        assertEquals("TRACKING", result.nodeType());
        assertEquals(7L, result.vehicleId());
        assertNotNull(gps.getLastSeenAt());
        assertFalse(gps.getLastSeenAt().isBefore(before));
    }

    @Test
    @DisplayName("Una balanza no tiene vehículo: vehicleId es null")
    void scaleHasNoVehicle() {
        AuthenticatedNode result = bean.authenticate(NodeCredentials.format(201, SCALE_SECRET));

        assertEquals("SCALE", result.nodeType());
        assertNull(result.vehicleId());
    }

    @Test
    @DisplayName("Credencial ausente o sin el formato <id>.<secreto> -> MISSING_NODE_CREDENTIAL")
    void missingOrMalformed() {
        assertFailure(NodeAuthFailure.MISSING_NODE_CREDENTIAL, null);
        assertFailure(NodeAuthFailure.MISSING_NODE_CREDENTIAL, "");
        assertFailure(NodeAuthFailure.MISSING_NODE_CREDENTIAL, "sin-punto");
        assertFailure(NodeAuthFailure.MISSING_NODE_CREDENTIAL, "abc." + GPS_SECRET);
    }

    @Test
    @DisplayName("Nodo inexistente -> INVALID_NODE_CREDENTIAL")
    void unknownNode() {
        assertFailure(NodeAuthFailure.INVALID_NODE_CREDENTIAL, NodeCredentials.format(999, GPS_SECRET));
    }

    @Test
    @DisplayName("Secreto incorrecto -> INVALID_NODE_CREDENTIAL, y no actualiza last_seen_at")
    void wrongSecret() {
        assertFailure(NodeAuthFailure.INVALID_NODE_CREDENTIAL, NodeCredentials.format(101, NodeCredentials.newSecret()));
        assertNull(gps.getLastSeenAt());
    }

    @Test
    @DisplayName("El secreto de otro nodo no sirve")
    void secretOfAnotherNode() {
        assertFailure(NodeAuthFailure.INVALID_NODE_CREDENTIAL, NodeCredentials.format(101, SCALE_SECRET));
    }

    @Test
    @DisplayName("Nodo sin credencial generada -> INVALID_NODE_CREDENTIAL")
    void nodeWithoutCredential() {
        node(102L, PeripheralNodeType.TRACKING, null, true, 8L);

        assertFailure(NodeAuthFailure.INVALID_NODE_CREDENTIAL, NodeCredentials.format(102, GPS_SECRET));
    }

    @Test
    @DisplayName("Inexistente y secreto incorrecto dan el mismo mensaje: no se revela qué ids existen")
    void sameMessageForUnknownAndWrongSecret() {
        String unknown = assertFailure(NodeAuthFailure.INVALID_NODE_CREDENTIAL,
                NodeCredentials.format(999, GPS_SECRET)).getMessage();
        String wrong = assertFailure(NodeAuthFailure.INVALID_NODE_CREDENTIAL,
                NodeCredentials.format(101, NodeCredentials.newSecret())).getMessage();

        assertEquals(unknown, wrong);
    }

    @Test
    @DisplayName("Nodo desactivado con el secreto correcto -> NODE_DISABLED, y no actualiza last_seen_at")
    void disabledNode() {
        gps.setActive(false);

        assertFailure(NodeAuthFailure.NODE_DISABLED, NodeCredentials.format(101, GPS_SECRET));
        assertNull(gps.getLastSeenAt());
    }

    @Test
    @DisplayName("Nodo desactivado con un secreto incorrecto -> INVALID_NODE_CREDENTIAL (no revela que está desactivado)")
    void disabledNodeWithWrongSecret() {
        gps.setActive(false);

        assertFailure(NodeAuthFailure.INVALID_NODE_CREDENTIAL, NodeCredentials.format(101, NodeCredentials.newSecret()));
    }

    // ------------------------------------------------------------------
    // ownsVehicle (GPS por camión)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("La matrícula de su propio vehículo -> true, sin importar mayúsculas ni espacios")
    void ownVehicle() {
        assertTrue(bean.ownsVehicle(7L, "ATP 1234"));
        assertTrue(bean.ownsVehicle(7L, "  atp 1234 "));
    }

    @Test
    @DisplayName("La matrícula de otro vehículo, o una que no existe -> false")
    void otherVehicle() {
        assertFalse(bean.ownsVehicle(7L, "SBC 9999"));
        assertFalse(bean.ownsVehicle(7L, "XXX 0000"));
    }

    @Test
    @DisplayName("Nodo sin vehículo asignado o matrícula vacía -> false")
    void noVehicleOrBlankPlate() {
        assertFalse(bean.ownsVehicle(null, "ATP 1234"));
        assertFalse(bean.ownsVehicle(7L, null));
        assertFalse(bean.ownsVehicle(7L, "  "));
    }

    // ------------------------------------------------------------------
    // Ayudantes
    // ------------------------------------------------------------------

    private NodeAuthException assertFailure(NodeAuthFailure expected, String credential) {
        NodeAuthException exception = assertThrows(NodeAuthException.class, () -> bean.authenticate(credential));
        assertEquals(expected, exception.getFailure());
        return exception;
    }

    private PeripheralNode node(Long id, PeripheralNodeType type, String secret, boolean active, Long vehicleId) {
        PeripheralNode node = new PeripheralNode();
        node.setId(id);
        node.setName("Nodo " + id);
        node.setNodeType(type);
        node.setActive(active);
        node.setCredentialHash(secret == null ? null : NodeCredentials.hash(secret));
        if (vehicleId != null) {
            Vehicle vehicle = new Vehicle();
            vehicle.setId(vehicleId);
            vehicle.setLicensePlate(vehiclePlates.get(vehicleId));
            node.setVehicle(vehicle);
        }
        nodes.put(id, node);
        return node;
    }

    /** EntityManager de mentira: find() lee el mapa de nodos y createQuery() responde el count de ownsVehicle. */
    private EntityManager entityManager() {
        return (EntityManager) Proxy.newProxyInstance(
                EntityManager.class.getClassLoader(),
                new Class<?>[] { EntityManager.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "find" -> PeripheralNode.class.equals(args[0]) ? nodes.get((Long) args[1]) : null;
                    case "createQuery" -> countQuery();
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    /** Simula "select count(v) ... where v.id = :vehicleId and upper(trim(v.licensePlate)) = :plate". */
    private TypedQuery<?> countQuery() {
        Map<String, Object> parameters = new HashMap<>();
        return (TypedQuery<?>) Proxy.newProxyInstance(
                TypedQuery.class.getClassLoader(),
                new Class<?>[] { TypedQuery.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "setParameter" -> {
                        parameters.put((String) args[0], args[1]);
                        yield proxy;
                    }
                    case "getSingleResult" -> {
                        String plate = vehiclePlates.get((Long) parameters.get("vehicleId"));
                        boolean match = plate != null && plate.trim().toUpperCase().equals(parameters.get("plate"));
                        yield match ? 1L : 0L;
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    private static void inject(Object target, String fieldName, Object value) {
        try {
            Field field = target.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError("No se pudo inyectar " + fieldName, exception);
        }
    }
}