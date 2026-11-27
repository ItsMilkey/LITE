package com.example.saveup.repository;

import com.example.saveup.model.ConfirmacionColaborativa;
import com.example.saveup.model.enums.EstadoConfirmacionColaborativa;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ConfirmacionColaborativaRepository extends JpaRepository<ConfirmacionColaborativa, Long> {
    List<ConfirmacionColaborativa> findByOperacionId(Long operacionId);
    Optional<ConfirmacionColaborativa> findByOperacionIdAndUsuarioRut(Long operacionId, String rut);
    List<ConfirmacionColaborativa> findByUsuarioRutAndEstado(String rut, EstadoConfirmacionColaborativa estado);
}
