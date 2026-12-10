package uy.cargauy.web.security;

import java.security.Principal;

import jakarta.ws.rs.core.SecurityContext;
import uy.cargauy.common.AuthenticatedUser;

public class TokenSecurityContext implements SecurityContext{
	private final AuthenticatedPrincipal principal;
	private final boolean secure;
	
    public TokenSecurityContext(AuthenticatedUser user, boolean secure) {
        this.principal = new AuthenticatedPrincipal(user);
        this.secure = secure;
    }
    // ¿quién es?    
    @Override
    public Principal getUserPrincipal() {
        return principal;                               
    }

    // ¿tiene este rol?
    @Override
    public boolean isUserInRole(String role) {
        return principal.getUser().hasRole(role);       
    }
    // ¿llegó por HTTPS?
    @Override
    public boolean isSecure() {
        return secure;                                  
    }
    
    // ¿cómo se autenticó?
    @Override
    public String getAuthenticationScheme() {
        return "Bearer";                                
    }	
}