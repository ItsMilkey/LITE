package com.example.saveup.model;

import com.example.saveup.model.enums.EstadoDeudaDirecta;
import com.example.saveup.model.enums.PermisoEdicionCompartida;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.Date;

@Entity
@Table(name = "DEUDA_DIRECTA")
@Getter
@Setter
public class DeudaDirecta {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nombre;

    @Column(length = 255)
    private String descripcion;

    @Column(name = "MONTO_ORIGINAL", nullable = false, precision = 19, scale = 2)
    private BigDecimal montoOriginal;

    @Column(name = "SALDO_PENDIENTE", nullable = false, precision = 19, scale = 2)
    private BigDecimal saldoPendiente;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "DEUDOR_ID")
    private Usuario deudor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ACREEDOR_ID")
    private Usuario acreedor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "CREADOR_ID", nullable = false)
    private Usuario creador;

    @Column(name = "CREADOR_ES_DEUDOR", nullable = false)
    private boolean creadorEsDeudor;

    @Enumerated(EnumType.STRING)
    @Column(name = "PERMISO_EDICION", nullable = false, length = 20)
    private PermisoEdicionCompartida permisoEdicion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoDeudaDirecta estado;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "CREADO_EN", nullable = false, updatable = false)
    private Date creadoEn;

    /**
     * Procedencia del adelanto: deuda directa generada a partir de un pago
     * grupal donde quien pagó desembolsó más de lo que se le imputó.
     */
    @Column(name = "ORIGEN_DEUDA_GRUPAL_ID")
    private Long origenDeudaGrupalId;

    @Column(name = "ORIGEN_OPERACION_ID")
    private Long origenOperacionId;

    @PrePersist
    void crearFecha() {
        if (creadoEn == null) creadoEn = new Date();
    }
}
