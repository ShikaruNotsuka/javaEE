package uy.cargauy.common.dto;

import java.io.Serializable;
import java.time.OffsetDateTime;

public class AuditLogDto implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private String action;
    private String entityType;
    private Long entityId;
    private String performedBy;
    private OffsetDateTime performedAt;
    private String details;

    public AuditLogDto() {
    }

    public AuditLogDto(Long id, String action, String entityType, Long entityId,
                       String performedBy, OffsetDateTime performedAt, String details) {
        this.id = id;
        this.action = action;
        this.entityType = entityType;
        this.entityId = entityId;
        this.performedBy = performedBy;
        this.performedAt = performedAt;
        this.details = details;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }

    public String getEntityType() { return entityType; }
    public void setEntityType(String entityType) { this.entityType = entityType; }

    public Long getEntityId() { return entityId; }
    public void setEntityId(Long entityId) { this.entityId = entityId; }

    public String getPerformedBy() { return performedBy; }
    public void setPerformedBy(String performedBy) { this.performedBy = performedBy; }

    public OffsetDateTime getPerformedAt() { return performedAt; }
    public void setPerformedAt(OffsetDateTime performedAt) { this.performedAt = performedAt; }

    public String getDetails() { return details; }
    public void setDetails(String details) { this.details = details; }
}
