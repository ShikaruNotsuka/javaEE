package uy.cargauy.ejb;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import uy.cargauy.common.AccessControl;
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.common.InspectionParameterService;
import uy.cargauy.common.Roles;
import uy.cargauy.common.ServiceException;
import uy.cargauy.common.dto.InspectionParameterDto;
import uy.cargauy.common.dto.InspectionParameterHistoryDto;
import uy.cargauy.common.dto.InspectionParameterUpdateDto;
import uy.cargauy.entity.AppUser;
import uy.cargauy.entity.AuditLog;
import uy.cargauy.entity.InspectionParameter;

@Stateless
public class InspectionParameterBean implements InspectionParameterService {

    public static final String AUDIT_ACTION_PARAMETER_UPDATED = "PARAMETER_UPDATED";
    public static final String AUDIT_ENTITY_PARAMETER = "INSPECTION_PARAMETER";

    private record ParameterSpec(
            String key,
            String name,
            String description,
            String unit,
            BigDecimal minValue,
            BigDecimal maxValue,
            BigDecimal defaultValue) {
    }

    private static final Map<String, ParameterSpec> SPECS = buildSpecs();

    private static Map<String, ParameterSpec> buildSpecs() {
        Map<String, ParameterSpec> map = new LinkedHashMap<>();
        map.put(PARAM_OVERWEIGHT_TOLERANCE_KG, new ParameterSpec(
                PARAM_OVERWEIGHT_TOLERANCE_KG,
                "Tolerancia de exceso de carga",
                "Umbral adicional permitido sobre la tara + capacidad declarada antes de registrar exceso de carga (CU-08).",
                "kg",
                MIN_OVERWEIGHT_TOLERANCE_KG,
                MAX_OVERWEIGHT_TOLERANCE_KG,
                BigDecimal.ZERO
        ));
        map.put(PARAM_ROUTE_DEVIATION_TOLERANCE_KM, new ParameterSpec(
                PARAM_ROUTE_DEVIATION_TOLERANCE_KM,
                "Tolerancia de desvío de ruta",
                "Distancia máxima de desvío respecto a la ruta esperada parametrizable por administración (CU-18).",
                "km",
                MIN_ROUTE_DEVIATION_TOLERANCE_KM,
                MAX_ROUTE_DEVIATION_TOLERANCE_KM,
                BigDecimal.ZERO
        ));
        map.put(PARAM_DEFENSE_PERIOD_DAYS, new ParameterSpec(
                PARAM_DEFENSE_PERIOD_DAYS, "Plazo de descargo",
                "Días corridos desde la detección para presentar el descargo.",
                "días", BigDecimal.ONE, new BigDecimal("365"), DEFAULT_DEFENSE_PERIOD_DAYS));
        return Collections.unmodifiableMap(map);
    }

    @PersistenceContext(unitName = "cargaPU")
    private EntityManager entityManager;

    public InspectionParameterBean() {
    }

    InspectionParameterBean(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public List<InspectionParameterDto> listParameters(AuthenticatedUser caller) {
        AccessControl.requireRole(caller, Roles.ADMINISTRATOR);
        List<InspectionParameterDto> result = new ArrayList<>();
        for (ParameterSpec spec : SPECS.values()) {
            result.add(buildParameterDto(spec));
        }
        return result;
    }

    @Override
    public InspectionParameterDto getParameter(AuthenticatedUser caller, String key) {
        AccessControl.requireRole(caller, Roles.ADMINISTRATOR);
        ParameterSpec spec = resolveSpec(key);
        return buildParameterDto(spec);
    }

    @Override
    public InspectionParameterDto updateParameter(
            AuthenticatedUser caller,
            String key,
            InspectionParameterUpdateDto dto) {
        AccessControl.requireRole(caller, Roles.ADMINISTRATOR);
        ParameterSpec spec = resolveSpec(key);

        if (dto == null || dto.getValue() == null) {
            throw new ServiceException(
                    ServiceException.Type.VALIDATION,
                    "INVALID_PARAMETER_VALUE",
                    "El valor del parámetro es obligatorio.");
        }

        BigDecimal newValue = dto.getValue();
        if (newValue.compareTo(spec.minValue()) < 0 || newValue.compareTo(spec.maxValue()) > 0) {
            throw new ServiceException(
                    ServiceException.Type.VALIDATION,
                    "PARAMETER_OUT_OF_RANGE",
                    "El valor para " + spec.key() + " debe estar entre "
                            + spec.minValue().toPlainString() + " y "
                            + spec.maxValue().toPlainString() + " " + spec.unit() + "."
            );
        }

        if (PARAM_DEFENSE_PERIOD_DAYS.equals(spec.key()) && newValue.stripTrailingZeros().scale() > 0) {
            throw ServiceException.validation("El plazo de descargo debe ser un número entero de días.");
        }
        AppUser adminUser = resolveAdminUser(caller);
        List<InspectionParameter> existingRows = queryRowsForKey(spec.key());

        InspectionParameter currentActive = null;
        for (InspectionParameter row : existingRows) {
            if (row.getValidUntil() == null) {
                currentActive = row;
                break;
            }
        }

        BigDecimal previousValue = currentActive != null && currentActive.getValue() != null
                ? currentActive.getValue()
                : spec.defaultValue();

        OffsetDateTime now = OffsetDateTime.now();
        if (currentActive != null && currentActive.getValidFrom() != null && !now.isAfter(currentActive.getValidFrom())) {
            now = currentActive.getValidFrom().plusNanos(1_000_000);
        }

        // Cerrar todos los registros que estuvieran abiertos sin modificar su valor ni su fecha de inicio.
        for (InspectionParameter row : existingRows) {
            if (row.getValidUntil() == null) {
                OffsetDateTime closeAt = now;
                if (row.getValidFrom() != null && closeAt.isBefore(row.getValidFrom())) {
                    closeAt = row.getValidFrom();
                }
                row.setValidUntil(closeAt);
            }
        }

        InspectionParameter nextRow = new InspectionParameter();
        nextRow.setKey(spec.key());
        nextRow.setValue(newValue);
        nextRow.setUnit(spec.unit());
        nextRow.setValidFrom(now);
        nextRow.setValidUntil(null);
        nextRow.setChangedByUser(adminUser);

        entityManager.persist(nextRow);
        entityManager.flush();

        String performedBy = caller.getEmail() != null && !caller.getEmail().isBlank()
                ? caller.getEmail()
                : (adminUser.getEmail() != null ? adminUser.getEmail() : String.valueOf(caller.getId()));
        String details = "Parámetro " + spec.key()
                + ": valor anterior = " + previousValue.toPlainString() + " " + spec.unit()
                + ", valor nuevo = " + newValue.toPlainString() + " " + spec.unit()
                + " (usuario: " + performedBy + ")";

        entityManager.persist(new AuditLog(
                AUDIT_ACTION_PARAMETER_UPDATED,
                AUDIT_ENTITY_PARAMETER,
                nextRow.getId(),
                performedBy,
                details
        ));

        return buildParameterDto(spec);
    }

    private ParameterSpec resolveSpec(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            throw new ServiceException(
                    ServiceException.Type.VALIDATION,
                    "INVALID_PARAMETER_KEY",
                    "La clave del parámetro es obligatoria.");
        }
        String normalized = rawKey.trim().toUpperCase(Locale.ROOT);
        if ("OVERWEIGHT".equals(normalized) || "EXCESS_WEIGHT".equals(normalized)) {
            normalized = PARAM_OVERWEIGHT_TOLERANCE_KG;
        } else if ("ROUTE_DEVIATION".equals(normalized)) {
            normalized = PARAM_ROUTE_DEVIATION_TOLERANCE_KM;
        }
        ParameterSpec spec = SPECS.get(normalized);
        if (spec == null) {
            throw new ServiceException(
                    ServiceException.Type.NOT_FOUND,
                    "PARAMETER_NOT_FOUND",
                    "Parámetro de fiscalización no encontrado: " + rawKey);
        }
        return spec;
    }

