package com.example.saveup.repository;

import com.example.saveup.model.CambioResponsabilidadGrupal;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CambioResponsabilidadGrupalRepository extends JpaRepository<CambioResponsabilidadGrupal, Long> {
    List<CambioResponsabilidadGrupal> findByOperacionId(Long operacionId);
}
