package uy.cargauy.common;

import jakarta.ejb.Local;

@Local
public interface AuthService {

    AuthenticatedUser signup(String nationalId, String email, String plainPassword);

    AuthenticatedUser login(String email, String plainPassword);

    AuthenticatedUser findById(Long userId);
}
