package com.example.saveup.model;

import com.example.saveup.model.enums.TipoActividadColaborativa;
import com.example.saveup.model.enums.TipoRecursoColaborativo;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.util.Date;

@Entity
@Table(name = "ACTIVIDAD_COLABORATIVA")
@Getter
@Setter
public class ActividadColaborativa {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "USUARIO_ID", nullable = false)
    private Usuario usuario;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private TipoActividadColaborativa tipo;

    @Enumerated(EnumType.STRING)
    @Column(name = "TIPO_RECURSO", nullable = false, length = 20)
    private TipoRecursoColaborativo tipoRecurso;

    @Column(name = "RECURSO_ID", nullable = false)
    private Long recursoId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "OPERACION_ID")
    private OperacionColaborativa operacion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "INVITACION_ID")
    private InvitacionColaborativa invitacion;

    @Column(name = "ACCION_REQUERIDA", nullable = false)
    private boolean accionRequerida;

    @Column(nullable = false)
    private boolean leida;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "CREADO_EN", nullable = false, updatable = false)
    private Date creadoEn;

    @PrePersist
    void crearFecha() {
        if (creadoEn == null) creadoEn = new Date();
    }
}
