package com.example.saveup.dto;

import com.example.saveup.model.enums.EstadoInvitacionColaborativa;
import com.example.saveup.model.enums.TipoRecursoColaborativo;

import java.util.Date;
import java.math.BigDecimal;
import java.time.LocalDate;

public record InvitacionColaborativaDTO(
        Long id,
        TipoRecursoColaborativo tipoRecurso,
        Long recursoId,
        String nombreRecurso,
        String nombreCreador,
        String emailInvitado,
        String deudorNombre,
        String acreedorNombre,
        BigDecimal monto,
        BigDecimal montoObjetivo,
        LocalDate fechaLimite,
        EstadoInvitacionColaborativa estado,
        Date expiraEn,
        String codigo,
        String acreedorExterno,
        BigDecimal montoTotal,
        BigDecimal responsabilidadInvitada) {
}
