package uy.cargauy.common.dto;

import java.io.Serializable;
import java.util.List;

public class AdminUserCreateDto implements Serializable {

    private static final long serialVersionUID = 1L;

    private String nationalId;
    private String email;
    private String password;
    private List<String> roles;

    public String getNationalId() { return nationalId; }
    public void setNationalId(String nationalId) { this.nationalId = nationalId; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public List<String> getRoles() { return roles; }
    public void setRoles(List<String> roles) { this.roles = roles; }
}