    private List<InspectionParameter> queryRowsForKey(String key) {
        return entityManager.createQuery(
                        "SELECT p FROM InspectionParameter p LEFT JOIN FETCH p.changedByUser"
                                + " WHERE p.key = :key ORDER BY p.validFrom DESC, p.id DESC",
                        InspectionParameter.class)
                .setParameter("key", key)
                .getResultList();
    }

    private InspectionParameterDto buildParameterDto(ParameterSpec spec) {
        List<InspectionParameter> rows = queryRowsForKey(spec.key());
        InspectionParameter activeRow = null;
        for (InspectionParameter row : rows) {
            if (row.getValidUntil() == null) {
                activeRow = row;
                break;
            }
        }

        InspectionParameterDto dto = new InspectionParameterDto();
        dto.setKey(spec.key());
        dto.setName(spec.name());
        dto.setDescription(spec.description());
        dto.setUnit(spec.unit());
        dto.setMinValue(spec.minValue());
        dto.setMaxValue(spec.maxValue());

        if (activeRow != null) {
            dto.setId(activeRow.getId());
            dto.setValue(activeRow.getValue());
            dto.setValidFrom(activeRow.getValidFrom());
            if (activeRow.getChangedByUser() != null) {
                dto.setChangedByUserId(activeRow.getChangedByUser().getId());
                dto.setChangedByEmail(activeRow.getChangedByUser().getEmail());
            }
        } else {
            dto.setValue(spec.defaultValue());
        }

        List<InspectionParameterHistoryDto> history = new ArrayList<>(rows.size());
        for (int i = 0; i < rows.size(); i++) {
            InspectionParameter row = rows.get(i);
            BigDecimal prevValue = (i + 1 < rows.size())
                    ? rows.get(i + 1).getValue()
                    : spec.defaultValue();

            InspectionParameterHistoryDto item = new InspectionParameterHistoryDto();
            item.setId(row.getId());
            item.setKey(row.getKey());
            item.setValue(row.getValue());
            item.setPreviousValue(prevValue);
            item.setUnit(row.getUnit());
            item.setValidFrom(row.getValidFrom());
            item.setValidUntil(row.getValidUntil());
            item.setActive(row.getValidUntil() == null);
            if (row.getChangedByUser() != null) {
                item.setChangedByUserId(row.getChangedByUser().getId());
                item.setChangedByEmail(row.getChangedByUser().getEmail());
            }
            history.add(item);
        }
        dto.setHistory(history);

        return dto;
    }

    private AppUser resolveAdminUser(AuthenticatedUser caller) {
        if (caller == null) {
            throw ServiceException.notFound("El usuario administrador autenticado no existe.");
        }
        if (caller.getId() != null) {
            AppUser byId = entityManager.find(AppUser.class, caller.getId());
            if (byId != null) {
                return byId;
            }
        }
        if (caller.getEmail() != null && !caller.getEmail().isBlank()) {
            List<AppUser> matches = entityManager.createQuery(
                            "SELECT u FROM AppUser u WHERE LOWER(u.email) = :email",
                            AppUser.class)
                    .setParameter("email", caller.getEmail().trim().toLowerCase(Locale.ROOT))
                    .getResultList();
            if (!matches.isEmpty()) {
                return matches.get(0);
            }
        }
        throw ServiceException.notFound("El usuario administrador autenticado no existe.");
    }
}
