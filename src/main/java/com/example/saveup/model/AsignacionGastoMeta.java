package com.example.saveup.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "ASIGNACION_GASTO_META", uniqueConstraints = @UniqueConstraint(
        name = "UQ_ASIGNACION_GASTO_META", columnNames = {"OPERACION_ID", "USUARIO_ID"}))
@Getter
@Setter
public class AsignacionGastoMeta {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "OPERACION_ID", nullable = false)
    private OperacionColaborativa operacion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "USUARIO_ID", nullable = false)
    private Usuario usuario;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal monto;
}
