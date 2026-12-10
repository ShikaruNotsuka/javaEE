package uy.cargauy.ejb;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;
import uy.cargauy.common.AccessControl;
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.common.Roles;
import uy.cargauy.common.ServiceException;
import uy.cargauy.common.VehicleService;
import uy.cargauy.common.dto.VehicleDto;
import uy.cargauy.entity.Vehicle;

@Stateless
public class VehicleBean implements VehicleService {

    private static final ZoneId ZONE = ZoneId.of("America/Montevideo");
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("9999999999.99"); // numeric(12,2)

    @PersistenceContext(unitName = "cargaPU")
    private EntityManager entityManager;

    public VehicleBean() {
        // Para wildfly
    }

    VehicleBean(EntityManager entityManager) {    // Para los tests
        this.entityManager = entityManager;
    }    

    // ------------------------------------------------------------------
    // Operaciones
    // ------------------------------------------------------------------

    @Override
    public List<VehicleDto> list(AuthenticatedUser caller) {
        Long companyId = authorize(caller);

        return entityManager.createQuery("""
                        select v from Vehicle v
                        where v.companyId = :companyId
                        order by v.licensePlate
                        """, Vehicle.class)
                .setParameter("companyId", companyId)
                .getResultStream()
                .map(this::toDto)
                .toList();
    }

    @Override
    public VehicleDto create(AuthenticatedUser caller, VehicleDto data) {
        Long companyId = authorize(caller);

        Vehicle vehicle = new Vehicle();
        vehicle.setCompanyId(companyId);          // la empresa sale del token, nunca del pedido
        applyChanges(vehicle, data, true);

        try {
	        entityManager.persist(vehicle);
	        entityManager.flush();     
        }catch(PersistenceException e){
        	if(isUniqueViolation(e)) {
        		throw ServiceException.conflict("PLATE_ALREADY_EXISTS", "Ya existe un vehiculo con la matricula " + vehicle.getLicensePlate() + ".");
        	}
        	throw e;
        }
        return toDto(vehicle);
    }

    @Override
    public VehicleDto update(AuthenticatedUser caller, Long vehicleId, VehicleDto data) {
        Long companyId = authorize(caller);

        Vehicle vehicle = findOwnVehicle(vehicleId, companyId);
        applyChanges(vehicle, data, false);       // al terminar el metodo, JPA guarda los cambios solo

		try {
			entityManager.flush();
		} catch(PersistenceException e) {
			if(isUniqueViolation(e)) {
				throw ServiceException.conflict("PLATE_ALREADY_EXISTS", "Ya existe un vehiculo con la matricula " + vehicle.getLicensePlate() + ".");
			}
			throw e;
		}
        return toDto(vehicle);
    }

    @Override
    public void delete(AuthenticatedUser caller, Long vehicleId) {
        Long companyId = authorize(caller);

        Vehicle vehicle = findOwnVehicle(vehicleId, companyId);

        Long trips = entityManager.createQuery(
                        "select count(t) from Trip t where t.vehicle.id = :vehicleId", Long.class)
                .setParameter("vehicleId", vehicle.getId())
                .getSingleResult();
        if (trips > 0) {
            throw ServiceException.conflict("VEHICLE_HAS_TRIPS",
                    "No se puede eliminar: el vehiculo tiene viajes registrados.");
        }

        entityManager.remove(vehicle);
    }

    // ------------------------------------------------------------------
    // Autorizacion
    // ------------------------------------------------------------------

    /** Solo un RESPONSIBLE con empresa. Devuelve el id de SU empresa. */
    private Long authorize(AuthenticatedUser user) {
        AccessControl.requireRole(user, Roles.RESPONSIBLE);
        return AccessControl.requireCompany(user);
    }

    /** Busca el vehiculo; si no existe o es de OTRA empresa, responde "no encontrado". */
    private Vehicle findOwnVehicle(Long vehicleId, Long companyId) {
        Vehicle vehicle = vehicleId == null ? null : entityManager.find(Vehicle.class, vehicleId);
        if (vehicle == null || !companyId.equals(vehicle.getCompanyId())) {
            throw ServiceException.notFound("Vehiculo no encontrado.");
        }
        return vehicle;
    }

    // ------------------------------------------------------------------
    // Validacion y copia de datos
    // ------------------------------------------------------------------

