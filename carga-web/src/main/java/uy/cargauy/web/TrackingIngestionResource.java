package uy.cargauy.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.annotation.Resource;
import jakarta.ejb.EJB;
import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import jakarta.jms.JMSContext;
import jakarta.jms.JMSDestinationDefinition;
import jakarta.jms.Queue;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import java.util.Map;
import jakarta.jms.TextMessage;
import java.util.logging.Level;
import java.util.logging.Logger;
import uy.cargauy.common.CorrelationId;

import uy.cargauy.common.AuthenticatedNode;
import uy.cargauy.common.NodeAuthService;
import uy.cargauy.ejb.dto.TrackingPositionDto;
import uy.cargauy.entity.PeripheralNodeType;
import uy.cargauy.web.security.NodeAuthenticated;
import uy.cargauy.web.security.NodePrincipal;

/**
 * Ingesta de posiciones de los nodos de tracking (CU-15), autenticada por credencial de nodo (CU-14).
 * El nodo sale de la credencial, nunca del cuerpo, y solo puede reportar su propio vehículo (GPS por camión).
 */
// Declara la cola en WildFly. La consume TrackingConsumerMdb (CU-15).
@JMSDestinationDefinition(
        name = "java:/jms/queue/TrackingQueue",
        interfaceName = "jakarta.jms.Queue",
        destinationName = "TrackingQueue"
)
@NodeAuthenticated(PeripheralNodeType.TRACKING)
@Path("/nodos/tracking/posiciones")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@Dependent
public class TrackingIngestionResource {
	private static final Logger LOGGER = Logger.getLogger(TrackingIngestionResource.class.getName());
    @EJB
    private NodeAuthService nodeAuthService;

    @Inject
    private JMSContext jmsContext;

    @Resource(lookup = "java:/jms/queue/TrackingQueue")
    private Queue trackingQueue;

    private final ObjectMapper objectMapper;

    public TrackingIngestionResource() {
        this.objectMapper = new ObjectMapper();
        this.objectMapper.registerModule(new JavaTimeModule());
    }

    @POST
    public Response ingestPosition(TrackingPositionDto dto, @Context SecurityContext securityContext) {
        if (securityContext == null || !(securityContext.getUserPrincipal() instanceof NodePrincipal authPrincipal)) {
            return Response.status(Response.Status.UNAUTHORIZED)
                    .entity(Map.of("error", "Nodo periférico no autenticado"))
                    .build();
        }

        if (dto == null
                || dto.getLicensePlate() == null || dto.getLicensePlate().isBlank()
                || dto.getLatitude() == null || dto.getLatitude() < -90.0 || dto.getLatitude() > 90.0
                || dto.getLongitude() == null || dto.getLongitude() < -180.0 || dto.getLongitude() > 180.0
                || dto.getRecordedAt() == null) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("error", "Datos de posición inválidos o incompletos (licensePlate, latitude [-90..90], longitude [-180..180], recordedAt)"))
                    .build();
        }

        // Normalizar matrícula; el nodo sale de la credencial, nunca del cuerpo (CU-14)
        dto.setLicensePlate(dto.getLicensePlate().trim().toUpperCase());
        AuthenticatedNode node = authPrincipal.getNode();

        // GPS por camión: el nodo solo puede reportar la posición de su propio vehículo
        if (!nodeAuthService.ownsVehicle(node.vehicleId(), dto.getLicensePlate())) {
            return Response.status(Response.Status.FORBIDDEN)
                    .entity(Map.of("error", "FORBIDDEN",
                            "message", "El nodo solo puede reportar la posición de su propio vehículo."))
                    .build();
        }

        dto.setPeripheralNodeId(node.id());
		String cid = CorrelationId.current().orElseGet(() -> CorrelationId.resolve(null));
		try {
    		String jsonPayload = objectMapper.writeValueAsString(dto);
    		TextMessage msg = jmsContext.createTextMessage(jsonPayload);
    		msg.setStringProperty(CorrelationId.JMS_PROPERTY, cid);
    		jmsContext.createProducer().send(trackingQueue, msg);
    		LOGGER.info("cid=" + cid + " Tracking encolado [nodeId=" + node.id() + ", plate=" + dto.getLicensePlate() + "]");
		} catch (Exception e) {
    		LOGGER.log(Level.SEVERE, "cid=" + cid + " Error al encolar posición de tracking", e);
    		return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
            .entity(Map.of("error", "Error al encolar la posición de tracking"))
            .build();
		}


        return Response.status(Response.Status.ACCEPTED)
                .entity(Map.of("status", "ACCEPTED", "message", "Posición recibida y encolada"))
                .build();
    }
}
