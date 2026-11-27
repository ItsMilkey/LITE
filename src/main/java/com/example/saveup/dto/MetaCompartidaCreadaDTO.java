package com.example.saveup.dto;

import java.util.List;

public record MetaCompartidaCreadaDTO(
        MetaAhorroResponseDTO meta,
        List<InvitacionColaborativaDTO> invitaciones) {
}
