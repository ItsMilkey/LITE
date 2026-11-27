package com.example.saveup.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.List;

/**
 * Salida de una deuda grupal con reasignación explícita de la
 * responsabilidad pendiente de quien sale. Si la persona no tiene saldo
 * pendiente, `reasignaciones` va vacía y la salida es inmediata.
 */
public record SalirDeudaGrupalDTO(
        @Size(max = 9) List<@Valid ReasignacionDTO> reasignaciones) {

    public record ReasignacionDTO(
            @NotBlank @Email String email,
            @NotNull @DecimalMin(value = "0.01") @Digits(integer = 13, fraction = 2) BigDecimal monto) {
    }
}
