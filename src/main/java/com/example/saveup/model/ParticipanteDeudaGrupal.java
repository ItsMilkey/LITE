package com.example.saveup.model;

import com.example.saveup.model.enums.EstadoParticipanteDeudaGrupal;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.Date;

/**
 * Participante de una deuda grupal con su responsabilidad.
 *
 * La responsabilidad original queda fija al aceptar; la pendiente solo baja
 * con pagos confirmados y cambia con repartos o salidas confirmados.
 */
@Entity
@Table(name = "PARTICIPANTE_DEUDA_GRUPAL")
@Getter
@Setter
public class ParticipanteDeudaGrupal {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "DEUDA_ID", nullable = false)
    private DeudaGrupal deuda;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "USUARIO_ID", nullable = false)
    private Usuario usuario;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoParticipanteDeudaGrupal estado;

    @Column(name = "RESPONSABILIDAD_ORIGINAL", nullable = false, precision = 19, scale = 2)
    private BigDecimal responsabilidadOriginal;

    @Column(name = "RESPONSABILIDAD_PENDIENTE", nullable = false, precision = 19, scale = 2)
    private BigDecimal responsabilidadPendiente;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "CREADO_EN", nullable = false, updatable = false)
    private Date creadoEn;

    @PrePersist
    void crearFecha() {
        if (creadoEn == null) creadoEn = new Date();
    }
}
