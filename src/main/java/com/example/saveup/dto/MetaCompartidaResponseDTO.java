package com.example.saveup.dto;

import com.example.saveup.model.enums.PermisoEdicionCompartida;
import com.example.saveup.model.enums.EstadoMetaCompartida;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record MetaCompartidaResponseDTO(
        Long id,
        String nombre,
        BigDecimal montoObjetivo,
        LocalDate fechaLimite,
        BigDecimal montoActual,
        EstadoMetaCompartida estado,
        PermisoEdicionCompartida permisoEdicion,
        List<ParticipanteMetaDTO> participantes,
        List<InvitacionColaborativaDTO> invitacionesPendientes) {
}
