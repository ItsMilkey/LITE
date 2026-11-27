package com.example.saveup.repository;

import com.example.saveup.model.ImputacionPagoGrupal;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ImputacionPagoGrupalRepository extends JpaRepository<ImputacionPagoGrupal, Long> {
    List<ImputacionPagoGrupal> findByOperacionId(Long operacionId);
}
