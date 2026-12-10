package uy.cargauy.ejb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import uy.cargauy.common.AccessDeniedException;
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.common.Roles;
import uy.cargauy.common.ServiceException;
import uy.cargauy.common.dto.CompanyApplicationCreateDto;
import uy.cargauy.common.dto.CompanyApplicationReviewDto;
import uy.cargauy.common.dto.CompanyCreateDto;
import uy.cargauy.common.dto.CompanyUpdateDto;

/**
 * Reglas de U4 y U5 que el EJB controla antes de ir a la base: roles y datos obligatorios.
 * El recorrido completo (aprobar, vincular, auditoría) se probó contra Docker.
 */
class CompanyBeanTests {

    private final CompanyBean bean = new CompanyBean(); // sin EntityManager: no debe llegar a usarlo

    private final AuthenticatedUser newUser = user(1L, List.of(), null);
    private final AuthenticatedUser driver = user(2L, List.of(Roles.DRIVER), 1L);
    private final AuthenticatedUser responsible = user(3L, List.of(Roles.RESPONSIBLE), 1L);
    private final AuthenticatedUser responsibleWithoutCompany = user(4L, List.of(Roles.RESPONSIBLE), null);
    private final AuthenticatedUser official = user(5L, List.of(Roles.OFFICIAL), null);

    @Test
    @DisplayName("Solo un funcionario lista y resuelve solicitudes, aunque se llame al EJB directo")
    void onlyOfficialReviews() {
        for (AuthenticatedUser user : List.of(newUser, driver, responsible)) {
            assertThrows(AccessDeniedException.class, () -> bean.listApplications(user, null));
            assertThrows(AccessDeniedException.class, () -> bean.reviewApplication(user, 1L, approve()));
        }
    }

    @Test
    @DisplayName("Solo un responsable con empresa vincula o desvincula choferes")
    void onlyResponsibleWithCompanyManagesDrivers() {
        for (AuthenticatedUser user : List.of(newUser, driver, official, responsibleWithoutCompany)) {
            assertThrows(AccessDeniedException.class, () -> bean.linkDriverToCompany(user, "12345678"));
            assertThrows(AccessDeniedException.class, () -> bean.unlinkDriverFromCompany(user, 9L));
        }
    }

    @Test
    @DisplayName("Un responsable no puede desvincularse a sí mismo")
    void responsibleCannotUnlinkItself() {
        ServiceException e = assertThrows(ServiceException.class,
                () -> bean.unlinkDriverFromCompany(responsible, responsible.getId()));
        assertEquals("SELF_UNLINK_NOT_ALLOWED", e.getCode());
    }

    @Test
    @DisplayName("Vincular sin cédula es un error de validación")
    void linkRequiresNationalId() {
        ServiceException e = assertThrows(ServiceException.class, () -> bean.linkDriverToCompany(responsible, " "));
        assertEquals(ServiceException.Type.VALIDATION, e.getType());
    }

    @Test
    @DisplayName("La solicitud exige RUT, razón social y dirección")
    void applicationRequiresFields() {
        CompanyApplicationCreateDto dto = new CompanyApplicationCreateDto();
        dto.setLegalName("Transportes SA");
        dto.setAddress("Calle 1");

        ServiceException e = assertThrows(ServiceException.class, () -> bean.createApplication(newUser, dto));
        assertEquals(ServiceException.Type.VALIDATION, e.getType());
    }

    @Test
    @DisplayName("Una solicitud sin cuerpo es un error de validación, no un 500 (CU-11 6.A)")
    void emptyApplicationIsValidationError() {
        ServiceException e = assertThrows(ServiceException.class, () -> bean.createApplication(newUser, null));
        assertEquals(ServiceException.Type.VALIDATION, e.getType());
    }

    @Test
    @DisplayName("Solo un funcionario gestiona empresas, aunque se llame al EJB directo (CU-20)")
    void onlyOfficialManagesCompanies() {
        for (AuthenticatedUser user : List.of(newUser, driver, responsible)) {
            assertThrows(AccessDeniedException.class, () -> bean.listCompanies(user));
            assertThrows(AccessDeniedException.class, () -> bean.createCompany(user, new CompanyCreateDto()));
            assertThrows(AccessDeniedException.class, () -> bean.updateCompany(user, 1L, new CompanyUpdateDto()));
            assertThrows(AccessDeniedException.class, () -> bean.deactivateCompany(user, 1L, "motivo"));
            assertThrows(AccessDeniedException.class, () -> bean.requireCompanyExists(user, 1L));
        }
    }

    @Test
    @DisplayName("El alta directa exige RUT, razón social, dirección y cédula del responsable (CU-20 2.A.5.a)")
    void directCreationRequiresFields() {
        ServiceException empty = assertThrows(ServiceException.class, () -> bean.createCompany(official, null));
        assertEquals(ServiceException.Type.VALIDATION, empty.getType());

        CompanyCreateDto dto = new CompanyCreateDto();
        dto.setRut("211234560012");
        dto.setLegalName("Transportes SA");
        dto.setAddress("Calle 1");
        ServiceException noResponsible = assertThrows(ServiceException.class, () -> bean.createCompany(official, dto));
        assertEquals(ServiceException.Type.VALIDATION, noResponsible.getType());
    }

    @Test
    @DisplayName("Modificar exige razón social y dirección (CU-20 2.B.4.a)")
    void updateRequiresFields() {
        CompanyUpdateDto dto = new CompanyUpdateDto();
        dto.setLegalName("Transportes SA");
        dto.setAddress(" ");
        ServiceException e = assertThrows(ServiceException.class, () -> bean.updateCompany(official, 1L, dto));
        assertEquals(ServiceException.Type.VALIDATION, e.getType());
    }

    @Test
    @DisplayName("La baja exige un motivo (CU-20 2.C)")
    void deactivationRequiresReason() {
        ServiceException e = assertThrows(ServiceException.class, () -> bean.deactivateCompany(official, 1L, "  "));
        assertEquals(ServiceException.Type.VALIDATION, e.getType());
    }

    @Test
    @DisplayName("Filtrar por un estado que no existe es un error de validación")
    void invalidStatusFilter() {
        ServiceException e = assertThrows(ServiceException.class, () -> bean.listApplications(official, "XYZ"));
        assertEquals("INVALID_STATUS", e.getCode());
    }

    private static CompanyApplicationReviewDto approve() {
        CompanyApplicationReviewDto dto = new CompanyApplicationReviewDto();
        dto.setStatus("APPROVED");
        return dto;
    }

    private static AuthenticatedUser user(Long id, List<String> roles, Long companyId) {
        return new AuthenticatedUser(id, "1234567" + id, "user" + id + "@mail.com", true, roles, companyId);
    }
}
