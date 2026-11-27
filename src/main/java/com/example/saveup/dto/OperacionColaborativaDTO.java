package com.example.saveup.dto;

import com.example.saveup.model.enums.EstadoOperacionColaborativa;
import com.example.saveup.model.enums.TipoOperacionColaborativa;
import com.example.saveup.model.enums.TipoRecursoColaborativo;

import java.math.BigDecimal;
import java.util.Date;

public record OperacionColaborativaDTO(
        Long id,
        TipoRecursoColaborativo tipoRecurso,
        Long recursoId,
        TipoOperacionColaborativa tipo,
        BigDecimal monto,
        String descripcion,
        String registradoPor,
        String atribuidoA,
        EstadoOperacionColaborativa estado,
        Date creadoEn,
        BigDecimal nuevoMontoObjetivo,
        java.time.LocalDate nuevaFechaLimite,
        BigDecimal nuevoSaldoPendiente,
        boolean cancelarMeta,
        java.util.List<AtribucionMetaDTO> atribuciones,
        java.util.List<MontoParticipanteDTO> imputacionesPago,
        java.util.List<MontoParticipanteDTO> cambiosResponsabilidad) {
}
