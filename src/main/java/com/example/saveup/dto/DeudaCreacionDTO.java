package com.example.saveup.dto;

import com.example.saveup.model.enums.TipoDeuda;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import java.math.BigDecimal;

@Data
@Schema(description = "Datos para crear o editar una deuda. Además de nombre, se acepta exactamente una entrada "
        + "financiera: condiciones, el formato histórico montoTotal + cantidadCuotas, o cuotaFija.")
public class DeudaCreacionDTO {

    @NotBlank(message = "El nombre de la deuda es obligatorio")
    @Schema(description = "Nombre de la deuda.", requiredMode = Schema.RequiredMode.REQUIRED)
    private String nombre;

    @Schema(description = "Descripción opcional de la deuda.")
    private String descripcion; // Opcional, sin validación de no nulo

    @Schema(description = "Tipo de deuda. Si se omite, el servicio usa OTRO.")
    private TipoDeuda tipoDeuda;

    @Min(value = 0, message = "Las cuotas pagadas previas deben ser mayores o iguales a cero")
    @Schema(description = "Cuotas ya pagadas antes de registrar la deuda.", defaultValue = "0")
    private Integer cuotasPagadasPrevias = 0;

    @Valid
    @Schema(description = "Entrada avanzada de condiciones del crédito. Mutuamente excluyente con cuotaFija "
            + "y con el formato histórico montoTotal/cantidadCuotas.")
    private CondicionesCreditoInput condiciones;

    @Valid
    @Schema(description = "Entrada alternativa básica: monto fijo por cuota y plazo sin interés adicional. "
            + "No se combina con condiciones ni con montoTotal/cantidadCuotas.")
    private CuotaFijaInput cuotaFija;

    @Positive(message = "El monto total debe ser un número positivo")
    @Digits(integer = 13, fraction = 2, message = "El monto total debe tener como máximo 13 enteros y 2 decimales")
    @Schema(description = "Formato histórico: total a pagar, con escala 2. Se usa junto con cantidadCuotas "
            + "y es mutuamente excluyente con condiciones y cuotaFija.")
    private BigDecimal montoTotal;

    @Positive(message = "La cantidad de cuotas debe ser un número positivo")
    @Schema(description = "Formato histórico: cantidad total de cuotas, entre 1 y 360.")
    private Integer cantidadCuotas;
}
