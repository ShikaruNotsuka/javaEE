package uy.cargauy.web.security;

import java.security.Principal;
import uy.cargauy.common.AuthenticatedUser;

public class AuthenticatedPrincipal implements Principal{
	private final AuthenticatedUser user;
	public AuthenticatedPrincipal (AuthenticatedUser user) {
		this.user = user;
	}
	
	@Override
	public String getName() {
		return String.valueOf(user.getId());
	}
    public AuthenticatedUser getUser() {
        return user;
    }	
}