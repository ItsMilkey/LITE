package com.example.saveup.dto;

import com.example.saveup.model.enums.DireccionDeudaDirecta;
import com.example.saveup.model.enums.PermisoEdicionCompartida;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record CrearDeudaDirectaDTO(
        @NotBlank @Size(max = 100) String nombre,
        @Size(max = 255) String descripcion,
        @NotNull @DecimalMin(value = "0.01") @Digits(integer = 13, fraction = 2) BigDecimal monto,
        @NotNull DireccionDeudaDirecta direccion,
        @NotBlank @Email String emailContraparte,
        @NotNull PermisoEdicionCompartida permisoEdicion) {
}
