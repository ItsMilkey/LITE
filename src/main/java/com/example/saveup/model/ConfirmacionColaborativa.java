package com.example.saveup.model;

import com.example.saveup.model.enums.EstadoConfirmacionColaborativa;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.util.Date;

@Entity
@Table(name = "CONFIRMACION_COLABORATIVA", uniqueConstraints = @UniqueConstraint(
        name = "UQ_CONFIRMACION_OPERACION_USUARIO", columnNames = {"OPERACION_ID", "USUARIO_ID"}))
@Getter
@Setter
public class ConfirmacionColaborativa {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "OPERACION_ID", nullable = false)
    private OperacionColaborativa operacion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "USUARIO_ID", nullable = false)
    private Usuario usuario;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoConfirmacionColaborativa estado;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "RESPONDIDO_EN")
    private Date respondidoEn;
}
