package com.example.saveup.repository;

import com.example.saveup.model.OperacionColaborativa;
import com.example.saveup.model.enums.EstadoOperacionColaborativa;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface OperacionColaborativaRepository extends JpaRepository<OperacionColaborativa, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM OperacionColaborativa o WHERE o.id = :id")
    java.util.Optional<OperacionColaborativa> findByIdForUpdate(@Param("id") Long id);

    List<OperacionColaborativa> findByTipoRecursoAndRecursoIdOrderByCreadoEnDescIdDesc(
            com.example.saveup.model.enums.TipoRecursoColaborativo tipo, Long recursoId);
    List<OperacionColaborativa> findByTipoRecursoAndRecursoIdAndEstado(
            com.example.saveup.model.enums.TipoRecursoColaborativo tipo, Long recursoId,
            EstadoOperacionColaborativa estado);
    List<OperacionColaborativa> findByEstadoAndTipoRecursoAndRecursoId(
            EstadoOperacionColaborativa estado,
            com.example.saveup.model.enums.TipoRecursoColaborativo tipo, Long recursoId);
}
