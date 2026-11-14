package com.example.saveup.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

/** Nueva fecha de la primera cuota de una deuda (T10d, corrección de fechas). */
@Schema(description = "Fecha de la primera cuota de una deuda.")
public record FechaPrimeraCuotaDTO(
        @Schema(description = "Fecha de la primera cuota (yyyy-MM-dd).",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "La fecha de la primera cuota es obligatoria")
        LocalDate fechaPrimeraCuota) {
}
