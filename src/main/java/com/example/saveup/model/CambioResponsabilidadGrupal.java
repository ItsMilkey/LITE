package com.example.saveup.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Nuevo pendiente propuesto para un participante dentro de un cambio de
 * reparto o de una salida con reasignación de una deuda grupal.
 */
@Entity
@Table(name = "CAMBIO_RESPONSABILIDAD_GRUPAL")
@Getter
@Setter
public class CambioResponsabilidadGrupal {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "OPERACION_ID", nullable = false)
    private OperacionColaborativa operacion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "USUARIO_ID", nullable = false)
    private Usuario usuario;

    @Column(name = "NUEVO_PENDIENTE", nullable = false, precision = 19, scale = 2)
    private BigDecimal nuevoPendiente;
}
