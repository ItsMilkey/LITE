package com.example.saveup.model;

import com.example.saveup.model.enums.EstadoInvitacionColaborativa;
import com.example.saveup.model.enums.PermisoEdicionCompartida;
import com.example.saveup.model.enums.TipoRecursoColaborativo;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.util.Date;

@Entity
@Table(name = "INVITACION_COLABORATIVA")
@Getter
@Setter
public class InvitacionColaborativa {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "CODIGO_HASH", nullable = false, unique = true, length = 64)
    private String codigoHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "TIPO_RECURSO", nullable = false, length = 20)
    private TipoRecursoColaborativo tipoRecurso;

    @Column(name = "RECURSO_ID", nullable = false)
    private Long recursoId;

    @Column(name = "EMAIL_INVITADO", nullable = false, length = 255)
    private String emailInvitado;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "CREADOR_ID", nullable = false)
    private Usuario creador;

    @Enumerated(EnumType.STRING)
    @Column(name = "PERMISO_EDICION", nullable = false, length = 20)
    private PermisoEdicionCompartida permisoEdicion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoInvitacionColaborativa estado;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "CREADO_EN", nullable = false, updatable = false)
    private Date creadoEn;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "EXPIRA_EN", nullable = false)
    private Date expiraEn;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ACEPTADO_POR")
    private Usuario aceptadoPor;

    /**
     * Responsabilidad ofrecida al invitado: solo se usa en invitaciones a
     * deudas grupales y es la que se fija al aceptar.
     */
    @Column(name = "RESPONSABILIDAD_INVITADA", precision = 19, scale = 2)
    private java.math.BigDecimal responsabilidadInvitada;

    @PrePersist
    void crearFecha() {
        if (creadoEn == null) creadoEn = new Date();
    }
}
