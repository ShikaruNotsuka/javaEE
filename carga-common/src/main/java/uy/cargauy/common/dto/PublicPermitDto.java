package uy.cargauy.common.dto;

/** Only the state of the company explicitly consulted by registration number. */
public final class PublicPermitDto {
    private final boolean enabled;
    private final String permitsStatus;

    public PublicPermitDto(boolean enabled, String permitsStatus) {
        this.enabled = enabled;
        this.permitsStatus = permitsStatus;
    }

    public boolean isEnabled() { return enabled; }
    public String getPermitsStatus() { return permitsStatus; }
}
