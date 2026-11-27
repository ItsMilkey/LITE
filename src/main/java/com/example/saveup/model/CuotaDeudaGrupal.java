package com.example.saveup.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Cuota acordada con el acreedor externo de una deuda grupal.
 *
 * El calendario es descriptivo: pacta montos y fechas, no pagos realizados.
 * El saldo de la deuda solo baja con pagos reales registrados.
 */
@Entity
@Table(name = "CUOTA_DEUDA_GRUPAL")
@Getter
@Setter
public class CuotaDeudaGrupal {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "DEUDA_ID", nullable = false)
    private DeudaGrupal deuda;

    @Column(nullable = false)
    private int numero;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal monto;

    @Column(name = "FECHA_VENCIMIENTO", nullable = false)
    private LocalDate fechaVencimiento;
}
