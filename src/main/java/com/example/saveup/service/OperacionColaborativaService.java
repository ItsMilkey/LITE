package com.example.saveup.service;

import com.example.saveup.dto.DecisionOperacionColaborativaDTO;
import com.example.saveup.dto.AtribucionMetaDTO;
import com.example.saveup.dto.MontoParticipanteDTO;
import com.example.saveup.dto.OperacionColaborativaDTO;
import com.example.saveup.dto.ProponerCambioDeudaDirectaDTO;
import com.example.saveup.dto.ProponerCambioMetaDTO;
import com.example.saveup.dto.ProponerCambioRepartoDTO;
import com.example.saveup.dto.RegistrarOperacionColaborativaDTO;
import com.example.saveup.dto.RegistrarPagoGrupalDTO;
import com.example.saveup.dto.SalirDeudaGrupalDTO;
import com.example.saveup.error.CodigoError;
import com.example.saveup.error.ErrorNegocio;
import com.example.saveup.model.*;
import com.example.saveup.model.enums.*;
import com.example.saveup.model.CodigoCategoria;
import com.example.saveup.repository.*;
import com.example.saveup.security.SecurityUtils;
import com.example.saveup.service.movimiento.SignoMovimiento;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Service
public class OperacionColaborativaService {
    private static final BigDecimal CENTAVO = new BigDecimal("0.01");
    private static final int ESCALA_DINERO = 2;

    private final OperacionColaborativaRepository operacionRepository;
    private final ParticipanteMetaRepository participanteRepository;
    private final DeudaDirectaRepository deudaRepository;
    private final InvitacionColaborativaRepository invitacionRepository;
    private final MetaAhorroRepository metaRepository;
    private final AsignacionGastoMetaRepository asignacionRepository;
    private final ConfirmacionColaborativaRepository confirmacionRepository;
    private final ActividadColaborativaRepository actividadRepository;
    private final UsuarioRepository usuarioRepository;
    private final MovimientoRepository movimientoRepository;
    private final CategoriaRepository categoriaRepository;
    private final DeudaGrupalRepository deudaGrupalRepository;
    private final ParticipanteDeudaGrupalRepository participanteGrupalRepository;
    private final ImputacionPagoGrupalRepository imputacionRepository;
    private final CambioResponsabilidadGrupalRepository cambioResponsabilidadRepository;
    private final SecurityUtils securityUtils;

    public OperacionColaborativaService(OperacionColaborativaRepository operacionRepository,
                                        ParticipanteMetaRepository participanteRepository,
                                        DeudaDirectaRepository deudaRepository,
                                        InvitacionColaborativaRepository invitacionRepository,
                                        MetaAhorroRepository metaRepository,
                                        AsignacionGastoMetaRepository asignacionRepository,
                                        ConfirmacionColaborativaRepository confirmacionRepository,
                                        ActividadColaborativaRepository actividadRepository,
                                        UsuarioRepository usuarioRepository,
                                        MovimientoRepository movimientoRepository,
                                        CategoriaRepository categoriaRepository,
                                        DeudaGrupalRepository deudaGrupalRepository,
                                        ParticipanteDeudaGrupalRepository participanteGrupalRepository,
                                        ImputacionPagoGrupalRepository imputacionRepository,
                                        CambioResponsabilidadGrupalRepository cambioResponsabilidadRepository,
                                        SecurityUtils securityUtils) {
        this.operacionRepository = operacionRepository;
        this.participanteRepository = participanteRepository;
        this.deudaRepository = deudaRepository;
        this.invitacionRepository = invitacionRepository;
        this.metaRepository = metaRepository;
        this.asignacionRepository = asignacionRepository;
        this.confirmacionRepository = confirmacionRepository;
        this.actividadRepository = actividadRepository;
        this.usuarioRepository = usuarioRepository;
        this.movimientoRepository = movimientoRepository;
        this.categoriaRepository = categoriaRepository;
        this.deudaGrupalRepository = deudaGrupalRepository;
        this.participanteGrupalRepository = participanteGrupalRepository;
        this.imputacionRepository = imputacionRepository;
        this.cambioResponsabilidadRepository = cambioResponsabilidadRepository;
        this.securityUtils = securityUtils;
    }

    @Transactional
    public OperacionColaborativaDTO aportar(Long metaId, RegistrarOperacionColaborativaDTO dto) {
        Usuario actor = usuarioActual();
        MetaAhorro meta = metaActiva(metaId, actor);
        Usuario atribuido = usuarioMeta(metaId, dto.emailAtribucion(), actor);
        OperacionColaborativa op = nuevaOperacion(TipoRecursoColaborativo.META, metaId,
                TipoOperacionColaborativa.APORTE_META, dto, actor, atribuido,
                atribuido.getRut().equals(actor.getRut()));
        if (op.getEstado() == EstadoOperacionColaborativa.CONFIRMADO) {
            aplicar(op);
        } else {
            solicitarConfirmacion(op, List.of(atribuido));
        }
        notificarParticipantesMeta(op, metaId);
        return convertir(op);
    }

    @Transactional
    public OperacionColaborativaDTO gastar(Long metaId, RegistrarOperacionColaborativaDTO dto) {
        Usuario actor = usuarioActual();
        metaActiva(metaId, actor);
        Usuario atribuido = usuarioMeta(metaId, dto.emailAtribucion(), actor);
        boolean inmediato = atribuido.getRut().equals(actor.getRut());
        OperacionColaborativa op = nuevaOperacion(TipoRecursoColaborativo.META, metaId,
                TipoOperacionColaborativa.GASTO_META, dto, actor, atribuido, inmediato);
        if (inmediato) {
            aplicarGastoMeta(op);
        } else {
            solicitarConfirmacion(op, List.of(atribuido));
        }
        notificarParticipantesMeta(op, metaId);
        return convertir(op);
    }

    @Transactional
    public OperacionColaborativaDTO retirar(Long metaId, RegistrarOperacionColaborativaDTO dto) {
        Usuario actor = usuarioActual();
        MetaAhorro meta = metaActiva(metaId, actor);
        Usuario atribuido = usuarioMeta(metaId, dto.emailAtribucion(), actor);
        BigDecimal parte = saldoAtribuido(metaId, atribuido);
        boolean excedeParte = dto.monto().compareTo(parte) > 0;
        boolean inmediato = atribuido.getRut().equals(actor.getRut()) && !excedeParte;
        OperacionColaborativa op = nuevaOperacion(TipoRecursoColaborativo.META, metaId,
                TipoOperacionColaborativa.RETIRO_META, dto, actor, atribuido, inmediato);
        if (inmediato) {
            aplicar(op);
        } else {
            List<Usuario> debenAprobar = excedeParte
                    ? participantesMeta(metaId).stream()
                        .map(ParticipanteMeta::getUsuario)
                        .filter(u -> !u.getRut().equals(actor.getRut()))
                        .toList()
                    : List.of(atribuido);
            solicitarConfirmacion(op, debenAprobar);
        }
        notificarParticipantesMeta(op, metaId);
        return convertir(op);
    }

