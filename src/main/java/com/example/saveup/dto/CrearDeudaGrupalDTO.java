package com.example.saveup.dto;

import com.example.saveup.model.enums.PermisoEdicionCompartida;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Alta de una deuda compartida con un acreedor externo.
 *
 * `participantes` incluye a la persona creadora (su propio correo con su
 * responsabilidad) y a cada invitado con el monto que responderá. La suma de
 * responsabilidades debe coincidir con `montoTotal`; si se envían `cuotas`,
 * su suma también debe coincidir (calendario descriptivo de pagos acordados).
 */
public record CrearDeudaGrupalDTO(
        @NotBlank @Size(max = 100) String nombre,
        @Size(max = 255) String descripcion,
        @NotBlank @Size(max = 100) String acreedorExterno,
        @NotNull @DecimalMin(value = "0.01") @Digits(integer = 13, fraction = 2) BigDecimal montoTotal,
        @NotNull PermisoEdicionCompartida permisoEdicion,
        @NotEmpty @Size(max = 10) List<@Valid ResponsabilidadParticipanteDTO> participantes,
        @Size(max = 36) List<@Valid CuotaGrupalDTO> cuotas) {

    public record ResponsabilidadParticipanteDTO(
            @NotBlank @Email String email,
            @NotNull @DecimalMin(value = "0.01") @Digits(integer = 13, fraction = 2) BigDecimal monto) {
    }

    public record CuotaGrupalDTO(
            @NotNull @DecimalMin(value = "0.01") @Digits(integer = 13, fraction = 2) BigDecimal monto,
            @NotNull LocalDate fechaVencimiento) {
    }
}
