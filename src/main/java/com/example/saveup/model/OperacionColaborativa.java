package com.example.saveup.model;

import com.example.saveup.model.enums.EstadoOperacionColaborativa;
import com.example.saveup.model.enums.TipoOperacionColaborativa;
import com.example.saveup.model.enums.TipoRecursoColaborativo;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.Date;

@Entity
@Table(name = "OPERACION_COLABORATIVA")
@Getter
@Setter
public class OperacionColaborativa {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "TIPO_RECURSO", nullable = false, length = 20)
    private TipoRecursoColaborativo tipoRecurso;

    @Column(name = "RECURSO_ID", nullable = false)
    private Long recursoId;

    @Enumerated(EnumType.STRING)
    @Column(name = "TIPO_OPERACION", nullable = false, length = 24)
    private TipoOperacionColaborativa tipoOperacion;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal monto;

    @Column(name = "NUEVO_MONTO_OBJETIVO", precision = 19, scale = 2)
    private BigDecimal nuevoMontoObjetivo;

    @Column(name = "NUEVA_FECHA_LIMITE")
    private java.time.LocalDate nuevaFechaLimite;

    @Column(name = "NUEVO_SALDO_PENDIENTE", precision = 19, scale = 2)
    private BigDecimal nuevoSaldoPendiente;

    @Column(name = "CANCELAR_META", nullable = false)
    private boolean cancelarMeta;

    @Column(nullable = false, length = 255)
    private String descripcion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "REGISTRADO_POR", nullable = false)
    private Usuario registradoPor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ATRIBUIDO_A")
    private Usuario atribuidoA;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoOperacionColaborativa estado;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "CREADO_EN", nullable = false, updatable = false)
    private Date creadoEn;

    @PrePersist
    void crearFecha() {
        if (creadoEn == null) creadoEn = new Date();
    }
}