    @Transactional
    public OperacionColaborativaDTO pagarDeuda(Long deudaId, RegistrarOperacionColaborativaDTO dto) {
        Usuario actor = usuarioActual();
        DeudaDirecta deuda = deudaActiva(deudaId, actor);
        Usuario pagador = dto.emailAtribucion() == null || dto.emailAtribucion().isBlank()
                ? actor : usuarioRepository.findByEmailIgnoreCase(dto.emailAtribucion().trim())
                    .orElseThrow(() -> new EntityNotFoundException("No se encontró al pagador."));
        if (!pagador.getRut().equals(deuda.getDeudor().getRut())) {
            throw datosInvalidos("El pago debe atribuirse a la persona deudora.");
        }
        if (dto.monto().compareTo(deuda.getSaldoPendiente()) > 0) {
            throw new ErrorNegocio(CodigoError.DEUDA_SOBREPAGO);
        }
        boolean inmediato = pagador.getRut().equals(actor.getRut());
        OperacionColaborativa op = nuevaOperacion(TipoRecursoColaborativo.DEUDA_DIRECTA, deudaId,
                TipoOperacionColaborativa.PAGO_DEUDA, dto, actor, pagador, inmediato);
        if (inmediato) {
            aplicarPagoDeuda(op, deuda);
        } else {
            solicitarConfirmacion(op, List.of(pagador));
        }
        notificarParticipantesDeuda(op, deuda);
        return convertir(op);
    }

    @Transactional
    public OperacionColaborativaDTO condonar(Long deudaId, RegistrarOperacionColaborativaDTO dto) {
        Usuario actor = usuarioActual();
        DeudaDirecta deuda = deudaActiva(deudaId, actor);
        if (dto.monto().compareTo(deuda.getSaldoPendiente()) > 0) {
            throw new ErrorNegocio(CodigoError.DEUDA_SOBREPAGO,
                    "La condonación no puede superar el saldo pendiente.");
        }
        OperacionColaborativa op = nuevaOperacion(TipoRecursoColaborativo.DEUDA_DIRECTA, deudaId,
                TipoOperacionColaborativa.CONDONACION, dto, actor, null, false);
        Usuario contraparte = actor.getRut().equals(deuda.getDeudor().getRut())
                ? deuda.getAcreedor() : deuda.getDeudor();
        solicitarConfirmacion(op, List.of(contraparte));
        notificarParticipantesDeuda(op, deuda);
        return convertir(op);
    }

    @Transactional
    public OperacionColaborativaDTO proponerCambioMeta(Long metaId, ProponerCambioMetaDTO dto) {
        Usuario actor = usuarioActual();
        MetaAhorro meta = metaActiva(metaId, actor);
        if (tieneOperacionPendiente(TipoRecursoColaborativo.META, metaId)) {
            throw conflicto("Resuelve las operaciones pendientes antes de proponer otro cambio financiero.");
        }
        if (dto.montoObjetivo() == null && dto.fechaLimite() == null) {
            throw datosInvalidos("Indica al menos un cambio financiero.");
        }
        validarPermisoEdicion(meta, actor);
        OperacionColaborativa op = nuevaPropuesta(TipoRecursoColaborativo.META, metaId,
                meta.getMontoActual(), "Propuesta de cambio en la meta", actor);
        op.setNuevoMontoObjetivo(dto.montoObjetivo());
        op.setNuevaFechaLimite(dto.fechaLimite());
        operacionRepository.save(op);
        solicitarAprobacionUnanimeMeta(op, metaId, actor);
        notificarParticipantesMeta(op, metaId);
        return convertir(op);
    }

    @Transactional
    public OperacionColaborativaDTO proponerCambioDeuda(Long deudaId, ProponerCambioDeudaDirectaDTO dto) {
        Usuario actor = usuarioActual();
        DeudaDirecta deuda = deudaActiva(deudaId, actor);
        if (tieneOperacionPendiente(TipoRecursoColaborativo.DEUDA_DIRECTA, deudaId)) {
            throw conflicto("Resuelve las operaciones pendientes antes de proponer un cambio financiero.");
        }
        validarPermisoEdicion(deuda, actor);
        BigDecimal nuevoSaldo = dto.saldoPendiente().setScale(ESCALA_DINERO, RoundingMode.HALF_UP);
        if (nuevoSaldo.compareTo(deuda.getSaldoPendiente()) == 0) {
            throw datosInvalidos("El nuevo saldo debe ser distinto al pendiente actual.");
        }
        OperacionColaborativa op = nuevaPropuesta(TipoRecursoColaborativo.DEUDA_DIRECTA, deudaId,
                deuda.getSaldoPendiente(), "Propuesta de cambio del saldo pendiente", actor);
        op.setNuevoSaldoPendiente(nuevoSaldo);
        operacionRepository.save(op);
        Usuario contraparte = actor.getRut().equals(deuda.getDeudor().getRut())
                ? deuda.getAcreedor() : deuda.getDeudor();
        solicitarConfirmacion(op, List.of(contraparte));
        notificarParticipantesDeuda(op, deuda);
        return convertir(op);
    }

    @Transactional
    public OperacionColaborativaDTO cancelarMeta(Long metaId) {
        Usuario actor = usuarioActual();
        MetaAhorro meta = metaActiva(metaId, actor);
        if (tieneOperacionPendiente(TipoRecursoColaborativo.META, metaId)) {
            throw conflicto("Resuelve los movimientos y cambios pendientes antes de cancelar la meta.");
        }
        validarPermisoEdicion(meta, actor);
        if (meta.getMontoActual().signum() != 0) {
            throw conflicto("Para cancelar la meta, primero deben registrarse todas las devoluciones efectivas.");
        }
        OperacionColaborativa op = nuevaPropuesta(TipoRecursoColaborativo.META, metaId,
                BigDecimal.ZERO.setScale(ESCALA_DINERO), "Propuesta de cancelación de la meta", actor);
        op.setCancelarMeta(true);
        operacionRepository.save(op);
        solicitarAprobacionUnanimeMeta(op, metaId, actor);
        notificarParticipantesMeta(op, metaId);
        return convertir(op);
    }

    @Transactional
    public OperacionColaborativaDTO decidir(Long operacionId, DecisionOperacionColaborativaDTO decision) {
        Usuario actor = usuarioActual();
        OperacionColaborativa op = operacionRepository.findByIdForUpdate(operacionId)
                .orElseThrow(() -> new EntityNotFoundException("Operación colaborativa no encontrada."));
        if (op.getEstado() != EstadoOperacionColaborativa.PENDIENTE) {
            throw conflicto("La operación ya fue respondida.");
        }
        ConfirmacionColaborativa confirmacion = confirmacionRepository
                .findByOperacionIdAndUsuarioRut(operacionId, actor.getRut())
                .orElseThrow(() -> new ErrorNegocio(CodigoError.PROHIBIDO));
        if (confirmacion.getEstado() != EstadoConfirmacionColaborativa.PENDIENTE) {
            throw conflicto("Ya respondiste esta operación.");
        }
        confirmacion.setEstado(Boolean.TRUE.equals(decision.aceptar())
                ? EstadoConfirmacionColaborativa.ACEPTADA : EstadoConfirmacionColaborativa.RECHAZADA);
        confirmacion.setRespondidoEn(new Date());
        if (Boolean.FALSE.equals(decision.aceptar())) {
            op.setEstado(EstadoOperacionColaborativa.RECHAZADO);
            cerrarAccionesPendientes(op);
            notificarResultado(op, TipoActividadColaborativa.MOVIMIENTO_RECHAZADO);
            return convertir(op);
        }

        List<ConfirmacionColaborativa> confirmaciones = confirmacionRepository.findByOperacionId(operacionId);
        boolean todasAceptadas = confirmaciones.stream()
                .allMatch(c -> c.getEstado() == EstadoConfirmacionColaborativa.ACEPTADA);
        if (todasAceptadas) {
            aplicar(op);
            op.setEstado(EstadoOperacionColaborativa.CONFIRMADO);
            cerrarAccionesPendientes(op);
            notificarResultado(op, TipoActividadColaborativa.MOVIMIENTO_CONFIRMADO);
        }
        return convertir(op);
    }

