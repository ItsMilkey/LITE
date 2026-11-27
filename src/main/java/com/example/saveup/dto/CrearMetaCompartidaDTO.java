package com.example.saveup.dto;

import com.example.saveup.model.enums.PermisoEdicionCompartida;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record CrearMetaCompartidaDTO(
        @NotBlank @Size(max = 100) String nombre,
        @DecimalMin(value = "0.01") @Digits(integer = 13, fraction = 2) BigDecimal montoObjetivo,
        LocalDate fechaLimite,
        @NotNull PermisoEdicionCompartida permisoEdicion,
        @NotEmpty @Size(max = 20) List<@NotBlank @Email String> emailsInvitados) {
}
