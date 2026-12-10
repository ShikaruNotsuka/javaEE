package uy.cargauy.common;

import java.io.Serializable;

/** El nodo autenticado: lo que el filtro deja en el SecurityContext. Nunca lleva el secreto. */
public record AuthenticatedNode(Long id, String name, String nodeType, Long vehicleId) implements Serializable {
}