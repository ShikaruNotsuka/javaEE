package uy.cargauy.common.dto;

import java.io.Serializable;
import java.util.List;

/** Usuario tal como lo ve el administrador (docs/api/usuarios.md, seccion 3). */
public class AdminUserDto implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;
    private String nationalId;
    private String email;
    private boolean active;
    private List<String> roles = List.of();
    private Long companyId;
    private String createdAt;	

    public AdminUserDto() {
    }
    public AdminUserDto(Long id, String nationalId, String email, boolean active,
            List<String> roles, Long companyId, String createdAt) {
	this.id = id;
	this.nationalId = nationalId;
	this.email = email;
	this.active = active;
	this.roles = roles == null ? List.of() : List.copyOf(roles);
	this.companyId = companyId;
	this.createdAt = createdAt;
	}
	
	public Long getId() { return id; }
	public void setId(Long id) { this.id = id; }
	
	public String getNationalId() { return nationalId; }
	public void setNationalId(String nationalId) { this.nationalId = nationalId; }
	
	public String getEmail() { return email; }
	public void setEmail(String email) { this.email = email; }
	
	public boolean isActive() { return active; }
	public void setActive(boolean active) { this.active = active; }
	
	public List<String> getRoles() { return roles; }
	public void setRoles(List<String> roles) { this.roles = roles == null ? List.of() : List.copyOf(roles); }
	
	public Long getCompanyId() { return companyId; }
	public void setCompanyId(Long companyId) { this.companyId = companyId; }
	
	public String getCreatedAt() { return createdAt; }
	public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
}
