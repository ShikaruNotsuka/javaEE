package uy.cargauy.common;

import java.io.Serializable;
import java.util.List;

public class AuthenticatedUser implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private String nationalId;
    private String email;
    private List<String> roles = List.of();
    private boolean active;
    private Long companyId;
    public AuthenticatedUser() {
    }

    public AuthenticatedUser(Long id, String nationalId, String email, boolean active) {
        this(id, nationalId, email, active, List.of(), null);
    }

    public AuthenticatedUser(Long id, String nationalId, String email, boolean active, List<String> roles, Long companyId) {
        this.id = id;
        this.nationalId = nationalId;
        this.email = email;
        this.active = active;
        this.roles = roles == null ? List.of() : List.copyOf(roles);
        this.companyId = companyId;
    }

    public Long getId() {
        return id;
    }

    public String getNationalId() {
        return nationalId;
    }

    public String getEmail() {
        return email;
    }

    public boolean isActive() {
        return active;
    }
    
    public List<String> getRoles(){
    	return roles;
    }
    public Long getCompanyId() {
    	return companyId;
    }
    
    public boolean hasRole(String role) {
    	return roles.contains(role);
    }
}
