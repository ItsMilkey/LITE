package com.example.saveup.repository;

import com.example.saveup.model.AsignacionGastoMeta;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AsignacionGastoMetaRepository extends JpaRepository<AsignacionGastoMeta, Long> {
    List<AsignacionGastoMeta> findByOperacionId(Long operacionId);
    List<AsignacionGastoMeta> findByOperacionTipoRecursoAndOperacionRecursoId(
            com.example.saveup.model.enums.TipoRecursoColaborativo tipo, Long recursoId);
}
