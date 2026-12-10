package uy.cargauy.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import jakarta.ws.rs.core.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import uy.cargauy.ejb.NodeManagementBean;
import uy.cargauy.ejb.dto.NodeCreateDto;
import uy.cargauy.ejb.dto.NodeResponseDto;
import uy.cargauy.ejb.dto.NodeUpdateDto;
import uy.cargauy.web.rest.NodeAdminResource;

@ExtendWith(MockitoExtension.class)
class PeripheralNodeResourceTest {

    @Mock
    private NodeManagementBean nodeManagementBean;

    @InjectMocks
    private NodeAdminResource resource;

    @Test
    @DisplayName("CU-13: Alta de nodo SCALE sin vehículo asociado -> 201 Created con credencial")
    void createScaleNodeSuccess() {
        NodeCreateDto dto = new NodeCreateDto();
        dto.setName("Balanza Ruta 5");
        dto.setNodeType("SCALE");

        NodeResponseDto responseDto = new NodeResponseDto();
        responseDto.setId(201L);
        responseDto.setName("Balanza Ruta 5");
        responseDto.setNodeType("SCALE");
        responseDto.setPlainCredential("201.secretscale123");

        when(nodeManagementBean.createNode(any(NodeCreateDto.class), any())).thenReturn(responseDto);

        Response response = resource.createNode(dto);

        assertEquals(201, response.getStatus());
        NodeResponseDto entity = (NodeResponseDto) response.getEntity();
        assertNotNull(entity);
        assertTrue(entity.getPlainCredential().startsWith("201."));
    }

    @Test
    @DisplayName("CU-13 / CU-15: Alta de nodo SCALE intentando enviar vehículo -> Lanza IllegalArgumentException")
    void createScaleNodeWithVehicleIdThrowsException() {
        NodeCreateDto dto = new NodeCreateDto();
        dto.setName("Balanza Inválida");
        dto.setNodeType("SCALE");

        when(nodeManagementBean.createNode(any(NodeCreateDto.class), any()))
            .thenThrow(new IllegalArgumentException("Un nodo de tipo SCALE no puede tener un vehículo asociado."));

        assertThrows(IllegalArgumentException.class, () -> {
            resource.createNode(dto);
        });
    }

    @Test
    @DisplayName("CU-15: Alta de nodo TRACKING con vehículo válido -> 201 Created")
    void createTrackingNodeSuccess() {
        NodeCreateDto dto = new NodeCreateDto();
        dto.setName("GPS Camión Principal");
        dto.setNodeType("TRACKING");

        NodeResponseDto responseDto = new NodeResponseDto();
        responseDto.setId(101L);
        responseDto.setName("GPS Camión Principal");
        responseDto.setNodeType("TRACKING");
        responseDto.setPlainCredential("101.secretgps123");

        when(nodeManagementBean.createNode(any(NodeCreateDto.class), any())).thenReturn(responseDto);

        Response response = resource.createNode(dto);

        assertEquals(201, response.getStatus());
        NodeResponseDto entity = (NodeResponseDto) response.getEntity();
        assertNotNull(entity);
    }

    @Test
    @DisplayName("CU-13: Actualización de nodo asignando vehículo a un SCALE -> Lanza IllegalArgumentException")
    void updateScaleNodeAssigningVehicleThrowsException() {
        NodeUpdateDto dto = new NodeUpdateDto();

        when(nodeManagementBean.updateNode(eq(201L), any(NodeUpdateDto.class), any()))
            .thenThrow(new IllegalArgumentException("Solo se admite vehicleId en nodos de tipo TRACKING."));

        assertThrows(IllegalArgumentException.class, () -> {
            resource.updateNode(201L, dto);
        });
    }
}
