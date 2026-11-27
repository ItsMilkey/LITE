package com.example.saveup.dto;

import com.example.saveup.model.enums.TipoActividadColaborativa;
import com.example.saveup.model.enums.TipoRecursoColaborativo;

import java.util.Date;

public record ActividadColaborativaDTO(
        Long id,
        TipoActividadColaborativa tipo,
        TipoRecursoColaborativo tipoRecurso,
        Long recursoId,
        Long operacionId,
        Long invitacionId,
        OperacionColaborativaDTO operacion,
        InvitacionColaborativaDTO invitacion,
        boolean accionRequerida,
        boolean leida,
        Date creadoEn) {
}
