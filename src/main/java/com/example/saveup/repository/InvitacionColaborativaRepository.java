package com.example.saveup.repository;

import com.example.saveup.model.InvitacionColaborativa;
import com.example.saveup.model.enums.EstadoInvitacionColaborativa;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface InvitacionColaborativaRepository extends JpaRepository<InvitacionColaborativa, Long> {
    Optional<InvitacionColaborativa> findByCodigoHash(String codigoHash);
    List<InvitacionColaborativa> findByEmailInvitadoIgnoreCaseAndEstadoOrderByCreadoEnDesc(
            String email, EstadoInvitacionColaborativa estado);
    List<InvitacionColaborativa> findByTipoRecursoAndRecursoIdAndEstado(
            com.example.saveup.model.enums.TipoRecursoColaborativo tipo,
            Long recursoId,
            EstadoInvitacionColaborativa estado);
    List<InvitacionColaborativa> findByTipoRecursoAndRecursoId(
            com.example.saveup.model.enums.TipoRecursoColaborativo tipo, Long recursoId);
}
