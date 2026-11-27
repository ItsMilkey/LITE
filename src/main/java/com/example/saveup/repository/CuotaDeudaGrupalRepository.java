package com.example.saveup.repository;

import com.example.saveup.model.CuotaDeudaGrupal;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CuotaDeudaGrupalRepository extends JpaRepository<CuotaDeudaGrupal, Long> {
    List<CuotaDeudaGrupal> findByDeudaIdOrderByNumeroAsc(Long deudaId);
}
