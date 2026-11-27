package com.example.saveup.dto;

import jakarta.validation.constraints.NotBlank;

public record AceptarInvitacionDTO(@NotBlank String codigo) {
}
