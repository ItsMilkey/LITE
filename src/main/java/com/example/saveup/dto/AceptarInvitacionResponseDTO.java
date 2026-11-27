package com.example.saveup.dto;

import com.example.saveup.model.enums.TipoRecursoColaborativo;

public record AceptarInvitacionResponseDTO(
        TipoRecursoColaborativo tipoRecurso,
        Long recursoId,
        String nombreRecurso) {
}