    @Transactional(readOnly = true)
    public List<OperacionColaborativaDTO> historial(TipoRecursoColaborativo tipo, Long recursoId) {
        Usuario actor = usuarioActual();
        if (tipo == TipoRecursoColaborativo.META) {
            participanteRepository.findByMetaIdAndUsuarioRut(recursoId, actor.getRut())
                    .orElseThrow(() -> new ErrorNegocio(CodigoError.PROHIBIDO));
        } else {
            validarParticipacion(tipo, recursoId, actor);
        }
        return operacionRepository.findByTipoRecursoAndRecursoIdOrderByCreadoEnDescIdDesc(tipo, recursoId)
                .stream().map(this::convertir).toList();
    }

    @Transactional(readOnly = true)
    public OperacionColaborativaDTO detalleColaborativa(Long operacionId) {
        OperacionColaborativa op = operacionRepository.findById(operacionId)
                .orElseThrow(() -> new EntityNotFoundException("Operación colaborativa no encontrada."));
        Usuario actor = usuarioActual();
        if (op.getTipoRecurso() == TipoRecursoColaborativo.META) {
            participanteRepository.findByMetaIdAndUsuarioRut(op.getRecursoId(), actor.getRut())
                    .orElseThrow(() -> new ErrorNegocio(CodigoError.PROHIBIDO));
        } else {
            validarParticipacion(op.getTipoRecurso(), op.getRecursoId(), actor);
        }
        return convertir(op);
    }

    @Transactional
    public void salirMeta(Long metaId) {
        Usuario actor = usuarioActual();
        MetaAhorro meta = metaActiva(metaId, actor);
        ParticipanteMeta participante = participanteRepository.findByMetaIdAndUsuarioRut(metaId, actor.getRut())
                .filter(p -> p.getEstado() == EstadoParticipanteMeta.ACTIVO)
                .orElseThrow(() -> new ErrorNegocio(CodigoError.PROHIBIDO));
        if (meta.getUsuario().getRut().equals(actor.getRut())) {
            throw conflicto("La persona creadora debe proponer cancelar la meta en lugar de salir.");
        }
        if (saldoAtribuido(metaId, actor).signum() > 0) {
            throw conflicto("Antes de salir, registra la devolución efectiva de tu saldo atribuible.");
        }
        boolean tieneConfirmacionesPendientes = confirmacionRepository
                .findByUsuarioRutAndEstado(actor.getRut(), EstadoConfirmacionColaborativa.PENDIENTE)
                .stream().anyMatch(c -> c.getOperacion().getTipoRecurso() == TipoRecursoColaborativo.META
                        && c.getOperacion().getRecursoId().equals(metaId));
        if (tieneConfirmacionesPendientes) {
            throw conflicto("Responde las confirmaciones pendientes antes de salir de la meta.");
        }
        participante.setEstado(EstadoParticipanteMeta.SALIO);
    }

    /**
     * Pago real a un acreedor externo con imputación de responsabilidades.
     *
     * Refleja hechos: el importe salió del bolsillo de quien registra, así
     * que el saldo con el acreedor y la parte propia se aplican de inmediato.
     * Lo imputado a otras personas queda pendiente hasta su confirmación.
     */
    @Transactional
    public OperacionColaborativaDTO registrarPagoGrupal(Long deudaId, RegistrarPagoGrupalDTO dto) {
        Usuario actor = usuarioActual();
        DeudaGrupal deuda = deudaGrupalActiva(deudaId, actor);
        ParticipanteDeudaGrupal pagador = participanteActivoGrupal(deudaId, actor);
        BigDecimal monto = dto.monto().setScale(ESCALA_DINERO, RoundingMode.HALF_UP);
        if (monto.compareTo(deuda.getSaldoPendiente()) > 0) {
            throw new ErrorNegocio(CodigoError.DEUDA_SOBREPAGO,
                    "El pago supera lo pendiente con el acreedor externo.");
        }

        Map<String, BigDecimal> imputaciones = new LinkedHashMap<>();
        for (RegistrarPagoGrupalDTO.ImputacionDTO imputacion : dto.imputaciones()) {
            Usuario usuario = usuarioRepository.findByEmailIgnoreCase(imputacion.email().trim())
                    .orElseThrow(() -> new EntityNotFoundException("No se encontró a la persona imputada."));
            ParticipanteDeudaGrupal participante = participanteActivoGrupal(deudaId, usuario);
            BigDecimal parte = imputacion.monto().setScale(ESCALA_DINERO, RoundingMode.HALF_UP);
            if (imputaciones.containsKey(participante.getUsuario().getRut())) {
                throw datosInvalidos("Cada persona puede aparecer una sola vez en la imputación.");
            }
            if (parte.compareTo(participante.getResponsabilidadPendiente()) > 0) {
                throw datosInvalidos("La imputación supera la responsabilidad pendiente de "
                        + nombre(participante.getUsuario()) + ".");
            }
            imputaciones.put(participante.getUsuario().getRut(), parte);
        }
        BigDecimal suma = imputaciones.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (suma.compareTo(monto) != 0) {
            throw datosInvalidos("Las imputaciones deben sumar exactamente el monto del pago.");
        }
        BigDecimal partePropia = imputaciones.getOrDefault(actor.getRut(), BigDecimal.ZERO);
        boolean imputaAOtros = imputaciones.size() > (partePropia.signum() > 0 ? 1 : 0);

        OperacionColaborativa op = new OperacionColaborativa();
        op.setTipoRecurso(TipoRecursoColaborativo.DEUDA_GRUPAL);
        op.setRecursoId(deudaId);
        op.setTipoOperacion(TipoOperacionColaborativa.PAGO_GRUPAL);
        op.setMonto(monto);
        op.setDescripcion(dto.descripcion().trim());
        op.setRegistradoPor(actor);
        op.setEstado(imputaAOtros ? EstadoOperacionColaborativa.PENDIENTE
                : EstadoOperacionColaborativa.CONFIRMADO);
        operacionRepository.save(op);

        for (Map.Entry<String, BigDecimal> entry : imputaciones.entrySet()) {
            Usuario imputado = usuarioRepository.findById(entry.getKey()).orElseThrow();
            ImputacionPagoGrupal fila = new ImputacionPagoGrupal();
            fila.setOperacion(op);
            fila.setUsuario(imputado);
            fila.setMonto(entry.getValue());
            imputacionRepository.save(fila);
        }

        // Efectos inmediatos del pago real: el acreedor recibió el importe y
        // salió del bolsillo de quien desembolsó.
        deuda.setSaldoPendiente(deuda.getSaldoPendiente().subtract(monto));
        if (deuda.getSaldoPendiente().signum() == 0) {
            deuda.setEstado(EstadoDeudaGrupal.SALDADA);
        }
        crearMovimiento(actor, null, TipoMovimiento.PAGO_DEUDA, monto, op.getDescripcion());
        if (partePropia.signum() > 0) {
            pagador.setResponsabilidadPendiente(pagador.getResponsabilidadPendiente().subtract(partePropia));
        }

        if (imputaAOtros) {
            List<Usuario> confirman = imputaciones.keySet().stream()
                    .filter(rut -> !rut.equals(actor.getRut()))
                    .map(rut -> usuarioRepository.findById(rut).orElseThrow())
                    .toList();
            solicitarConfirmacion(op, confirman);
        }
        notificarParticipantesGrupal(op, deudaId);
        return convertir(op);
    }

