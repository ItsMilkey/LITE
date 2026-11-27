package com.example.saveup.repository;

import com.example.saveup.model.DeudaGrupal;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface DeudaGrupalRepository extends JpaRepository<DeudaGrupal, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM DeudaGrupal d WHERE d.id = :id")
    java.util.Optional<DeudaGrupal> findByIdForUpdate(@Param("id") Long id);
}
