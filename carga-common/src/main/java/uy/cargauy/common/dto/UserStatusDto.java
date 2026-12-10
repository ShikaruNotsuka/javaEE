package uy.cargauy.common.dto;

import java.io.Serializable;

/** Cuerpo de PUT /admin/usuarios/{id}/estado: { "active": false } */
public class UserStatusDto implements Serializable {

    private static final long serialVersionUID = 1L;

    private Boolean active;

    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }
}