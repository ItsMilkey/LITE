package com.example.saveup.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record RegistrarOperacionColaborativaDTO(
        @NotNull @DecimalMin(value = "0.01") @Digits(integer = 13, fraction = 2) BigDecimal monto,
        @NotBlank @Size(max = 255) String descripcion,
        @Email String emailAtribucion) {
}
