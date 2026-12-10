package uy.cargauy.ejb;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import jakarta.ejb.EJB;
import jakarta.ejb.Schedule;
import jakarta.ejb.Stateless;
import jakarta.enterprise.event.Event;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import uy.cargauy.ejb.ObservabilityMetricsBean;
import uy.cargauy.common.InspectionDetectionService;
import uy.cargauy.ejb.client.ScaleClientBean;
import uy.cargauy.ejb.dto.ScaleWeighingDto;
import uy.cargauy.entity.PeripheralNode;
import uy.cargauy.entity.PeripheralNodeType;
import uy.cargauy.entity.TripEventType;
import uy.cargauy.entity.Weighing;

@Stateless
public class WeighingBean {
	@Inject
	private ObservabilityMetricsBean metricsBean;
    private static final Logger LOGGER = Logger.getLogger(WeighingBean.class.getName());

    @PersistenceContext(unitName = "cargaPU")
    private EntityManager em;

    @EJB
    private ScaleClientBean scaleClient;

    @EJB
    private InspectionDetectionService inspectionDetectionService;

    @Inject
    private Event<Long> weighingSavedEvent;

    /**
     * Consulta las balanzas para una matrícula y fecha dada, e ingiere los pesajes en la BD.
     */
    public List<Weighing> fetchAndSaveWeighings(String licensePlate, LocalDate date) {
        List<ScaleWeighingDto> dtos = scaleClient.fetchWeighings(licensePlate, date);
        List<Weighing> savedWeighings = new ArrayList<>();

        if (dtos == null || dtos.isEmpty()) {
            LOGGER.log(Level.INFO, "No se obtuvieron pesajes nuevos para la matrícula {0}", licensePlate);
            return savedWeighings;
        }

        for (ScaleWeighingDto dto : dtos) {
            Weighing saved = processAndSaveSingleWeighing(dto, licensePlate);
            if (saved != null) {
                savedWeighings.add(saved);
            }
        }

        return savedWeighings;
    }

