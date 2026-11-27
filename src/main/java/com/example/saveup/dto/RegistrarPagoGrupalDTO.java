package com.example.saveup.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.List;

/**
 * Pago real a un acreedor externo con imputación de responsabilidades.
 *
 * `monto` es lo que salió del bolsillo de quien registra; `imputaciones`
 * reparte ese importe entre participantes (suma exacta). Lo imputado a la
 * propia persona se aplica de inmediato; lo imputado a otras queda
 * pendiente hasta su confirmación.
 */
public record RegistrarPagoGrupalDTO(
        @NotNull @DecimalMin(value = "0.01") @Digits(integer = 13, fraction = 2) BigDecimal monto,
        @NotBlank @Size(max = 255) String descripcion,
        @NotEmpty @Size(max = 10) List<@Valid ImputacionDTO> imputaciones) {

    public record ImputacionDTO(
            @NotBlank @Email String email,
            @NotNull @DecimalMin(value = "0.01") @Digits(integer = 13, fraction = 2) BigDecimal monto) {
    }
}
