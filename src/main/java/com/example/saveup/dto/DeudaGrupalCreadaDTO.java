package com.example.saveup.dto;

import java.util.List;

public record DeudaGrupalCreadaDTO(
        DeudaGrupalResponseDTO deuda,
        List<InvitacionColaborativaDTO> invitaciones) {
}
