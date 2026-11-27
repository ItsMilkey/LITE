package com.example.saveup.dto;

import java.math.BigDecimal;

/** Monto asociado a una persona dentro de una operación grupal. */
public record MontoParticipanteDTO(
        String email,
        String nombre,
        BigDecimal monto) {
}
