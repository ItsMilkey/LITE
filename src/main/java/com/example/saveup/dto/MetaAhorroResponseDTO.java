package com.example.saveup.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import com.example.saveup.model.enums.EstadoMetaCompartida;

@Data
@Schema(description = "Meta de ahorro del usuario.")
public class MetaAhorroResponseDTO {
    @Schema(description = "Identificador de la meta.", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "Nombre de la meta.", requiredMode = Schema.RequiredMode.REQUIRED)
    private String nombre;

    @Schema(description = "Monto objetivo, con escala 2. Puede ser nulo en la meta por defecto 'Ahorros'.",
            nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private BigDecimal montoObjetivo;

    @Schema(description = "Fecha límite en formato yyyy-MM-dd. Puede ser nula en la meta por defecto.",
            nullable = true)
    private LocalDate fechaLimite;

    // Campo calculado en el servicio (ahora persistido)
    @Schema(description = "Monto ahorrado actualmente, con escala 2.", requiredMode = Schema.RequiredMode.REQUIRED)
    private BigDecimal montoActual;

    @Schema(description = "Indica si la meta se gestiona mediante colaboraciones.", requiredMode = Schema.RequiredMode.REQUIRED)
    private boolean compartida;

    @Schema(description = "Estado de la meta compartida; nulo en metas individuales.", nullable = true)
    private EstadoMetaCompartida estadoCompartida;
}
