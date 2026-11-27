package com.example.saveup.repository;

import com.example.saveup.model.ParticipanteDeudaGrupal;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ParticipanteDeudaGrupalRepository extends JpaRepository<ParticipanteDeudaGrupal, Long> {
    Optional<ParticipanteDeudaGrupal> findByDeudaIdAndUsuarioRut(Long deudaId, String rut);

    List<ParticipanteDeudaGrupal> findByDeudaIdOrderByCreadoEnAscIdAsc(Long deudaId);

    List<ParticipanteDeudaGrupal> findByDeudaIdAndEstado(Long deudaId,
            com.example.saveup.model.enums.EstadoParticipanteDeudaGrupal estado);

    List<ParticipanteDeudaGrupal> findByUsuarioRutAndEstado(String rut,
            com.example.saveup.model.enums.EstadoParticipanteDeudaGrupal estado);
}
