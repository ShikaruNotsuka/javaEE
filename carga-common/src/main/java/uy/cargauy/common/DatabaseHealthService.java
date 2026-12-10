package uy.cargauy.common;

import jakarta.ejb.Local;

@Local
public interface DatabaseHealthService {

    boolean isDatabaseAvailable();
}
