package com.example.saveup.model;

import com.example.saveup.model.enums.EstadoParticipanteMeta;
import com.example.saveup.model.enums.PermisoEdicionCompartida;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.util.Date;

@Entity
@Table(name = "PARTICIPANTE_META", uniqueConstraints = @UniqueConstraint(
        name = "UQ_PARTICIPANTE_META", columnNames = {"META_ID", "USUARIO_ID"}))
@Getter
@Setter
public class ParticipanteMeta {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "META_ID", nullable = false)
    private MetaAhorro meta;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "USUARIO_ID", nullable = false)
    private Usuario usuario;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoParticipanteMeta estado;

    @Enumerated(EnumType.STRING)
    @Column(name = "PERMISO_EDICION", nullable = false, length = 20)
    private PermisoEdicionCompartida permisoEdicion;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "CREADO_EN", nullable = false, updatable = false)
    private Date creadoEn;

    @PrePersist
    void crearFecha() {
        if (creadoEn == null) creadoEn = new Date();
    }
}
