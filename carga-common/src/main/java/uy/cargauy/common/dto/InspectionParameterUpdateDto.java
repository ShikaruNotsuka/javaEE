package uy.cargauy.common.dto;

import java.io.Serializable;
import java.math.BigDecimal;

public class InspectionParameterUpdateDto implements Serializable {

    private static final long serialVersionUID = 1L;

    private BigDecimal value;
    private BigDecimal parameterValue;

    public InspectionParameterUpdateDto() {
    }

    public InspectionParameterUpdateDto(BigDecimal value) {
        this.value = value;
    }

    public BigDecimal getValue() {
        return value != null ? value : parameterValue;
    }

    public void setValue(BigDecimal value) {
        this.value = value;
    }

    public BigDecimal getParameterValue() {
        return parameterValue;
    }

    public void setParameterValue(BigDecimal parameterValue) {
        this.parameterValue = parameterValue;
    }
}
