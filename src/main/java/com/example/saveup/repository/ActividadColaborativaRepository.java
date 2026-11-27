package com.example.saveup.repository;

import com.example.saveup.model.ActividadColaborativa;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.List;

public interface ActividadColaborativaRepository extends JpaRepository<ActividadColaborativa, Long> {
    List<ActividadColaborativa> findByUsuarioRutOrderByCreadoEnDescIdDesc(String rut);
    Optional<ActividadColaborativa> findByIdAndUsuarioRut(Long id, String rut);
    List<ActividadColaborativa> findByOperacionId(Long operacionId);
    List<ActividadColaborativa> findByInvitacionId(Long invitacionId);
}
