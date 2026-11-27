package com.example.saveup.repository;

import com.example.saveup.model.DeudaDirecta;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface DeudaDirectaRepository extends JpaRepository<DeudaDirecta, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM DeudaDirecta d WHERE d.id = :id")
    java.util.Optional<DeudaDirecta> findByIdForUpdate(@Param("id") Long id);

    List<DeudaDirecta> findByDeudorRutOrAcreedorRutOrderByCreadoEnDesc(String deudorRut, String acreedorRut);
    void deleteByDeudorRutOrAcreedorRut(String deudorRut, String acreedorRut);
}