    /**
     * Propone un nuevo reparto de las responsabilidades pendientes. El
     * reparto cubre a cada participante activo, suma el total pendiente
     * vigente y requiere la confirmación de todos los demás.
     */
    @Transactional
    public OperacionColaborativaDTO proponerCambioReparto(Long deudaId, ProponerCambioRepartoDTO dto) {
        Usuario actor = usuarioActual();
        DeudaGrupal deuda = deudaGrupalActiva(deudaId, actor);
        validarPermisoEdicion(deuda, actor);
        List<ParticipanteDeudaGrupal> activos = participantesGrupalesActivos(deudaId);
        BigDecimal totalPendiente = activos.stream()
                .map(ParticipanteDeudaGrupal::getResponsabilidadPendiente)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(ESCALA_DINERO, RoundingMode.HALF_UP);
        if (totalPendiente.signum() == 0) {
            throw datosInvalidos("No queda responsabilidad pendiente por repartir.");
        }

        Map<String, BigDecimal> propuestas = new LinkedHashMap<>();
        for (ProponerCambioRepartoDTO.ResponsabilidadDTO responsabilidad : dto.responsabilidades()) {
            Usuario usuario = usuarioRepository.findByEmailIgnoreCase(responsabilidad.email().trim())
                    .orElseThrow(() -> new EntityNotFoundException("No se encontró a la persona indicada."));
            ParticipanteDeudaGrupal participante = participanteActivoGrupal(deudaId, usuario);
            if (propuestas.containsKey(participante.getUsuario().getRut())) {
                throw datosInvalidos("Cada persona puede aparecer una sola vez en el reparto.");
            }
            propuestas.put(participante.getUsuario().getRut(),
                    responsabilidad.monto().setScale(ESCALA_DINERO, RoundingMode.HALF_UP));
        }
        if (propuestas.size() != activos.size()) {
            throw datosInvalidos("El reparto debe incluir a cada participante activo.");
        }
        BigDecimal suma = propuestas.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (suma.compareTo(totalPendiente) != 0) {
            throw datosInvalidos("El reparto debe sumar el total pendiente (" + totalPendiente + ").");
        }

        OperacionColaborativa op = nuevaPropuestaGrupal(deudaId, totalPendiente,
                "Propuesta de nuevo reparto de responsabilidades", actor,
                TipoOperacionColaborativa.CAMBIO_REPARTO);
        guardarCambiosResponsabilidad(op, propuestas);
        List<Usuario> aprobadores = activos.stream()
                .map(ParticipanteDeudaGrupal::getUsuario)
                .filter(u -> !u.getRut().equals(actor.getRut()))
                .toList();
        if (!aprobadores.isEmpty()) {
            solicitarConfirmacion(op, aprobadores);
        } else {
            aplicarGrupal(op);
            op.setEstado(EstadoOperacionColaborativa.CONFIRMADO);
        }
        notificarParticipantesGrupal(op, deudaId);
        return convertir(op);
    }

    /**
     * Salida de una deuda grupal. Quien sale reasigna su responsabilidad
     * pendiente a otros participantes activos; los afectados confirman.
     * Sin responsabilidad pendiente, la salida es inmediata.
     */
    @Transactional
    public OperacionColaborativaDTO salirDeudaGrupal(Long deudaId, SalirDeudaGrupalDTO dto) {
        Usuario actor = usuarioActual();
        DeudaGrupal deuda = deudaGrupalActiva(deudaId, actor);
        if (deuda.getCreador().getRut().equals(actor.getRut())) {
            throw conflicto("La persona creadora no puede salir de la deuda compartida.");
        }
        ParticipanteDeudaGrupal leaver = participanteActivoGrupal(deudaId, actor);
        boolean tieneConfirmacionesPendientes = confirmacionRepository
                .findByUsuarioRutAndEstado(actor.getRut(), EstadoConfirmacionColaborativa.PENDIENTE)
                .stream().anyMatch(c -> c.getOperacion().getTipoRecurso() == TipoRecursoColaborativo.DEUDA_GRUPAL
                        && c.getOperacion().getRecursoId().equals(deudaId));
        if (tieneConfirmacionesPendientes) {
            throw conflicto("Responde las confirmaciones pendientes antes de salir de la deuda.");
        }
        BigDecimal pendiente = leaver.getResponsabilidadPendiente()
                .setScale(ESCALA_DINERO, RoundingMode.HALF_UP);
        List<SalirDeudaGrupalDTO.ReasignacionDTO> reasignaciones =
                dto.reasignaciones() == null ? List.of() : dto.reasignaciones();

        Map<String, BigDecimal> propuestas = new LinkedHashMap<>();
        propuestas.put(actor.getRut(), BigDecimal.ZERO.setScale(ESCALA_DINERO, RoundingMode.HALF_UP));
        if (pendiente.signum() == 0) {
            if (!reasignaciones.isEmpty()) {
                throw datosInvalidos("No tienes responsabilidad pendiente: la salida no necesita reasignaciones.");
            }
        } else {
            if (reasignaciones.isEmpty()) {
                throw datosInvalidos("Indica a quién se reasigna tu responsabilidad pendiente.");
            }
            BigDecimal suma = BigDecimal.ZERO;
            for (SalirDeudaGrupalDTO.ReasignacionDTO reasignacion : reasignaciones) {
                Usuario usuario = usuarioRepository.findByEmailIgnoreCase(reasignacion.email().trim())
                        .orElseThrow(() -> new EntityNotFoundException("No se encontró a la persona indicada."));
                ParticipanteDeudaGrupal participante = participanteActivoGrupal(deudaId, usuario);
                if (participante.getUsuario().getRut().equals(actor.getRut())) {
                    throw datosInvalidos("No puedes reasignarte tu propia responsabilidad.");
                }
                if (propuestas.containsKey(participante.getUsuario().getRut())) {
                    throw datosInvalidos("Cada persona puede aparecer una sola vez en la reasignación.");
                }
                BigDecimal nuevo = participante.getResponsabilidadPendiente()
                        .add(reasignacion.monto().setScale(ESCALA_DINERO, RoundingMode.HALF_UP));
                propuestas.put(participante.getUsuario().getRut(), nuevo);
                suma = suma.add(reasignacion.monto().setScale(ESCALA_DINERO, RoundingMode.HALF_UP));
            }
            if (suma.compareTo(pendiente) != 0) {
                throw datosInvalidos("Las reasignaciones deben sumar tu responsabilidad pendiente ("
                        + pendiente + ").");
            }
        }

        OperacionColaborativa op = nuevaPropuestaGrupal(deudaId, pendiente,
                pendiente.signum() == 0
                        ? "Salida de la deuda sin responsabilidad pendiente"
                        : "Propuesta de salida con reasignación de responsabilidad",
                actor, TipoOperacionColaborativa.SALIDA_DEUDA);
        guardarCambiosResponsabilidad(op, propuestas);

        if (pendiente.signum() == 0) {
            aplicarGrupal(op);
            op.setEstado(EstadoOperacionColaborativa.CONFIRMADO);
        } else {
            List<Usuario> afectados = propuestas.keySet().stream()
                    .filter(rut -> !rut.equals(actor.getRut()))
                    .map(rut -> usuarioRepository.findById(rut).orElseThrow())
                    .toList();
            solicitarConfirmacion(op, afectados);
        }
        notificarParticipantesGrupal(op, deudaId);
        return convertir(op);
    }

    private OperacionColaborativa nuevaOperacion(TipoRecursoColaborativo recurso, Long recursoId,
                                                 TipoOperacionColaborativa tipo,
                                                 RegistrarOperacionColaborativaDTO dto,
                                                 Usuario actor, Usuario atribuido, boolean inmediato) {
        OperacionColaborativa op = new OperacionColaborativa();
        op.setTipoRecurso(recurso);
        op.setRecursoId(recursoId);
        op.setTipoOperacion(tipo);
        op.setMonto(dto.monto().setScale(ESCALA_DINERO, RoundingMode.HALF_UP));
        op.setDescripcion(dto.descripcion().trim());
        op.setRegistradoPor(actor);
        op.setAtribuidoA(atribuido);
        op.setEstado(inmediato
                ? EstadoOperacionColaborativa.CONFIRMADO : EstadoOperacionColaborativa.PENDIENTE);
        return operacionRepository.save(op);
    }