    private void applyChanges(Vehicle vehicle, VehicleDto data, boolean isNew) {
        if (data == null) {
            throw ServiceException.validation("Faltan los datos del vehiculo.");
        }

        String plate = text(data.getPlate(), "La matricula", 20).toUpperCase(Locale.ROOT);
        String brand = text(data.getBrand(), "La marca", 80);
        String model = text(data.getModel(), "El modelo", 100);
        String permit = text(data.getPermit(), "El numero de permiso", 100);
        BigDecimal weight = positive(data.getWeight(), "El peso");
        BigDecimal capacity = positive(data.getCapacity(), "La capacidad de carga");

        LocalDate itvExpires = date(data.getItvExpiresOn(), "vencimiento de la ITV");
        LocalDate permitExpires = date(data.getPermitExpiresOn(), "vencimiento del permiso");
        LocalDate permitStarts = isBlank(data.getPermitStartOn())
                ? (isNew ? LocalDate.now(ZONE) : toLocalDate(vehicle.getPermitStartAt()))
                : date(data.getPermitStartOn(), "inicio del permiso");

        // Reglas de fechas
        if (permitExpires.isBefore(permitStarts)) {
            throw ServiceException.validation("El vencimiento del permiso no puede ser anterior a su inicio.");
        }
        if (isNew) {
            LocalDate today = LocalDate.now(ZONE);
            if (itvExpires.isBefore(today)) {
                throw ServiceException.validation("No se puede dar de alta un vehiculo con la ITV vencida.");
            }
            if (permitExpires.isBefore(today)) {
                throw ServiceException.validation("No se puede dar de alta un vehiculo con el permiso vencido.");
            }
        }

        // Matricula unica (en todo el sistema, como exige la tabla)
        if (plateTakenByOther(plate, vehicle.getId())) {
            throw ServiceException.conflict("PLATE_ALREADY_EXISTS",
                    "Ya existe un vehiculo con la matricula " + plate + ".");
        }

        vehicle.setLicensePlate(plate);
        vehicle.setBrand(brand);
        vehicle.setModel(model);
        vehicle.setPermitNumber(permit);
        vehicle.setWeight(weight);
        vehicle.setLoadCapacity(capacity);
        vehicle.setItvExpirationAt(toDateTime(itvExpires));
        vehicle.setPermitStartAt(toDateTime(permitStarts));
        vehicle.setPermitExpirationAt(toDateTime(permitExpires));
    }

    private boolean plateTakenByOther(String plate, Long ownId) {
        return entityManager.createQuery(
                        "select v.id from Vehicle v where v.licensePlate = :plate", Long.class)
                .setParameter("plate", plate)
                .getResultStream()
                .anyMatch(id -> !id.equals(ownId));
    }

    private String text(String value, String label, int maxLength) {
        if (isBlank(value)) {
            throw ServiceException.validation(label + " es obligatoria/o.");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw ServiceException.validation(label + " admite como maximo " + maxLength + " caracteres.");
        }
        return trimmed;
    }

    private BigDecimal positive(BigDecimal value, String label) {
        if (value == null || value.signum() <= 0) {
            throw ServiceException.validation(label + " debe ser un numero mayor que cero.");
        }
        BigDecimal rounded = value.setScale(2, RoundingMode.HALF_UP);
        if (rounded.compareTo(MAX_AMOUNT) > 0) {
            throw ServiceException.validation(label + " es demasiado grande.");
        }
        return rounded;
    }

    private LocalDate date(String value, String label) {
        if (isBlank(value)) {
            throw ServiceException.validation("La fecha de " + label + " es obligatoria.");
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException e) {
            throw ServiceException.validation("La fecha de " + label + " no es valida (formato AAAA-MM-DD).");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    // ------------------------------------------------------------------
    // Conversiones entidad <-> DTO
    // ------------------------------------------------------------------

    private static OffsetDateTime toDateTime(LocalDate date) {
        return date.atStartOfDay(ZONE).toOffsetDateTime();
    }

    private static LocalDate toLocalDate(OffsetDateTime dateTime) {
        return dateTime == null ? null : dateTime.atZoneSameInstant(ZONE).toLocalDate();
    }

    private static String toText(OffsetDateTime dateTime) {
        LocalDate date = toLocalDate(dateTime);
        return date == null ? null : date.toString();
    }

    private VehicleDto toDto(Vehicle vehicle) {
        VehicleDto dto = new VehicleDto();
        dto.setId(vehicle.getId());
        dto.setPlate(vehicle.getLicensePlate());
        dto.setBrand(vehicle.getBrand());
        dto.setModel(vehicle.getModel());
        dto.setWeight(vehicle.getWeight());
        dto.setCapacity(vehicle.getLoadCapacity());
        dto.setPermit(vehicle.getPermitNumber());
        dto.setItvExpiresOn(toText(vehicle.getItvExpirationAt()));
        dto.setPermitStartOn(toText(vehicle.getPermitStartAt()));
        dto.setPermitExpiresOn(toText(vehicle.getPermitExpirationAt()));
        return dto;
    }
    /** ¿El error de la base es por un valor repetido en una columna unica? (SQLState 23505) */
    private static boolean isUniqueViolation(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql && "23505".equals(sql.getSQLState())) {
                return true;
            }
        }
        return false;
    }
}