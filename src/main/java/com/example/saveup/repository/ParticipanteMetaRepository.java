package com.example.saveup.repository;

import com.example.saveup.model.ParticipanteMeta;
import com.example.saveup.model.enums.EstadoParticipanteMeta;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ParticipanteMetaRepository extends JpaRepository<ParticipanteMeta, Long> {
    List<ParticipanteMeta> findByMetaIdAndEstado(Long metaId, EstadoParticipanteMeta estado);
    List<ParticipanteMeta> findByUsuarioRutAndEstado(String rut, EstadoParticipanteMeta estado);
    Optional<ParticipanteMeta> findByMetaIdAndUsuarioRut(Long metaId, String rut);
    Optional<ParticipanteMeta> findFirstByMetaIdAndEstadoOrderByIdAsc(
            Long metaId, EstadoParticipanteMeta estado);
    void deleteByUsuarioRut(String rut);
}
