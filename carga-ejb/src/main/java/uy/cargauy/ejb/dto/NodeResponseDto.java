package uy.cargauy.ejb.dto;

import java.time.Instant;

public class NodeResponseDto {
    private Long id;
    private String name;
    private String nodeType;
    private String baseUrl;
    private String location;
    private boolean active;
    private Long vehicleId;
    private String lastSeenAt;
    private Instant createdAt;
    
    // CAMPO CRÍTICO: Solo se expone en texto plano al crear o rotar credenciales.
    // En listados y consultas GET individuales, este campo debe ser null.
    private String plainCredential;

    public NodeResponseDto() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getNodeType() { return nodeType; }
    public void setNodeType(String nodeType) { this.nodeType = nodeType; }

    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }

    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public Long getVehicleId() { return vehicleId; }
    public void setVehicleId(Long vehicleId) { this.vehicleId = vehicleId; }

    public String getLastSeenAt() { return lastSeenAt; }
    public void setLastSeenAt(String lastSeenAt) { this.lastSeenAt = lastSeenAt; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public String getPlainCredential() { return plainCredential; }
    public void setPlainCredential(String plainCredential) { this.plainCredential = plainCredential; }
}
