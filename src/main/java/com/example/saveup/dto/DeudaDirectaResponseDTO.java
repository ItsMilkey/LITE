package com.example.saveup.dto;

import com.example.saveup.model.enums.EstadoDeudaDirecta;
import com.example.saveup.model.enums.PermisoEdicionCompartida;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

public record DeudaDirectaResponseDTO(
        Long id,
        String nombre,
        String descripcion,
        BigDecimal montoOriginal,
        BigDecimal saldoPendiente,
        String deudorNombre,
        String acreedorNombre,
        String deudorEmail,
        String acreedorEmail,
        boolean yoSoyDeudor,
        boolean yoSoyAcreedor,
        boolean creadorActual,
        EstadoDeudaDirecta estado,
        PermisoEdicionCompartida permisoEdicion,
        Date creadoEn,
        InvitacionColaborativaDTO invitacion,
        List<InvitacionColaborativaDTO> invitacionesPendientes) {
}