    /**
     * Tarea programada cada 5 minutos que recorre todas las balanzas (SCALE) activas
     * usando su base_url dinámica registrada en la BD (Tarea N8).
     */
    @Schedule(minute = "*/5", hour = "*", persistent = false)
    public void scheduledFetchAndSaveWeighings() {
        LOGGER.log(Level.INFO, "Ejecutando sondeo programado de pesajes en balanzas periféricas...");

        try {
            List<PeripheralNode> activeScales = em.createQuery(
                "SELECT n FROM PeripheralNode n WHERE n.nodeType = :nodeType AND n.active = true",
                PeripheralNode.class)
                .setParameter("nodeType", PeripheralNodeType.SCALE)
                .getResultList();

            if (activeScales.isEmpty()) {
                LOGGER.log(Level.INFO, "No hay balanzas (SCALE) activas configuradas.");
                return;
            }

            LocalDate today = LocalDate.now();

            for (PeripheralNode scale : activeScales) {
                String baseUrl = scale.getBaseUrl();
                if (baseUrl == null || baseUrl.isBlank()) {
                    LOGGER.log(Level.WARNING, "El nodo SCALE {0} (ID: {1}) no tiene una base_url válida.",
                        new Object[]{scale.getName(), scale.getId()});
                    continue;
                }

                try {
                    List<ScaleWeighingDto> dtos = scaleClient.fetchWeighingsFromUrl(baseUrl, today);

                    if (dtos != null && !dtos.isEmpty()) {
                        for (ScaleWeighingDto dto : dtos) {
                            dto.setPeripheralNodeId(scale.getId());
                            processAndSaveSingleWeighing(dto, dto.getLicensePlate());
                        }
                    }
                } catch (Exception e) {
                    LOGGER.log(Level.WARNING, "Error al conectar con balanza {0} ({1}): {2}",
                        new Object[]{scale.getName(), baseUrl, e.getMessage()});
                }
            }
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "Error crítico en el sondeo automático de balanzas: " + e.getMessage(), e);
        }
    }

    /**
     * Lógica centralizada: valida idempotencia, persiste el pesaje y dispara el evento post-commit.
     */
    private Weighing processAndSaveSingleWeighing(ScaleWeighingDto dto, String fallbackPlate) {
        try {
            String plate = (dto.getLicensePlate() != null && !dto.getLicensePlate().isBlank())
                           ? dto.getLicensePlate()
                           : fallbackPlate;

            if (plate == null || plate.isBlank()) {
                LOGGER.log(Level.WARNING, "Pesaje omitido por falta de matrícula asociada en el procesamiento de nodo.");
                return null;
            }

            Instant recordedAtInstant = Instant.parse(dto.getRecordedAt());
            OffsetDateTime recordedAt = recordedAtInstant.atOffset(ZoneOffset.UTC);

            Long count = em.createQuery(
                "SELECT COUNT(w) FROM Weighing w WHERE w.licensePlate = :plate AND w.peripheralNodeId = :nodeId AND w.recordedAt = :recordedAt", Long.class)
                .setParameter("plate", plate)
                .setParameter("nodeId", dto.getPeripheralNodeId())
                .setParameter("recordedAt", recordedAt)
                .getSingleResult();

            if (count > 0) {
                return null; // Idempotente: ya existe
            }

            Weighing weighing = new Weighing(
                dto.getPeripheralNodeId(),
                plate,
                dto.getTollName(),
                dto.getRecordedWeight(),
                recordedAtInstant
            );

            associateTripAndVehicle(weighing, plate);

            em.persist(weighing);
            em.flush();
			if (metricsBean != null) {
    			metricsBean.incrementPesajesGuardados();
			}
			
			
            LOGGER.log(Level.INFO, "Pesaje guardado: ID={0}, Matrícula={1}, Peso={2}kg",
                new Object[]{weighing.getId(), plate, weighing.getRecordedWeight()});

            weighingSavedEvent.fire(weighing.getId());

            return weighing;

        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Error al persistir pesaje: " + e.getMessage());
            return null;
        }
    }

    private void associateTripAndVehicle(Weighing weighing, String licensePlate) {
        try {
            List<Long> vehicleIds = em.createQuery(
                "SELECT v.id FROM Vehicle v WHERE v.licensePlate = :plate", Long.class)
                .setParameter("plate", licensePlate)
                .getResultList();

            if (!vehicleIds.isEmpty()) {
                Long vehicleId = vehicleIds.get(0);
                weighing.setVehicleId(vehicleId);

                // Trip.status no se persiste: el viaje está en curso si tiene TRIP_START
                // y todavía no tiene TRIP_END en el momento del pesaje.
                OffsetDateTime at = weighing.getRecordedAt() != null ? weighing.getRecordedAt() : OffsetDateTime.now();
                List<Long> tripIds = em.createQuery(
                    "SELECT t.id FROM Trip t WHERE t.vehicle.id = :vehicleId"
                        + " AND EXISTS (SELECT s.id FROM TripEvent s WHERE s.trip = t AND s.eventType = :start AND s.eventAt <= :at)"
                        + " AND NOT EXISTS (SELECT e.id FROM TripEvent e WHERE e.trip = t AND e.eventType = :end AND e.eventAt <= :at)"
                        + " ORDER BY t.id DESC", Long.class)
                    .setParameter("vehicleId", vehicleId)
                    .setParameter("start", TripEventType.TRIP_START)
                    .setParameter("end", TripEventType.TRIP_END)
                    .setParameter("at", at)
                    .getResultList();

                if (!tripIds.isEmpty()) {
                    weighing.setTripId(tripIds.get(0));
                }
            }
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "No se pudo asociar vehículo/viaje al pesaje: " + e.getMessage());
        }
    }

    /**
     * Observador post-commit para disparar la detección automática de exceso de carga (CU-08).
     */
    public void onWeighingSaved(@Observes(during = TransactionPhase.AFTER_SUCCESS) Long weighingId) {
        try {
            LOGGER.log(Level.INFO, "Iniciando evaluación automática CU-08 para pesaje ID: {0}", weighingId);
            inspectionDetectionService.evaluateWeighingAsync(weighingId);
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Error al ejecutar evaluación automática CU-08 para pesaje ID {0}: {1}",
                new Object[]{weighingId, e.getMessage()});
        }
    }
}
