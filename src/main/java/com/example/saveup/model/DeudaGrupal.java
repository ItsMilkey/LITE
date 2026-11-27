package com.example.saveup.model;

import com.example.saveup.model.enums.EstadoDeudaGrupal;
import com.example.saveup.model.enums.PermisoEdicionCompartida;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.Date;

/**
 * Deuda compartida con un acreedor externo (fase 2).
 *
 * Registra el total pendiente con el tercero y reparte la responsabilidad
 * entre participantes. Refleja hechos: el saldo con el acreedor solo baja
 * con pagos reales; registrar la deuda no toca el efectivo de nadie.
 */
@Entity
@Table(name = "DEUDA_GRUPAL")
@Getter
@Setter
public class DeudaGrupal {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nombre;

    @Column(length = 255)
    private String descripcion;

    @Column(name = "ACREEDOR_EXTERNO", nullable = false, length = 100)
    private String acreedorExterno;

    @Column(name = "MONTO_TOTAL", nullable = false, precision = 19, scale = 2)
    private BigDecimal montoTotal;

    @Column(name = "SALDO_PENDIENTE", nullable = false, precision = 19, scale = 2)
    private BigDecimal saldoPendiente;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "CREADOR_ID", nullable = false)
    private Usuario creador;

    @Enumerated(EnumType.STRING)
    @Column(name = "PERMISO_EDICION", nullable = false, length = 20)
    private PermisoEdicionCompartida permisoEdicion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoDeudaGrupal estado;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "CREADO_EN", nullable = false, updatable = false)
    private Date creadoEn;

    @PrePersist
    void crearFecha() {
        if (creadoEn == null) creadoEn = new Date();
    }
}
