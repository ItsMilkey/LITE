package com.example.saveup.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ProponerCambioMetaDTO(
        @DecimalMin(value = "0.01") @Digits(integer = 13, fraction = 2) BigDecimal montoObjetivo,
        LocalDate fechaLimite) {
}