    private void solicitarConfirmacion(OperacionColaborativa op, List<Usuario> usuarios) {
        Set<String> unicos = new HashSet<>();
        for (Usuario usuario : usuarios) {
            if (usuario == null || !unicos.add(usuario.getRut())) continue;
            ConfirmacionColaborativa confirmacion = new ConfirmacionColaborativa();
            confirmacion.setOperacion(op);
            confirmacion.setUsuario(usuario);
            confirmacion.setEstado(EstadoConfirmacionColaborativa.PENDIENTE);
            confirmacionRepository.save(confirmacion);
            guardarActividad(usuario, TipoActividadColaborativa.MOVIMIENTO_PENDIENTE,
                    op, true);
        }
        if (unicos.isEmpty()) {
            throw new IllegalStateException("Una operación pendiente debe tener al menos una confirmación.");
        }
    }

    private void solicitarAprobacionUnanimeMeta(OperacionColaborativa op, Long metaId, Usuario actor) {
        List<Usuario> aprobadores = participantesMeta(metaId).stream()
                .map(ParticipanteMeta::getUsuario)
                .filter(u -> !u.getRut().equals(actor.getRut()))
                .toList();
        if (aprobadores.isEmpty()) {
            aplicar(op);
            op.setEstado(EstadoOperacionColaborativa.CONFIRMADO);
            return;
        }
        solicitarConfirmacion(op, aprobadores);
    }

    private OperacionColaborativa nuevaPropuesta(TipoRecursoColaborativo recurso, Long recursoId,
                                                 BigDecimal montoActual, String descripcion, Usuario actor) {
        OperacionColaborativa op = new OperacionColaborativa();
        op.setTipoRecurso(recurso);
        op.setRecursoId(recursoId);
        op.setTipoOperacion(TipoOperacionColaborativa.CAMBIO_FINANCIERO);
        op.setMonto(montoActual.setScale(ESCALA_DINERO, RoundingMode.HALF_UP));
        op.setDescripcion(descripcion);
        op.setRegistradoPor(actor);
        op.setEstado(EstadoOperacionColaborativa.PENDIENTE);
        return operacionRepository.save(op);
    }

    private void validarPermisoEdicion(MetaAhorro meta, Usuario actor) {
        if (meta.getPermisoEdicionCompartida() == PermisoEdicionCompartida.SOLO_CREADOR
                && !meta.getUsuario().getRut().equals(actor.getRut())) {
            throw new ErrorNegocio(CodigoError.PROHIBIDO);
        }
    }

    private static void validarPermisoEdicion(DeudaDirecta deuda, Usuario actor) {
        if (deuda.getPermisoEdicion() == PermisoEdicionCompartida.SOLO_CREADOR
                && !deuda.getCreador().getRut().equals(actor.getRut())) {
            throw new ErrorNegocio(CodigoError.PROHIBIDO);
        }
    }

    private void aplicar(OperacionColaborativa op) {
        if (op.getTipoRecurso() == TipoRecursoColaborativo.META) {
            MetaAhorro meta;
            if (op.isCancelarMeta()) {
                meta = metaRepository.findByIdForUpdate(op.getRecursoId())
                        .orElseThrow(() -> new EntityNotFoundException("Meta no encontrada."));
                validarMiembroMeta(meta.getId(), op.getRegistradoPor());
                if (meta.getEstadoCompartida() != EstadoMetaCompartida.ACTIVA) {
                    throw conflicto("La meta ya no está activa.");
                }
            } else {
                meta = metaActiva(op.getRecursoId(), op.getRegistradoPor());
            }
            switch (op.getTipoOperacion()) {
                case APORTE_META -> {
                    meta.setMontoActual(meta.getMontoActual().add(op.getMonto()));
                    crearMovimiento(op.getAtribuidoA(), meta, TipoMovimiento.ABONO_META, op.getMonto(),
                            op.getDescripcion());
                }
                case GASTO_META -> aplicarGastoMeta(op);
                case RETIRO_META -> {
                    validarSaldoMeta(meta, op.getMonto());
                    meta.setMontoActual(meta.getMontoActual().subtract(op.getMonto()));
                    crearMovimiento(op.getAtribuidoA(), meta, TipoMovimiento.RETIRO_META, op.getMonto(),
                            op.getDescripcion());
                }
                case CAMBIO_FINANCIERO -> {
                    if (op.isCancelarMeta()) {
                        if (meta.getMontoActual().signum() != 0) {
                            throw conflicto("La meta recibió nuevos fondos antes de confirmar la cancelación.");
                        }
                        meta.setEstadoCompartida(EstadoMetaCompartida.CANCELADA);
                        invitacionRepository.findByTipoRecursoAndRecursoIdAndEstado(
                                        TipoRecursoColaborativo.META, meta.getId(),
                                        EstadoInvitacionColaborativa.PENDIENTE)
                                .forEach(i -> i.setEstado(EstadoInvitacionColaborativa.REVOCADA));
                    } else {
                        if (op.getNuevoMontoObjetivo() != null) {
                            meta.setMontoObjetivo(op.getNuevoMontoObjetivo());
                        }
                        if (op.getNuevaFechaLimite() != null) {
                            meta.setFechaLimite(op.getNuevaFechaLimite());
                        }
                    }
                }
                default -> throw new IllegalStateException("Tipo de operación incompatible con una meta.");
            }
            return;
        }

        if (op.getTipoRecurso() == TipoRecursoColaborativo.DEUDA_GRUPAL) {
            aplicarGrupal(op);
            return;
        }

        DeudaDirecta deuda;
        if (op.getTipoOperacion() == TipoOperacionColaborativa.CAMBIO_FINANCIERO) {
            deuda = deudaRepository.findByIdForUpdate(op.getRecursoId())
                    .orElseThrow(() -> new EntityNotFoundException("Deuda directa no encontrada."));
            validarMiembroDeuda(deuda, op.getRegistradoPor());
            if (deuda.getEstado() != EstadoDeudaDirecta.ACTIVA) {
                throw conflicto("La deuda directa ya no está activa.");
            }
        } else {
            deuda = deudaActiva(op.getRecursoId(), op.getRegistradoPor());
        }
        switch (op.getTipoOperacion()) {
            case PAGO_DEUDA -> aplicarPagoDeuda(op, deuda);
            case CONDONACION -> {
                if (op.getMonto().compareTo(deuda.getSaldoPendiente()) > 0) {
                    throw conflicto("El saldo cambió y ya no alcanza para aplicar la condonación.");
                }
                deuda.setSaldoPendiente(deuda.getSaldoPendiente().subtract(op.getMonto()));
                if (deuda.getSaldoPendiente().signum() == 0) deuda.setEstado(EstadoDeudaDirecta.CONDONADA);
            }
            case CAMBIO_FINANCIERO -> {
                BigDecimal diferencia = op.getNuevoSaldoPendiente().subtract(deuda.getSaldoPendiente());
                deuda.setMontoOriginal(deuda.getMontoOriginal().add(diferencia));
                deuda.setSaldoPendiente(op.getNuevoSaldoPendiente());
            }
            default -> throw new IllegalStateException("Tipo de operación incompatible con una deuda directa.");
        }
    }

