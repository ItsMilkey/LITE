package com.example.saveup.repository;

import com.example.saveup.model.MetaAhorro;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import java.util.List;

@Repository
public interface MetaAhorroRepository extends JpaRepository<MetaAhorro, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM MetaAhorro m WHERE m.id = :id")
    java.util.Optional<MetaAhorro> findByIdForUpdate(@Param("id") Long id);

    List<MetaAhorro> findByUsuarioRut(String rut);

    // T9.2: las metas del usuario se borran junto con su cuenta.
    void deleteByUsuarioRut(String rut);

    @Query("SELECT COALESCE(SUM(m.monto), 0) FROM Movimiento m WHERE m.metaAhorro.id = :metaId")
    java.math.BigDecimal findTotalAhorradoByMetaId(@Param("metaId") Long metaId);
}
