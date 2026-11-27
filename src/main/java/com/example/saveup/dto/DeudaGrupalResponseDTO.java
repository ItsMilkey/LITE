package com.example.saveup.dto;

import com.example.saveup.model.enums.EstadoDeudaGrupal;
import com.example.saveup.model.enums.EstadoParticipanteDeudaGrupal;
import com.example.saveup.model.enums.PermisoEdicionCompartida;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Date;
import java.util.List;

public record DeudaGrupalResponseDTO(
        Long id,
        String nombre,
        String descripcion,
        String acreedorExterno,
        BigDecimal montoTotal,
        BigDecimal saldoPendiente,
        EstadoDeudaGrupal estado,
        PermisoEdicionCompartida permisoEdicion,
        String nombreCreador,
        boolean creadorActual,
        boolean participanteActual,
        BigDecimal miResponsabilidadPendiente,
        List<ParticipanteDeudaGrupalDTO> participantes,
        List<CuotaGrupalResponseDTO> cuotas,
        Date creadoEn,
        List<InvitacionColaborativaDTO> invitacionesPendientes) {

    public record ParticipanteDeudaGrupalDTO(
            Long id,
            String nombre,
            String email,
            BigDecimal responsabilidadOriginal,
            BigDecimal responsabilidadPendiente,
            EstadoParticipanteDeudaGrupal estado,
            boolean actual) {
    }

    public record CuotaGrupalResponseDTO(
            int numero,
            BigDecimal monto,
            LocalDate fechaVencimiento) {
    }
}
