package com.example.saveup.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Imputación de un pago grupal: cuánto del importe pagado reduce la
 * responsabilidad pendiente de cada participante.
 */
@Entity
@Table(name = "IMPUTACION_PAGO_GRUPAL")
@Getter
@Setter
public class ImputacionPagoGrupal {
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