    private void aplicarGastoMeta(OperacionColaborativa op) {
        MetaAhorro meta = metaActiva(op.getRecursoId(), op.getRegistradoPor());
        validarSaldoMeta(meta, op.getMonto());
        List<ParticipanteMeta> miembros = participantesMeta(meta.getId());
        Map<Usuario, BigDecimal> saldos = new LinkedHashMap<>();
        for (ParticipanteMeta miembro : miembros) {
            BigDecimal neto = saldoAtribuido(meta.getId(), miembro.getUsuario());
            if (neto.signum() > 0) saldos.put(miembro.getUsuario(), neto);
        }
        BigDecimal totalAtribuido = saldos.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (totalAtribuido.compareTo(op.getMonto()) < 0 || totalAtribuido.signum() == 0) {
            throw conflicto("El gasto supera los aportes netos disponibles de los participantes.");
        }
        Map<Usuario, BigDecimal> reparto = repartirPorSaldo(op.getMonto(), saldos, totalAtribuido);
        reparto.forEach((usuario, monto) -> {
            if (monto.signum() <= 0) return;
            AsignacionGastoMeta asignacion = new AsignacionGastoMeta();
            asignacion.setOperacion(op);
            asignacion.setUsuario(usuario);
            asignacion.setMonto(monto);
            asignacionRepository.save(asignacion);
        });
        meta.setMontoActual(meta.getMontoActual().subtract(op.getMonto()));
    }

    private Map<Usuario, BigDecimal> repartirPorSaldo(BigDecimal monto, Map<Usuario, BigDecimal> saldos,
                                                       BigDecimal totalSaldo) {
        Map<Usuario, BigDecimal> reparto = new LinkedHashMap<>();
        BigDecimal suma = BigDecimal.ZERO;
        for (Map.Entry<Usuario, BigDecimal> entry : saldos.entrySet()) {
            BigDecimal parte = monto.multiply(entry.getValue())
                    .divide(totalSaldo, 12, RoundingMode.HALF_UP)
                    .setScale(ESCALA_DINERO, RoundingMode.HALF_UP);
            reparto.put(entry.getKey(), parte);
            suma = suma.add(parte);
        }
        BigDecimal diferencia = monto.subtract(suma);
        if (diferencia.signum() == 0) return reparto;
        List<Usuario> orden = saldos.keySet().stream()
                .sorted(Comparator.<Usuario, BigDecimal>comparing(saldos::get).reversed()
                        .thenComparing(Usuario::getRut))
                .toList();
        int paso = diferencia.signum() > 0 ? 1 : -1;
        BigDecimal centavos = diferencia.abs().movePointRight(2);
        int cantidad = centavos.intValueExact();
        for (int i = 0; i < cantidad; i++) {
            Usuario usuario = orden.get(i % orden.size());
            reparto.put(usuario, reparto.get(usuario).add(CENTAVO.multiply(BigDecimal.valueOf(paso))));
        }
        return reparto;
    }

    private BigDecimal saldoAtribuido(Long metaId, Usuario usuario) {
        BigDecimal neto = BigDecimal.ZERO;
        List<OperacionColaborativa> operaciones = operacionRepository.findByEstadoAndTipoRecursoAndRecursoId(
                EstadoOperacionColaborativa.CONFIRMADO, TipoRecursoColaborativo.META, metaId);
        for (OperacionColaborativa op : operaciones) {
            if (op.getTipoOperacion() == TipoOperacionColaborativa.APORTE_META
                    && op.getAtribuidoA() != null && op.getAtribuidoA().getRut().equals(usuario.getRut())) {
                neto = neto.add(op.getMonto());
            } else if (op.getTipoOperacion() == TipoOperacionColaborativa.RETIRO_META
                    && op.getAtribuidoA() != null && op.getAtribuidoA().getRut().equals(usuario.getRut())) {
                neto = neto.subtract(op.getMonto());
            } else if (op.getTipoOperacion() == TipoOperacionColaborativa.GASTO_META) {
                neto = neto.subtract(asignacionRepository.findByOperacionId(op.getId()).stream()
                        .filter(a -> a.getUsuario().getRut().equals(usuario.getRut()))
                        .map(AsignacionGastoMeta::getMonto).reduce(BigDecimal.ZERO, BigDecimal::add));
            }
        }
        return neto.max(BigDecimal.ZERO).setScale(ESCALA_DINERO, RoundingMode.HALF_UP);
    }

    private void aplicarPagoDeuda(OperacionColaborativa op, DeudaDirecta deuda) {
        if (op.getMonto().compareTo(deuda.getSaldoPendiente()) > 0) {
            throw new ErrorNegocio(CodigoError.DEUDA_SOBREPAGO);
        }
        deuda.setSaldoPendiente(deuda.getSaldoPendiente().subtract(op.getMonto()));
        if (deuda.getSaldoPendiente().signum() == 0) deuda.setEstado(EstadoDeudaDirecta.PAGADA);
        crearMovimiento(deuda.getDeudor(), null, TipoMovimiento.PAGO_DEUDA, op.getMonto(),
                op.getDescripcion());
        crearMovimiento(deuda.getAcreedor(), null, TipoMovimiento.INGRESO_GENERAL, op.getMonto(),
                "Pago recibido: " + op.getDescripcion());
    }

    private void crearMovimiento(Usuario usuario, MetaAhorro meta, TipoMovimiento tipo,
                                 BigDecimal monto, String descripcion) {
        Movimiento movimiento = new Movimiento();
        movimiento.setUsuario(usuario);
        movimiento.setMetaAhorro(meta);
        movimiento.setTipoMovimiento(tipo);
        movimiento.setMonto(SignoMovimiento.aplicar(tipo, monto));
        movimiento.setDescripcion(descripcion.length() > 100 ? descripcion.substring(0, 100) : descripcion);
        if (tipo == TipoMovimiento.ABONO_META || tipo == TipoMovimiento.RETIRO_META) {
            categoriaRepository.findByCodigo(CodigoCategoria.AHORRO).ifPresent(movimiento::setCategoria);
        } else if (tipo == TipoMovimiento.PAGO_DEUDA) {
            categoriaRepository.findByCodigo(CodigoCategoria.DEUDAS).ifPresent(movimiento::setCategoria);
        }
        movimientoRepository.save(movimiento);
    }

    private MetaAhorro metaActiva(Long metaId, Usuario actor) {
        MetaAhorro meta = metaRepository.findByIdForUpdate(metaId)
                .orElseThrow(() -> new EntityNotFoundException("Meta no encontrada."));
        validarMiembroMeta(metaId, actor);
        if (!meta.isCompartida() || meta.getEstadoCompartida() != EstadoMetaCompartida.ACTIVA) {
            throw conflicto("La meta compartida todavía no está activa o ya fue cancelada.");
        }
        boolean cancelacionPendiente = operacionRepository.findByEstadoAndTipoRecursoAndRecursoId(
                        EstadoOperacionColaborativa.PENDIENTE, TipoRecursoColaborativo.META, metaId)
                .stream().anyMatch(OperacionColaborativa::isCancelarMeta);
        if (cancelacionPendiente) {
            throw conflicto("La meta tiene una cancelación pendiente de aprobación.");
        }
        return meta;
    }

