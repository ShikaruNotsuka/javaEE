package uy.cargauy.ejb.dto;

public class NodeCreateDto {
    private String name;
    private String nodeType; // "SCALE" o "TRACKING"
    private String baseUrl;
    private String location;
    private Long vehicleId; // Obligatorio/permitido solo para nodos TRACKING

    public NodeCreateDto() {}

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getNodeType() { return nodeType; }
    public void setNodeType(String nodeType) { this.nodeType = nodeType; }

    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }

    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }

    public Long getVehicleId() { return vehicleId; }
    public void setVehicleId(Long vehicleId) { this.vehicleId = vehicleId; }
}
