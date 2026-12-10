package uy.cargauy.ejb;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.ejb.ActivationConfigProperty;
import jakarta.ejb.EJB;
import jakarta.ejb.MessageDriven;
import jakarta.inject.Inject;
import jakarta.jms.Message;
import jakarta.jms.MessageListener;
import jakarta.jms.TextMessage;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import uy.cargauy.common.CorrelationId;
import uy.cargauy.common.InspectionDetectionService;
import uy.cargauy.ejb.dto.TrackingPositionDto;
import uy.cargauy.entity.PeripheralNode;
import uy.cargauy.entity.PeripheralNodeType;
import uy.cargauy.entity.Vehicle;

@MessageDriven(activationConfig = {
    @ActivationConfigProperty(propertyName = "destinationLookup", propertyValue = "java:/jms/queue/TrackingQueue"),
    @ActivationConfigProperty(propertyName = "destinationType", propertyValue = "jakarta.jms.Queue"),
    @ActivationConfigProperty(propertyName = "acknowledgeMode", propertyValue = "Auto-acknowledge")
})
public class TrackingConsumerMdb implements MessageListener {

    private static final Logger LOGGER = Logger.getLogger(TrackingConsumerMdb.class.getName());

    @Inject
    private ObservabilityMetricsBean metricsBean;

    @PersistenceContext(unitName = "cargaPU")
    private EntityManager em;

    @EJB
    private InspectionDetectionService inspectionDetectionService;

    private final ObjectMapper objectMapper;

    public TrackingConsumerMdb() {
        this.objectMapper = new ObjectMapper();
        this.objectMapper.registerModule(new JavaTimeModule());
    }

    @Override
    public void onMessage(Message message) {
        String rawCid = null;
        try {
            rawCid = message != null ? message.getStringProperty(CorrelationId.JMS_PROPERTY) : null;
        } catch (Exception ignored) {
        }
        String cid = CorrelationId.resolve(rawCid);
        CorrelationId.set(cid);

        try {
            if (!(message instanceof TextMessage textMessage)) {
                LOGGER.warning("cid=" + cid + " Mensaje recibido en TrackingQueue no es TextMessage, se ignora.");
                return;
            }

            TrackingPositionDto dto = objectMapper.readValue(textMessage.getText(), TrackingPositionDto.class);
            LOGGER.info("cid=" + cid + " Consumiendo posición [nodeId=" + dto.getPeripheralNodeId() + ", plate=" + dto.getLicensePlate() + "]");

            // 1. Verificar nodo periférico activo
            PeripheralNode node = em.find(PeripheralNode.class, dto.getPeripheralNodeId());
            if (node == null || !node.isActive()) {
                LOGGER.warning("cid=" + cid + " Nodo periférico inexistente o inactivo ID: " + dto.getPeripheralNodeId());
                return;
            }
            if (node.getNodeType() != PeripheralNodeType.TRACKING) {
                LOGGER.warning("cid=" + cid + " El nodo periférico ID " + node.getId() + " no es de tracking, se descarta la posición.");
                return;
            }

            // 2. Resolver vehicle_id a partir de la matrícula
            Vehicle vehicle = resolveVehicleByPlate(dto.getLicensePlate());
            if (vehicle == null) {
                LOGGER.warning("cid=" + cid + " No existe vehículo registrado con matrícula: " + dto.getLicensePlate());
                return;
            }

            // 3. Persistir. "on conflict do nothing" resuelve en la base la carrera entre el original
            //    y un reenvío del nodo (CU-15b) procesados en paralelo: el segundo no inserta nada.
            //    trip_id queda null; InspectionDetectionBean resuelve el viaje activo.
            List<?> insertedIds = em.createNativeQuery("""
                    insert into tracking_position (peripheral_node_id, vehicle_id, latitude, longitude, recorded_at)
                    values (?1, ?2, ?3, ?4, ?5)
                    on conflict (vehicle_id, recorded_at) do nothing
                    returning id
                    """)
                    .setParameter(1, node.getId())
                    .setParameter(2, vehicle.getId())
                    .setParameter(3, dto.getLatitude())
                    .setParameter(4, dto.getLongitude())
                    .setParameter(5, dto.getRecordedAt())
                    .getResultList();

            if (insertedIds.isEmpty()) {
                LOGGER.info(String.format("cid=%s Posición duplicada omitida (carrera) [vehicleId=%d, plate=%s, recordedAt=%s]",
                        cid, vehicle.getId(), vehicle.getLicensePlate(), dto.getRecordedAt()));
                return;
            }
            Long positionId = ((Number) insertedIds.get(0)).longValue();

            if (metricsBean != null) {
                metricsBean.incrementPosicionesIngeridas();
            }
            LOGGER.info("cid=" + cid + " Posición persistida en tracking_position con ID: " + positionId);

            // 4. Disparar evaluación asíncrona CU-09 y CU-10
            inspectionDetectionService.evaluateTrackingPositionAsync(positionId);

        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "cid=" + cid + " Error procesando mensaje en TrackingConsumerMdb: " + e.getMessage(), e);
        } finally {
            CorrelationId.clear();
        }
    }

    private Vehicle resolveVehicleByPlate(String plate) {
        if (plate == null || plate.isBlank()) {
            return null;
        }
        List<Vehicle> result = em.createQuery(
                "SELECT v FROM Vehicle v WHERE UPPER(TRIM(v.licensePlate)) = :plate", Vehicle.class)
                .setParameter("plate", plate.trim().toUpperCase())
                .setMaxResults(1)
                .getResultList();
        return result.isEmpty() ? null : result.get(0);
    }
}