    private DeudaDirecta deudaActiva(Long id, Usuario actor) {
        DeudaDirecta deuda = deudaRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new EntityNotFoundException("Deuda directa no encontrada."));
        validarMiembroDeuda(deuda, actor);
        if (deuda.getEstado() != EstadoDeudaDirecta.ACTIVA) {
            throw conflicto("La deuda directa no está activa.");
        }
        boolean cambioPendiente = operacionRepository.findByEstadoAndTipoRecursoAndRecursoId(
                        EstadoOperacionColaborativa.PENDIENTE,
                        TipoRecursoColaborativo.DEUDA_DIRECTA, id)
                .stream().anyMatch(op -> op.getTipoOperacion() == TipoOperacionColaborativa.CAMBIO_FINANCIERO);
        if (cambioPendiente) {
            throw conflicto("Hay un cambio financiero pendiente de aprobación.");
        }
        return deuda;
    }

    private boolean tieneOperacionPendiente(TipoRecursoColaborativo tipo, Long recursoId) {
        return !operacionRepository.findByEstadoAndTipoRecursoAndRecursoId(
                EstadoOperacionColaborativa.PENDIENTE, tipo, recursoId).isEmpty();
    }

    private Usuario usuarioMeta(Long metaId, String email, Usuario actor) {
        if (email == null || email.isBlank()) return actor;
        Usuario atribuido = usuarioRepository.findByEmailIgnoreCase(email.trim())
                .orElseThrow(() -> new EntityNotFoundException("No se encontró a la persona atribuida."));
        validarMiembroMeta(metaId, atribuido);
        return atribuido;
    }

    private List<ParticipanteMeta> participantesMeta(Long metaId) {
        return participanteRepository.findByMetaIdAndEstado(metaId, EstadoParticipanteMeta.ACTIVO);
    }

    private void validarParticipacion(TipoRecursoColaborativo tipo, Long id, Usuario actor) {
        switch (tipo) {
            case META -> validarMiembroMeta(id, actor);
            case DEUDA_DIRECTA -> validarMiembroDeuda(deudaRepository.findById(id)
                    .orElseThrow(() -> new EntityNotFoundException("Deuda directa no encontrada.")), actor);
            case DEUDA_GRUPAL -> validarMiembroGrupal(id, actor);
        }
    }

    /**
     * Acceso de lectura (historial y detalle): alcanza con haber
     * pertenecido a la deuda compartida, aunque ya haya salido.
     */
    private void validarMiembroGrupal(Long deudaId, Usuario actor) {
        if (participanteGrupalRepository.findByDeudaIdAndUsuarioRut(deudaId, actor.getRut()).isEmpty()) {
            throw new ErrorNegocio(CodigoError.PROHIBIDO);
        }
    }

    private void validarPermisoEdicion(DeudaGrupal deuda, Usuario actor) {
        if (deuda.getPermisoEdicion() == PermisoEdicionCompartida.SOLO_CREADOR
                && !deuda.getCreador().getRut().equals(actor.getRut())) {
            throw new ErrorNegocio(CodigoError.PROHIBIDO);
        }
    }

    private DeudaGrupal deudaGrupalActiva(Long deudaId, Usuario actor) {
        DeudaGrupal deuda = deudaGrupalRepository.findByIdForUpdate(deudaId)
                .orElseThrow(() -> new EntityNotFoundException("Deuda compartida no encontrada."));
        validarMiembroGrupal(deudaId, actor);
        if (deuda.getEstado() != EstadoDeudaGrupal.ACTIVA) {
            throw conflicto("La deuda compartida no está activa.");
        }
        if (tieneOperacionPendiente(TipoRecursoColaborativo.DEUDA_GRUPAL, deudaId)) {
            throw conflicto("Resuelve la operación pendiente antes de registrar otra sobre esta deuda.");
        }
        return deuda;
    }

    private ParticipanteDeudaGrupal participanteActivoGrupal(Long deudaId, Usuario usuario) {
        return participanteGrupalRepository.findByDeudaIdAndUsuarioRut(deudaId, usuario.getRut())
                .filter(p -> p.getEstado() == EstadoParticipanteDeudaGrupal.ACTIVO)
                .orElseThrow(() -> new ErrorNegocio(CodigoError.PROHIBIDO,
                        "La persona no es participante activo de la deuda compartida."));
    }

    private List<ParticipanteDeudaGrupal> participantesGrupalesActivos(Long deudaId) {
        return participanteGrupalRepository.findByDeudaIdAndEstado(deudaId,
                EstadoParticipanteDeudaGrupal.ACTIVO);
    }

    private OperacionColaborativa nuevaPropuestaGrupal(Long deudaId, BigDecimal montoActual,
                                                       String descripcion, Usuario actor,
                                                       TipoOperacionColaborativa tipo) {
        OperacionColaborativa op = new OperacionColaborativa();
        op.setTipoRecurso(TipoRecursoColaborativo.DEUDA_GRUPAL);
        op.setRecursoId(deudaId);
        op.setTipoOperacion(tipo);
        op.setMonto(montoActual.setScale(ESCALA_DINERO, RoundingMode.HALF_UP));
        op.setDescripcion(descripcion);
        op.setRegistradoPor(actor);
        op.setEstado(EstadoOperacionColaborativa.PENDIENTE);
        return operacionRepository.save(op);
    }

    private void guardarCambiosResponsabilidad(OperacionColaborativa op, Map<String, BigDecimal> propuestas) {
        for (Map.Entry<String, BigDecimal> entry : propuestas.entrySet()) {
            Usuario usuario = usuarioRepository.findById(entry.getKey()).orElseThrow();
            CambioResponsabilidadGrupal fila = new CambioResponsabilidadGrupal();
            fila.setOperacion(op);
            fila.setUsuario(usuario);
            fila.setNuevoPendiente(entry.getValue().setScale(ESCALA_DINERO, RoundingMode.HALF_UP));
            cambioResponsabilidadRepository.save(fila);
        }
    }

    /**
     * Aplica una operación confirmada de una deuda grupal. Los efectos del
     * pago que ya eran hechos (saldo con el acreedor, parte propia y
     * movimiento de quien desembolsó) se aplicaron al registrarlo; aquí
     * solo se aplican los efectos sujetos a confirmación.
     */
    private void aplicarGrupal(OperacionColaborativa op) {
        DeudaGrupal deuda = deudaGrupalRepository.findByIdForUpdate(op.getRecursoId())
                .orElseThrow(() -> new EntityNotFoundException("Deuda compartida no encontrada."));
        validarMiembroGrupal(deuda.getId(), op.getRegistradoPor());
        if (deuda.getEstado() != EstadoDeudaGrupal.ACTIVA) {
            throw conflicto("La deuda compartida ya no está activa.");
        }
        switch (op.getTipoOperacion()) {
            case PAGO_GRUPAL -> {
                for (ImputacionPagoGrupal imputacion : imputacionRepository.findByOperacionId(op.getId())) {
                    Usuario imputado = imputacion.getUsuario();
                    if (imputado.getRut().equals(op.getRegistradoPor().getRut())) continue;
                    ParticipanteDeudaGrupal participante =
                            participanteActivoGrupal(deuda.getId(), imputado);
                    BigDecimal nuevo = participante.getResponsabilidadPendiente()
                            .subtract(imputacion.getMonto());
                    if (nuevo.signum() < 0) {
                        throw conflicto("La responsabilidad de " + nombre(imputado)
                                + " cambió y ya no alcanza para aplicar la imputación.");
                    }
                    participante.setResponsabilidadPendiente(nuevo);
                }
            }
            case CAMBIO_REPARTO, SALIDA_DEUDA -> {
                for (CambioResponsabilidadGrupal cambio
                        : cambioResponsabilidadRepository.findByOperacionId(op.getId())) {
                    ParticipanteDeudaGrupal participante = participanteGrupalRepository
                            .findByDeudaIdAndUsuarioRut(deuda.getId(), cambio.getUsuario().getRut())
                            .orElseThrow(() -> new EntityNotFoundException(
                                    "Participante de la deuda compartida no encontrado."));
                    if (cambio.getUsuario().getRut().equals(op.getRegistradoPor().getRut())
                            && op.getTipoOperacion() == TipoOperacionColaborativa.SALIDA_DEUDA) {
                        if (participante.getEstado() != EstadoParticipanteDeudaGrupal.ACTIVO) {
                            throw conflicto("Ya saliste de esta deuda compartida.");
                        }
                        participante.setResponsabilidadPendiente(
                                BigDecimal.ZERO.setScale(ESCALA_DINERO, RoundingMode.HALF_UP));
                        participante.setEstado(EstadoParticipanteDeudaGrupal.SALIO);
                    } else {
                        if (participante.getEstado() != EstadoParticipanteDeudaGrupal.ACTIVO) {
                            throw conflicto("Un participante afectado ya no está activo.");
                        }
                        participante.setResponsabilidadPendiente(cambio.getNuevoPendiente());
                    }
                }
            }
            default -> throw new IllegalStateException(
                    "Tipo de operación incompatible con una deuda compartida.");
        }
    }

    private void notificarParticipantesGrupal(OperacionColaborativa op, Long deudaId) {
        boolean esCambio = op.getTipoOperacion() == TipoOperacionColaborativa.CAMBIO_REPARTO
                || op.getTipoOperacion() == TipoOperacionColaborativa.SALIDA_DEUDA;
        for (ParticipanteDeudaGrupal miembro : participantesGrupalesActivos(deudaId)) {
            if (miembro.getUsuario().getRut().equals(op.getRegistradoPor().getRut())) continue;
            if (confirmacionRepository.findByOperacionIdAndUsuarioRut(op.getId(),
                    miembro.getUsuario().getRut()).isPresent()) continue;
            guardarActividad(miembro.getUsuario(), op.getEstado() == EstadoOperacionColaborativa.PENDIENTE
                    ? (esCambio ? TipoActividadColaborativa.CAMBIO_PENDIENTE
                            : TipoActividadColaborativa.MOVIMIENTO_PENDIENTE)
                    : (esCambio ? TipoActividadColaborativa.CAMBIO_CONFIRMADO
                            : TipoActividadColaborativa.MOVIMIENTO_CONFIRMADO),
                    op, false);
        }
    }

    private void validarMiembroMeta(Long metaId, Usuario actor) {
        boolean esMiembro = participanteRepository.findByMetaIdAndUsuarioRut(metaId, actor.getRut())
                .filter(p -> p.getEstado() == EstadoParticipanteMeta.ACTIVO).isPresent();
        if (!esMiembro) throw new ErrorNegocio(CodigoError.PROHIBIDO);
    }

    private static void validarMiembroDeuda(DeudaDirecta deuda, Usuario actor) {
        boolean esParte = (deuda.getDeudor() != null && deuda.getDeudor().getRut().equals(actor.getRut()))
                || (deuda.getAcreedor() != null && deuda.getAcreedor().getRut().equals(actor.getRut()));
        if (!esParte) throw new ErrorNegocio(CodigoError.PROHIBIDO);
    }

    private static void validarSaldoMeta(MetaAhorro meta, BigDecimal monto) {
        if (monto.compareTo(meta.getMontoActual()) > 0) {
            throw conflicto("El movimiento supera el saldo disponible de la meta.");
        }
    }

    private void notificarParticipantesMeta(OperacionColaborativa op, Long metaId) {
        for (ParticipanteMeta miembro : participantesMeta(metaId)) {
            if (miembro.getUsuario().getRut().equals(op.getRegistradoPor().getRut())) continue;
            if (confirmacionRepository.findByOperacionIdAndUsuarioRut(op.getId(),
                    miembro.getUsuario().getRut()).isPresent()) continue;
            guardarActividad(miembro.getUsuario(),
                    op.getEstado() == EstadoOperacionColaborativa.PENDIENTE
                            ? TipoActividadColaborativa.MOVIMIENTO_PENDIENTE
                            : TipoActividadColaborativa.MOVIMIENTO_CONFIRMADO,
                    op, false);
        }
    }

    private void notificarParticipantesDeuda(OperacionColaborativa op, DeudaDirecta deuda) {
        Usuario[] partes = {deuda.getDeudor(), deuda.getAcreedor()};
        for (Usuario parte : partes) {
            if (parte == null || parte.getRut().equals(op.getRegistradoPor().getRut())) continue;
            if (confirmacionRepository.findByOperacionIdAndUsuarioRut(op.getId(), parte.getRut()).isPresent()) continue;
            guardarActividad(parte, op.getEstado() == EstadoOperacionColaborativa.PENDIENTE
                    ? TipoActividadColaborativa.MOVIMIENTO_PENDIENTE
                    : TipoActividadColaborativa.MOVIMIENTO_CONFIRMADO, op,
                    false);
        }
    }

    private void guardarActividad(Usuario usuario, TipoActividadColaborativa tipo,
                                  OperacionColaborativa op, boolean requiereAccion) {
        ActividadColaborativa actividad = new ActividadColaborativa();
        actividad.setUsuario(usuario);
        actividad.setTipo(tipo);
        actividad.setTipoRecurso(op.getTipoRecurso());
        actividad.setRecursoId(op.getRecursoId());
        actividad.setOperacion(op);
        actividad.setAccionRequerida(requiereAccion);
        actividad.setLeida(false);
        actividadRepository.save(actividad);
    }

    private void notificarResultado(OperacionColaborativa op, TipoActividadColaborativa tipo) {
        guardarActividad(op.getRegistradoPor(), tipo, op, false);
        for (ActividadColaborativa actividad : actividadRepository.findByOperacionId(op.getId())) {
            actividad.setAccionRequerida(false);
        }
    }

    private void cerrarAccionesPendientes(OperacionColaborativa op) {
        actividadRepository.findByOperacionId(op.getId()).forEach(a -> a.setAccionRequerida(false));
    }

    private Usuario usuarioActual() {
        return usuarioRepository.findById(securityUtils.getAuthenticatedRut())
                .orElseThrow(() -> new EntityNotFoundException("Usuario autenticado no encontrado."));
    }

    private OperacionColaborativaDTO convertir(OperacionColaborativa op) {
        List<AtribucionMetaDTO> atribuciones = op.getTipoOperacion() == TipoOperacionColaborativa.GASTO_META
                ? asignacionRepository.findByOperacionId(op.getId()).stream()
                    .map(a -> new AtribucionMetaDTO(nombre(a.getUsuario()), a.getMonto()))
                    .toList()
                : List.of();
        List<MontoParticipanteDTO> imputacionesPago = op.getTipoOperacion() == TipoOperacionColaborativa.PAGO_GRUPAL
                ? imputacionRepository.findByOperacionId(op.getId()).stream()
                    .map(i -> new MontoParticipanteDTO(i.getUsuario().getEmail(), nombre(i.getUsuario()), i.getMonto()))
                    .toList()
                : List.of();
        List<MontoParticipanteDTO> cambiosResponsabilidad =
                op.getTipoOperacion() == TipoOperacionColaborativa.CAMBIO_REPARTO
                        || op.getTipoOperacion() == TipoOperacionColaborativa.SALIDA_DEUDA
                ? cambioResponsabilidadRepository.findByOperacionId(op.getId()).stream()
                    .map(c -> new MontoParticipanteDTO(c.getUsuario().getEmail(), nombre(c.getUsuario()),
                            c.getNuevoPendiente()))
                    .toList()
                : List.of();
        return new OperacionColaborativaDTO(op.getId(), op.getTipoRecurso(), op.getRecursoId(),
                op.getTipoOperacion(), op.getMonto(), op.getDescripcion(),
                nombre(op.getRegistradoPor()), op.getAtribuidoA() == null ? null : nombre(op.getAtribuidoA()),
                op.getEstado(), op.getCreadoEn(), op.getNuevoMontoObjetivo(), op.getNuevaFechaLimite(),
                op.getNuevoSaldoPendiente(), op.isCancelarMeta(), atribuciones,
                imputacionesPago, cambiosResponsabilidad);
    }

    private static String nombre(Usuario usuario) {
        return usuario.getNombre() + " " + usuario.getApellido();
    }

    private static ErrorNegocio datosInvalidos(String mensaje) {
        return new ErrorNegocio(CodigoError.DATOS_INVALIDOS, mensaje);
    }

    private static ErrorNegocio conflicto(String mensaje) {
        return new ErrorNegocio(CodigoError.CONFLICTO_REGLA_NEGOCIO, mensaje);
    }
}
