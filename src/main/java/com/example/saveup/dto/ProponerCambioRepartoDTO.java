package com.example.saveup.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.List;

/**
 * Propuesta de nuevo reparto de las responsabilidades PENDIENTES de una
 * deuda grupal. Debe incluir a cada participante activo exactamente una
 * vez y sumar el total pendiente vigente.
 */
public record ProponerCambioRepartoDTO(
        @NotEmpty @Size(max = 10) List<@Valid ResponsabilidadDTO> responsabilidades) {

    public record ResponsabilidadDTO(
            @NotBlank @Email String email,
            @NotNull @DecimalMin(value = "0") @Digits(integer = 13, fraction = 2) BigDecimal monto) {
    }
}
