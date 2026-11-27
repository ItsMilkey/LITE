package com.example.saveup.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Propone registrar una deuda directa por el adelanto de un pago grupal:
 * quien desembolsó más de lo que se le imputó deja constancia de la
 * diferencia, y la otra persona la acepta como cualquier deuda directa.
 */
public record RegistrarAdelantoDTO(
        @NotBlank @Email String email,
        @Size(max = 255) String descripcion) {
}
