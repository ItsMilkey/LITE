package com.example.saveup.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@Schema(description = "Entrada básica de monto fijo por cuota y plazo, sin intereses ni costos separados.",
        example = "{\"valorCuota\":15000.00,\"cantidadCuotas\":24,\"fechaPrimeraCuota\":\"2026-12-05\"}")
public class CuotaFijaInput {

    @NotNull(message = "El valor de cuota es obligatorio")
    @Positive(message = "El valor de cuota debe ser mayor a 0")
    @Digits(integer = 13, fraction = 2,
            message = "El valor de cuota debe tener como máximo 13 enteros y 2 decimales")
    @Schema(description = "Monto fijo que se paga en cada período, con escala 2.",
            requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0.01", maximum = "9999999999999.99")
    private BigDecimal valorCuota;

    @NotNull(message = "La cantidad de cuotas es obligatoria")
    @Min(value = 1, message = "La cantidad de cuotas debe ser al menos 1")
    @Max(value = 360, message = "La cantidad de cuotas no puede superar 360")
    @Schema(description = "Cantidad total de cuotas, entre 1 y 360.",
            requiredMode = Schema.RequiredMode.REQUIRED, minimum = "1", maximum = "360")
    private Integer cantidadCuotas;

    @Schema(description = "Fecha opcional de vencimiento de la primera cuota, formato yyyy-MM-dd.", format = "date")
    private LocalDate fechaPrimeraCuota;
}
