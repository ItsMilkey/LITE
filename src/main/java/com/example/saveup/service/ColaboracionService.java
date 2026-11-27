package com.example.saveup.service;

import com.example.saveup.dto.*;
import com.example.saveup.error.CodigoError;
import com.example.saveup.error.ErrorNegocio;
import com.example.saveup.model.*;
import com.example.saveup.model.enums.*;
import com.example.saveup.repository.*;
import com.example.saveup.security.SecurityUtils;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
public class ColaboracionService {
    private static final Duration VIGENCIA_INVITACION = Duration.ofDays(7);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final MetaAhorroRepository metaRepository;
    private final DeudaDirectaRepository deudaRepository;
    private final ParticipanteMetaRepository participanteRepository;
    private final InvitacionColaborativaRepository invitacionRepository;
    private final ActividadColaborativaRepository actividadRepository;
    private final UsuarioRepository usuarioRepository;
    private final DeudaGrupalRepository deudaGrupalRepository;
    private final ParticipanteDeudaGrupalRepository participanteGrupalRepository;
    private final CuotaDeudaGrupalRepository cuotaGrupalRepository;
    private final ImputacionPagoGrupalRepository imputacionGrupalRepository;
    private final OperacionColaborativaRepository operacionRepository;
    private final SecurityUtils securityUtils;
    private final OperacionColaborativaService operaciones;

    public ColaboracionService(MetaAhorroRepository metaRepository,
                               DeudaDirectaRepository deudaRepository,
                               ParticipanteMetaRepository participanteRepository,
                               InvitacionColaborativaRepository invitacionRepository,
                               ActividadColaborativaRepository actividadRepository,
                               UsuarioRepository usuarioRepository,
                               DeudaGrupalRepository deudaGrupalRepository,
                               ParticipanteDeudaGrupalRepository participanteGrupalRepository,
                               CuotaDeudaGrupalRepository cuotaGrupalRepository,
                               ImputacionPagoGrupalRepository imputacionGrupalRepository,
                               OperacionColaborativaRepository operacionRepository,
                               SecurityUtils securityUtils,
                               OperacionColaborativaService operaciones) {
        this.metaRepository = metaRepository;
        this.deudaRepository = deudaRepository;
        this.participanteRepository = participanteRepository;
        this.invitacionRepository = invitacionRepository;
        this.actividadRepository = actividadRepository;
        this.usuarioRepository = usuarioRepository;
        this.deudaGrupalRepository = deudaGrupalRepository;
        this.participanteGrupalRepository = participanteGrupalRepository;
        this.cuotaGrupalRepository = cuotaGrupalRepository;
        this.imputacionGrupalRepository = imputacionGrupalRepository;
        this.operacionRepository = operacionRepository;
        this.securityUtils = securityUtils;
        this.operaciones = operaciones;
    }

    @Transactional
    public MetaCompartidaCreadaDTO crearMetaCompartida(CrearMetaCompartidaDTO dto) {
        Usuario creador = usuarioActual();
        validarEmailsInvitados(dto.emailsInvitados(), creador.getEmail());

        MetaAhorro meta = new MetaAhorro();
        meta.setUsuario(creador);
        meta.setNombre(dto.nombre().trim());
        meta.setMontoObjetivo(dto.montoObjetivo());
        meta.setFechaLimite(dto.fechaLimite());
        meta.setCompartida(true);
        meta.setPermisoEdicionCompartida(dto.permisoEdicion());
        meta.setEstadoCompartida(EstadoMetaCompartida.PENDIENTE);
        meta = metaRepository.save(meta);

        ParticipanteMeta participante = new ParticipanteMeta();
        participante.setMeta(meta);
        participante.setUsuario(creador);
        participante.setEstado(EstadoParticipanteMeta.ACTIVO);
        participante.setPermisoEdicion(dto.permisoEdicion());
        participanteRepository.save(participante);

        List<InvitacionColaborativaDTO> invitaciones = new ArrayList<>();
        for (String email : dto.emailsInvitados()) {
            CreadaInvitacion creada = crearInvitacion(TipoRecursoColaborativo.META, meta.getId(),
                    meta.getNombre(), email, creador, dto.permisoEdicion());
            invitaciones.add(convertirInvitacion(creada.invitacion(), creada.codigo()));
        }
        return new MetaCompartidaCreadaDTO(convertirMeta(meta), invitaciones);
    }

    @Transactional
    public DeudaDirectaResponseDTO crearDeudaDirecta(CrearDeudaDirectaDTO dto) {
        Usuario creador = usuarioActual();
        String email = normalizarEmail(dto.emailContraparte());
        if (email.equals(normalizarEmail(creador.getEmail()))) {
            throw datosInvalidos("La contraparte debe ser otra persona.");
        }

        DeudaDirecta deuda = new DeudaDirecta();
        deuda.setNombre(dto.nombre().trim());
        deuda.setDescripcion(dto.descripcion());
        deuda.setMontoOriginal(dto.monto().setScale(2, java.math.RoundingMode.HALF_UP));
        deuda.setSaldoPendiente(deuda.getMontoOriginal());
        deuda.setCreador(creador);
        deuda.setPermisoEdicion(dto.permisoEdicion());
        deuda.setEstado(EstadoDeudaDirecta.PENDIENTE);
        deuda.setCreadorEsDeudor(dto.direccion() == DireccionDeudaDirecta.YO_DEBO);
        if (deuda.isCreadorEsDeudor()) {
            deuda.setDeudor(creador);
        } else {
            deuda.setAcreedor(creador);
        }
        deuda = deudaRepository.save(deuda);

        CreadaInvitacion creada = crearInvitacion(TipoRecursoColaborativo.DEUDA_DIRECTA,
                deuda.getId(), deuda.getNombre(), email, creador, dto.permisoEdicion());
        return convertirDeuda(deuda, convertirInvitacion(creada.invitacion(), creada.codigo()),
                creador.getRut());
    }

    /**
     * Alta de una deuda compartida con un acreedor externo (fase 2).
     *
     * `participantes` incluye a la persona creadora. La suma de
     * responsabilidades debe coincidir con el total; las cuotas opcionales
     * también. Registrar la deuda no toca el efectivo de nadie: refleja la
     * obligación existente con el tercero.
     */
    @Transactional
    public DeudaGrupalCreadaDTO crearDeudaGrupal(CrearDeudaGrupalDTO dto) {
        Usuario creador = usuarioActual();
        java.math.BigDecimal total = dto.montoTotal().setScale(2, java.math.RoundingMode.HALF_UP);

        Map<String, java.math.BigDecimal> responsabilidades = new LinkedHashMap<>();
        boolean incluyeCreador = false;
        for (CrearDeudaGrupalDTO.ResponsabilidadParticipanteDTO participante : dto.participantes()) {
            String email = normalizarEmail(participante.email());
            if (!responsabilidades.containsKey(email)) {
                responsabilidades.put(email, participante.monto().setScale(2, java.math.RoundingMode.HALF_UP));
            }
            if (email.equals(normalizarEmail(creador.getEmail()))) {
                incluyeCreador = true;
            }
        }
        if (responsabilidades.size() != dto.participantes().size()) {
            throw datosInvalidos("Los correos de los participantes no pueden repetirse.");
        }
        if (!incluyeCreador) {
            throw datosInvalidos("Incluye tu propio correo con tu responsabilidad.");
        }
        if (responsabilidades.size() < 2) {
            throw datosInvalidos("Una deuda compartida necesita al menos dos participantes.");
        }
        java.math.BigDecimal suma = responsabilidades.values().stream()
                .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
        if (suma.compareTo(total) != 0) {
            throw datosInvalidos("La suma de responsabilidades debe coincidir con el total de la deuda.");
        }
        if (dto.cuotas() != null && !dto.cuotas().isEmpty()) {
            java.math.BigDecimal sumaCuotas = dto.cuotas().stream()
                    .map(CrearDeudaGrupalDTO.CuotaGrupalDTO::monto)
                    .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add)
                    .setScale(2, java.math.RoundingMode.HALF_UP);
            if (sumaCuotas.compareTo(total) != 0) {
                throw datosInvalidos("La suma de las cuotas debe coincidir con el total de la deuda.");
            }
        }

        DeudaGrupal deuda = new DeudaGrupal();
        deuda.setNombre(dto.nombre().trim());
        deuda.setDescripcion(dto.descripcion() == null ? null : dto.descripcion().trim());
        deuda.setAcreedorExterno(dto.acreedorExterno().trim());
        deuda.setMontoTotal(total);
        deuda.setSaldoPendiente(total);
        deuda.setCreador(creador);
        deuda.setPermisoEdicion(dto.permisoEdicion());
        deuda.setEstado(EstadoDeudaGrupal.PENDIENTE);
        deuda = deudaGrupalRepository.save(deuda);

        ParticipanteDeudaGrupal propio = new ParticipanteDeudaGrupal();
        propio.setDeuda(deuda);
        propio.setUsuario(creador);
        propio.setEstado(EstadoParticipanteDeudaGrupal.ACTIVO);
        propio.setResponsabilidadOriginal(responsabilidades.get(normalizarEmail(creador.getEmail())));
        propio.setResponsabilidadPendiente(propio.getResponsabilidadOriginal());
        participanteGrupalRepository.save(propio);

        if (dto.cuotas() != null) {
            int numero = 1;
            for (CrearDeudaGrupalDTO.CuotaGrupalDTO cuota : dto.cuotas()) {
                CuotaDeudaGrupal fila = new CuotaDeudaGrupal();
                fila.setDeuda(deuda);
                fila.setNumero(numero++);
                fila.setMonto(cuota.monto().setScale(2, java.math.RoundingMode.HALF_UP));
                fila.setFechaVencimiento(cuota.fechaVencimiento());
                cuotaGrupalRepository.save(fila);
            }
        }

        List<InvitacionColaborativaDTO> invitaciones = new ArrayList<>();
        for (Map.Entry<String, java.math.BigDecimal> entry : responsabilidades.entrySet()) {
            String email = entry.getKey();
            if (email.equals(normalizarEmail(creador.getEmail()))) continue;
            CreadaInvitacion creada = crearInvitacion(TipoRecursoColaborativo.DEUDA_GRUPAL,
                    deuda.getId(), deuda.getNombre(), email, creador, dto.permisoEdicion(),
                    entry.getValue());
            invitaciones.add(convertirInvitacion(creada.invitacion(), creada.codigo()));
        }
        return new DeudaGrupalCreadaDTO(convertirDeudaGrupal(deuda, creador.getRut()), invitaciones);
    }

    @Transactional(readOnly = true)
    public List<DeudaGrupalResponseDTO> deudasGrupales() {
        String rut = securityUtils.getAuthenticatedRut();
        return participanteGrupalRepository
                .findByUsuarioRutAndEstado(rut, EstadoParticipanteDeudaGrupal.ACTIVO)
                .stream().map(ParticipanteDeudaGrupal::getDeuda)
                .distinct()
                .sorted(java.util.Comparator.comparing(DeudaGrupal::getCreadoEn).reversed()
                        .thenComparing(DeudaGrupal::getId,
                                java.util.Comparator.reverseOrder()))
                .map(deuda -> convertirDeudaGrupal(deuda, rut))
                .toList();
    }

    /**
     * Cancela una deuda grupal que todavía no activó nadie: solo la persona
     * creadora y solo mientras esté PENDIENTE. Una vez activa, la deuda con
     * el acreedor externo solo se salda con pagos reales.
     */
    @Transactional
    public void cancelarDeudaGrupal(Long deudaId) {
        Usuario actor = usuarioActual();
        DeudaGrupal deuda = deudaGrupalRepository.findByIdForUpdate(deudaId)
                .orElseThrow(() -> new EntityNotFoundException("Deuda compartida no encontrada."));
        if (!deuda.getCreador().getRut().equals(actor.getRut())) {
            throw new ErrorNegocio(CodigoError.PROHIBIDO);
        }
        if (deuda.getEstado() != EstadoDeudaGrupal.PENDIENTE) {
            throw conflicto("Solo se puede cancelar una deuda compartida antes de que alguien la acepte.");
        }
        deuda.setEstado(EstadoDeudaGrupal.CANCELADA);
        invitacionRepository.findByTipoRecursoAndRecursoIdAndEstado(
                        TipoRecursoColaborativo.DEUDA_GRUPAL, deuda.getId(),
                        EstadoInvitacionColaborativa.PENDIENTE)
                .forEach(i -> i.setEstado(EstadoInvitacionColaborativa.REVOCADA));
    }

    /**
     * Propone una deuda directa por el adelanto de un pago grupal: quien
     * desembolsó más de lo que se le imputó deja constancia de la diferencia
     * y la otra persona la acepta como cualquier deuda directa.
     */
    @Transactional
    public DeudaDirectaResponseDTO registrarAdelanto(Long deudaId, Long operacionId,
                                                     RegistrarAdelantoDTO dto) {
        Usuario actor = usuarioActual();
        DeudaGrupal deuda = deudaGrupalRepository.findById(deudaId)
                .orElseThrow(() -> new EntityNotFoundException("Deuda compartida no encontrada."));
        if (participanteGrupalRepository.findByDeudaIdAndUsuarioRut(deudaId, actor.getRut()).isEmpty()) {
            throw new ErrorNegocio(CodigoError.PROHIBIDO);
        }
        OperacionColaborativa operacion = operacionRepository.findById(operacionId)
                .orElseThrow(() -> new EntityNotFoundException("Operación colaborativa no encontrada."));
        if (operacion.getTipoRecurso() != TipoRecursoColaborativo.DEUDA_GRUPAL
                || !operacion.getRecursoId().equals(deudaId)
                || operacion.getTipoOperacion() != TipoOperacionColaborativa.PAGO_GRUPAL) {
            throw datosInvalidos("La operación no es un pago de esta deuda compartida.");
        }
        if (!operacion.getRegistradoPor().getRut().equals(actor.getRut())) {
            throw new ErrorNegocio(CodigoError.PROHIBIDO,
                    "Solo quien desembolsó el pago puede proponer el adelanto.");
        }
        if (operacion.getEstado() != EstadoOperacionColaborativa.CONFIRMADO) {
            throw conflicto("Propón el adelanto cuando el pago esté confirmado.");
        }
        Usuario deudor = usuarioRepository.findByEmailIgnoreCase(normalizarEmail(dto.email()))
                .orElseThrow(() -> new EntityNotFoundException("No se encontró a la persona indicada."));
        if (deudor.getRut().equals(actor.getRut())) {
            throw datosInvalidos("No puedes registrar un adelanto a tu favor.");
        }
        java.math.BigDecimal imputado = imputacionGrupalRepository.findByOperacionId(operacionId)
                .stream()
                .filter(i -> i.getUsuario().getRut().equals(deudor.getRut()))
                .map(ImputacionPagoGrupal::getMonto)
                .findFirst()
                .orElseThrow(() -> datosInvalidos(
                        "Esa persona no tiene parte imputada en el pago indicado."));
        java.math.BigDecimal yaAdelantado = yaAdelantadoPor(operacionId, deudor);
        java.math.BigDecimal disponible = imputado.subtract(yaAdelantado);
        if (disponible.signum() <= 0) {
            throw conflicto("Ya registraste el adelanto de esa persona en este pago.");
        }

        DeudaDirecta directa = new DeudaDirecta();
        String nombreDeuda = "Adelanto · " + deuda.getNombre();
        directa.setNombre(nombreDeuda.length() > 100 ? nombreDeuda.substring(0, 100) : nombreDeuda);
        String descripcion = dto.descripcion() == null || dto.descripcion().isBlank()
                ? "Adelanto por el pago de la deuda compartida «" + deuda.getNombre() + "»."
                : dto.descripcion().trim();
        directa.setDescripcion(descripcion.length() > 255 ? descripcion.substring(0, 255) : descripcion);
        directa.setMontoOriginal(disponible);
        directa.setSaldoPendiente(disponible);
        directa.setCreador(actor);
        directa.setAcreedor(actor);
        directa.setCreadorEsDeudor(false);
        directa.setPermisoEdicion(PermisoEdicionCompartida.TODOS);
        directa.setEstado(EstadoDeudaDirecta.PENDIENTE);
        directa.setOrigenDeudaGrupalId(deuda.getId());
        directa.setOrigenOperacionId(operacionId);
        deudaRepository.save(directa);

        CreadaInvitacion creada = crearInvitacion(TipoRecursoColaborativo.DEUDA_DIRECTA,
                directa.getId(), directa.getNombre(), deudor.getEmail(), actor,
                PermisoEdicionCompartida.TODOS);
        return convertirDeuda(directa, convertirInvitacion(creada.invitacion(), creada.codigo()),
                actor.getRut());
    }

    @Transactional(readOnly = true)
    public List<InvitacionColaborativaDTO> invitacionesPendientes() {
        String email = normalizarEmail(usuarioActual().getEmail());
        return invitacionRepository.findByEmailInvitadoIgnoreCaseAndEstadoOrderByCreadoEnDesc(
                        email, EstadoInvitacionColaborativa.PENDIENTE)
                .stream()
                .filter(i -> i.getExpiraEn().after(new Date()))
                .map(i -> convertirInvitacion(i, null))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MetaCompartidaResponseDTO> metasCompartidas() {
        String rut = securityUtils.getAuthenticatedRut();
        return participanteRepository.findByUsuarioRutAndEstado(rut, EstadoParticipanteMeta.ACTIVO)
                .stream()
                .map(ParticipanteMeta::getMeta)
                .distinct()
                .map(meta -> {
                    List<ParticipanteMeta> participantes = participanteRepository.findByMetaIdAndEstado(
                            meta.getId(), EstadoParticipanteMeta.ACTIVO);
                    PermisoEdicionCompartida permiso = participantes.stream()
                            .filter(p -> p.getMeta().getUsuario().getRut().equals(meta.getUsuario().getRut()))
                            .findFirst().map(ParticipanteMeta::getPermisoEdicion)
                            .orElse(PermisoEdicionCompartida.SOLO_CREADOR);
                    List<ParticipanteMetaDTO> miembros = participantes.stream()
                            .map(p -> new ParticipanteMetaDTO(p.getId(), nombre(p.getUsuario()),
                                    p.getUsuario().getEmail(),
                                    p.getUsuario().getRut().equals(meta.getUsuario().getRut()),
                                    p.getUsuario().getRut().equals(rut)))
                            .toList();
                    return new MetaCompartidaResponseDTO(meta.getId(), meta.getNombre(), meta.getMontoObjetivo(),
                            meta.getFechaLimite(), meta.getMontoActual(), meta.getEstadoCompartida(), permiso,
                            miembros, invitacionesPendientes(TipoRecursoColaborativo.META, meta.getId()));
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DeudaDirectaResponseDTO> deudasDirectas() {
        String rut = securityUtils.getAuthenticatedRut();
        return deudaRepository.findByDeudorRutOrAcreedorRutOrderByCreadoEnDesc(rut, rut)
                .stream()
                .map(deuda -> convertirDeuda(deuda, null, rut))
                .toList();
    }

    @Transactional
    public AceptarInvitacionResponseDTO aceptarInvitacion(AceptarInvitacionDTO dto) {
        String hash = sha256(dto.codigo().trim());
        InvitacionColaborativa invitacion = invitacionRepository.findByCodigoHash(hash)
                .orElseThrow(() -> new EntityNotFoundException("Invitación no encontrada."));
        return aceptarInvitacion(invitacion, usuarioActual());
    }

    @Transactional
    public AceptarInvitacionResponseDTO aceptarInvitacion(Long invitacionId) {
        InvitacionColaborativa invitacion = invitacionRepository.findById(invitacionId)
                .orElseThrow(() -> new EntityNotFoundException("Invitación no encontrada."));
        return aceptarInvitacion(invitacion, usuarioActual());
    }

    private AceptarInvitacionResponseDTO aceptarInvitacion(InvitacionColaborativa invitacion, Usuario usuario) {
        if (invitacion.getEstado() != EstadoInvitacionColaborativa.PENDIENTE) {
            throw conflicto("La invitación ya fue respondida o revocada.");
        }
        if (!invitacion.getExpiraEn().after(new Date())) {
            throw conflicto("La invitación venció.");
        }
        if (!normalizarEmail(invitacion.getEmailInvitado()).equals(normalizarEmail(usuario.getEmail()))) {
            throw new ErrorNegocio(CodigoError.PROHIBIDO, "La invitación fue emitida para otro correo.");
        }

        String nombre;
        if (invitacion.getTipoRecurso() == TipoRecursoColaborativo.META) {
            MetaAhorro meta = metaRepository.findByIdForUpdate(invitacion.getRecursoId())
                    .orElseThrow(() -> new EntityNotFoundException("Meta no encontrada."));
            if (meta.getEstadoCompartida() == EstadoMetaCompartida.CANCELADA) {
                throw conflicto("La meta ya fue cancelada y no admite nuevas personas.");
            }
            if (participanteRepository.findByMetaIdAndUsuarioRut(meta.getId(), usuario.getRut()).isPresent()) {
                throw conflicto("Ya perteneces a esta meta.");
            }
            ParticipanteMeta participante = new ParticipanteMeta();
            participante.setMeta(meta);
            participante.setUsuario(usuario);
            participante.setEstado(EstadoParticipanteMeta.ACTIVO);
            participante.setPermisoEdicion(invitacion.getPermisoEdicion());
            participanteRepository.save(participante);
            meta.setEstadoCompartida(EstadoMetaCompartida.ACTIVA);
            metaRepository.save(meta);
            nombre = meta.getNombre();
        } else if (invitacion.getTipoRecurso() == TipoRecursoColaborativo.DEUDA_GRUPAL) {
            DeudaGrupal deuda = deudaGrupalRepository.findByIdForUpdate(invitacion.getRecursoId())
                    .orElseThrow(() -> new EntityNotFoundException("Deuda compartida no encontrada."));
            if (deuda.getEstado() == EstadoDeudaGrupal.CANCELADA) {
                throw conflicto("La deuda compartida ya fue cancelada y no admite nuevas personas.");
            }
            if (deuda.getEstado() == EstadoDeudaGrupal.SALDADA) {
                throw conflicto("La deuda compartida ya está saldada y no admite nuevas personas.");
            }
            if (participanteGrupalRepository
                    .findByDeudaIdAndUsuarioRut(deuda.getId(), usuario.getRut()).isPresent()) {
                throw conflicto("Ya perteneces a esta deuda compartida.");
            }
            java.math.BigDecimal responsabilidad = invitacion.getResponsabilidadInvitada();
            if (responsabilidad == null || responsabilidad.signum() <= 0) {
                throw conflicto("La invitación no trae la responsabilidad ofrecida.");
            }
            ParticipanteDeudaGrupal participante = new ParticipanteDeudaGrupal();
            participante.setDeuda(deuda);
            participante.setUsuario(usuario);
            participante.setEstado(EstadoParticipanteDeudaGrupal.ACTIVO);
            participante.setResponsabilidadOriginal(responsabilidad);
            participante.setResponsabilidadPendiente(responsabilidad);
            participanteGrupalRepository.save(participante);
            if (deuda.getEstado() == EstadoDeudaGrupal.PENDIENTE) {
                deuda.setEstado(EstadoDeudaGrupal.ACTIVA);
            }
            nombre = deuda.getNombre();
        } else {
            DeudaDirecta deuda = deudaRepository.findById(invitacion.getRecursoId())
                    .orElseThrow(() -> new EntityNotFoundException("Deuda no encontrada."));
            if (deuda.isCreadorEsDeudor()) deuda.setAcreedor(usuario);
            else deuda.setDeudor(usuario);
            deuda.setEstado(EstadoDeudaDirecta.ACTIVA);
            deudaRepository.save(deuda);
            nombre = deuda.getNombre();
        }

        invitacion.setEstado(EstadoInvitacionColaborativa.ACEPTADA);
        invitacion.setAceptadoPor(usuario);
        invitacionRepository.save(invitacion);
        cerrarAccionInvitacion(invitacion.getId());
        guardarActividad(invitacion.getCreador(), TipoActividadColaborativa.INVITACION_ACEPTADA,
                invitacion.getTipoRecurso(), invitacion.getRecursoId(), null, invitacion, false);
        return new AceptarInvitacionResponseDTO(invitacion.getTipoRecurso(), invitacion.getRecursoId(), nombre);
    }

    @Transactional
    public void rechazarInvitacion(AceptarInvitacionDTO dto) {
        InvitacionColaborativa invitacion = invitacionRepository.findByCodigoHash(sha256(dto.codigo().trim()))
                .orElseThrow(() -> new EntityNotFoundException("Invitación no encontrada."));
        rechazarInvitacion(invitacion, usuarioActual());
    }

    @Transactional
    public void rechazarInvitacion(Long invitacionId) {
        InvitacionColaborativa invitacion = invitacionRepository.findById(invitacionId)
                .orElseThrow(() -> new EntityNotFoundException("Invitación no encontrada."));
        rechazarInvitacion(invitacion, usuarioActual());
    }

    private void rechazarInvitacion(InvitacionColaborativa invitacion, Usuario usuario) {
        if (invitacion.getEstado() != EstadoInvitacionColaborativa.PENDIENTE
                || !invitacion.getExpiraEn().after(new Date())) {
            throw conflicto("La invitación ya no está vigente.");
        }
        if (!normalizarEmail(invitacion.getEmailInvitado()).equals(normalizarEmail(usuario.getEmail()))) {
            throw new ErrorNegocio(CodigoError.PROHIBIDO);
        }
        invitacion.setEstado(EstadoInvitacionColaborativa.RECHAZADA);
        cerrarAccionInvitacion(invitacion.getId());
        guardarActividad(invitacion.getCreador(), TipoActividadColaborativa.INVITACION_RECHAZADA,
                invitacion.getTipoRecurso(), invitacion.getRecursoId(), null, invitacion, false);
    }

    @Transactional
    public void revocarInvitacion(Long invitacionId) {
        Usuario actor = usuarioActual();
        InvitacionColaborativa invitacion = invitacionRepository.findById(invitacionId)
                .orElseThrow(() -> new EntityNotFoundException("Invitación no encontrada."));
        if (!invitacion.getCreador().getRut().equals(actor.getRut())) {
            throw new ErrorNegocio(CodigoError.PROHIBIDO);
        }
        if (invitacion.getEstado() != EstadoInvitacionColaborativa.PENDIENTE) {
            throw conflicto("Solo se pueden revocar invitaciones pendientes.");
        }
        invitacion.setEstado(EstadoInvitacionColaborativa.REVOCADA);
        cerrarAccionInvitacion(invitacion.getId());
    }

    @Transactional(readOnly = true)
    public List<ActividadColaborativaDTO> actividad() {
        return actividadRepository.findByUsuarioRutOrderByCreadoEnDescIdDesc(
                        securityUtils.getAuthenticatedRut())
                .stream()
                .map(a -> new ActividadColaborativaDTO(a.getId(), a.getTipo(), a.getTipoRecurso(),
                        a.getRecursoId(), idOperacion(a), idInvitacion(a),
                        a.getOperacion() == null ? null : operaciones.detalleColaborativa(idOperacion(a)),
                        a.getInvitacion() == null ? null : convertirInvitacion(a.getInvitacion(), null),
                        a.isAccionRequerida(),
                        a.isLeida(), a.getCreadoEn()))
                .toList();
    }

    @Transactional
    public void marcarActividadLeida(Long actividadId) {
        String rut = securityUtils.getAuthenticatedRut();
        ActividadColaborativa actividad = actividadRepository.findByIdAndUsuarioRut(actividadId, rut)
                .orElseThrow(() -> new EntityNotFoundException("Actividad no encontrada."));
        actividad.setLeida(true);
    }

    /**
     * Suma los adelantos ya registrados para una persona en un pago. Antes de
     * que la contraparte acepte, la deuda directa por adelanto no tiene
     * deudor asignado: la identifica la invitación a su correo.
     */
    private java.math.BigDecimal yaAdelantadoPor(Long operacionId, Usuario deudor) {
        java.math.BigDecimal suma = java.math.BigDecimal.ZERO;
        String email = normalizarEmail(deudor.getEmail());
        for (DeudaDirecta previa : deudaRepository.findByOrigenOperacionId(operacionId)) {
            boolean esDeElla = previa.getDeudor() != null
                    && previa.getDeudor().getRut().equals(deudor.getRut());
            if (!esDeElla) {
                esDeElla = invitacionRepository
                        .findByTipoRecursoAndRecursoId(TipoRecursoColaborativo.DEUDA_DIRECTA, previa.getId())
                        .stream()
                        .anyMatch(i -> normalizarEmail(i.getEmailInvitado()).equals(email)
                                && i.getEstado() != EstadoInvitacionColaborativa.RECHAZADA
                                && i.getEstado() != EstadoInvitacionColaborativa.REVOCADA
                                && i.getEstado() != EstadoInvitacionColaborativa.EXPIRADA);
            }
            if (esDeElla) {
                suma = suma.add(previa.getMontoOriginal());
            }
        }
        return suma;
    }

    private CreadaInvitacion crearInvitacion(TipoRecursoColaborativo tipo, Long recursoId,
                                             String nombre, String email, Usuario creador,
                                             PermisoEdicionCompartida permisoEdicion) {
        return crearInvitacion(tipo, recursoId, nombre, email, creador, permisoEdicion, null);
    }

    private CreadaInvitacion crearInvitacion(TipoRecursoColaborativo tipo, Long recursoId,
                                             String nombre, String email, Usuario creador,
                                             PermisoEdicionCompartida permisoEdicion,
                                             java.math.BigDecimal responsabilidadInvitada) {
        String normalizado = normalizarEmail(email);
        if (normalizado.equals(normalizarEmail(creador.getEmail()))) {
            throw datosInvalidos("No puedes invitarte a ti mismo.");
        }
        String token = nuevoToken();
        InvitacionColaborativa invitacion = new InvitacionColaborativa();
        invitacion.setCodigoHash(sha256(token));
        invitacion.setTipoRecurso(tipo);
        invitacion.setRecursoId(recursoId);
        invitacion.setEmailInvitado(normalizado);
        invitacion.setCreador(creador);
        invitacion.setPermisoEdicion(permisoEdicion);
        invitacion.setResponsabilidadInvitada(responsabilidadInvitada);
        invitacion.setEstado(EstadoInvitacionColaborativa.PENDIENTE);
        invitacion.setExpiraEn(Date.from(Instant.now().plus(VIGENCIA_INVITACION)));
        InvitacionColaborativa guardada = invitacionRepository.save(invitacion);

        usuarioRepository.findByEmailIgnoreCase(normalizado).ifPresent(destinatario ->
                guardarActividad(destinatario, TipoActividadColaborativa.INVITACION,
                        tipo, recursoId, null, guardada, true));
        return new CreadaInvitacion(guardada, token);
    }

    private void guardarActividad(Usuario usuario, TipoActividadColaborativa tipo,
                                  TipoRecursoColaborativo recurso, Long recursoId,
                                  OperacionColaborativa operacion, InvitacionColaborativa invitacion,
                                  boolean accionRequerida) {
        ActividadColaborativa actividad = new ActividadColaborativa();
        actividad.setUsuario(usuario);
        actividad.setTipo(tipo);
        actividad.setTipoRecurso(recurso);
        actividad.setRecursoId(recursoId);
        actividad.setOperacion(operacion);
        actividad.setInvitacion(invitacion);
        actividad.setAccionRequerida(accionRequerida);
        actividad.setLeida(false);
        actividadRepository.save(actividad);
    }

    private void cerrarAccionInvitacion(Long invitacionId) {
        actividadRepository.findByInvitacionId(invitacionId)
                .forEach(actividad -> actividad.setAccionRequerida(false));
    }

    private Usuario usuarioActual() {
        String rut = securityUtils.getAuthenticatedRut();
        return usuarioRepository.findById(rut)
                .orElseThrow(() -> new EntityNotFoundException("Usuario autenticado no encontrado."));
    }

    private MetaAhorroResponseDTO convertirMeta(MetaAhorro meta) {
        MetaAhorroResponseDTO dto = new MetaAhorroResponseDTO();
        dto.setId(meta.getId());
        dto.setNombre(meta.getNombre());
        dto.setMontoObjetivo(meta.getMontoObjetivo());
        dto.setFechaLimite(meta.getFechaLimite());
        dto.setMontoActual(meta.getMontoActual());
        dto.setCompartida(meta.isCompartida());
        dto.setEstadoCompartida(meta.getEstadoCompartida());
        return dto;
    }

    private InvitacionColaborativaDTO convertirInvitacion(InvitacionColaborativa i, String codigo) {
        if (i.getTipoRecurso() == TipoRecursoColaborativo.META) {
            MetaAhorro meta = metaRepository.findById(i.getRecursoId()).orElse(null);
            return new InvitacionColaborativaDTO(i.getId(), i.getTipoRecurso(), i.getRecursoId(),
                    meta == null ? "" : meta.getNombre(), nombre(i.getCreador()), i.getEmailInvitado(),
                    null, null, null, meta == null ? null : meta.getMontoObjetivo(),
                    meta == null ? null : meta.getFechaLimite(), i.getEstado(), i.getExpiraEn(), codigo,
                    null, null, null);
        }
        if (i.getTipoRecurso() == TipoRecursoColaborativo.DEUDA_GRUPAL) {
            DeudaGrupal deuda = deudaGrupalRepository.findById(i.getRecursoId()).orElse(null);
            return new InvitacionColaborativaDTO(i.getId(), i.getTipoRecurso(), i.getRecursoId(),
                    deuda == null ? "" : deuda.getNombre(), nombre(i.getCreador()), i.getEmailInvitado(),
                    null, null, null, null, null, i.getEstado(), i.getExpiraEn(), codigo,
                    deuda == null ? null : deuda.getAcreedorExterno(),
                    deuda == null ? null : deuda.getMontoTotal(),
                    i.getResponsabilidadInvitada());
        }
        DeudaDirecta deuda = deudaRepository.findById(i.getRecursoId()).orElse(null);
        String deudorNombre = deuda == null ? null : deuda.isCreadorEsDeudor()
                ? nombre(deuda.getCreador()) : i.getEmailInvitado();
        String acreedorNombre = deuda == null ? null : deuda.isCreadorEsDeudor()
                ? i.getEmailInvitado() : nombre(deuda.getCreador());
        return new InvitacionColaborativaDTO(i.getId(), i.getTipoRecurso(), i.getRecursoId(),
                deuda == null ? "" : deuda.getNombre(), nombre(i.getCreador()), i.getEmailInvitado(),
                deudorNombre, acreedorNombre, deuda == null ? null : deuda.getMontoOriginal(),
                null, null, i.getEstado(), i.getExpiraEn(), codigo, null, null, null);
    }

    private DeudaGrupalResponseDTO convertirDeudaGrupal(DeudaGrupal deuda, String rutActual) {
        List<ParticipanteDeudaGrupal> participantes =
                participanteGrupalRepository.findByDeudaIdOrderByCreadoEnAscIdAsc(deuda.getId());
        List<DeudaGrupalResponseDTO.ParticipanteDeudaGrupalDTO> participantesDTO = participantes
                .stream().map(p -> new DeudaGrupalResponseDTO.ParticipanteDeudaGrupalDTO(
                        p.getId(), nombre(p.getUsuario()), p.getUsuario().getEmail(),
                        p.getResponsabilidadOriginal(), p.getResponsabilidadPendiente(),
                        p.getEstado(), p.getUsuario().getRut().equals(rutActual)))
                .toList();
        java.math.BigDecimal miPendiente = participantes.stream()
                .filter(p -> p.getUsuario().getRut().equals(rutActual))
                .map(ParticipanteDeudaGrupal::getResponsabilidadPendiente)
                .findFirst().orElse(java.math.BigDecimal.ZERO);
        boolean participanteActual = participantes.stream()
                .anyMatch(p -> p.getUsuario().getRut().equals(rutActual)
                        && p.getEstado() == EstadoParticipanteDeudaGrupal.ACTIVO);
        List<DeudaGrupalResponseDTO.CuotaGrupalResponseDTO> cuotas = cuotaGrupalRepository
                .findByDeudaIdOrderByNumeroAsc(deuda.getId()).stream()
                .map(c -> new DeudaGrupalResponseDTO.CuotaGrupalResponseDTO(
                        c.getNumero(), c.getMonto(), c.getFechaVencimiento()))
                .toList();
        return new DeudaGrupalResponseDTO(deuda.getId(), deuda.getNombre(), deuda.getDescripcion(),
                deuda.getAcreedorExterno(), deuda.getMontoTotal(), deuda.getSaldoPendiente(),
                deuda.getEstado(), deuda.getPermisoEdicion(), nombre(deuda.getCreador()),
                deuda.getCreador().getRut().equals(rutActual), participanteActual, miPendiente,
                participantesDTO, cuotas, deuda.getCreadoEn(),
                invitacionesPendientes(TipoRecursoColaborativo.DEUDA_GRUPAL, deuda.getId()));
    }

    private DeudaDirectaResponseDTO convertirDeuda(DeudaDirecta d, InvitacionColaborativaDTO invitacion,
                                                    String rutActual) {
        return new DeudaDirectaResponseDTO(d.getId(), d.getNombre(), d.getDescripcion(),
                d.getMontoOriginal(), d.getSaldoPendiente(), nombre(d.getDeudor()), nombre(d.getAcreedor()),
                d.getDeudor() == null ? null : d.getDeudor().getEmail(),
                d.getAcreedor() == null ? null : d.getAcreedor().getEmail(),
                d.getDeudor() != null && d.getDeudor().getRut().equals(rutActual),
                d.getAcreedor() != null && d.getAcreedor().getRut().equals(rutActual),
                d.getCreador().getRut().equals(rutActual),
                d.getEstado(), d.getPermisoEdicion(), d.getCreadoEn(), invitacion,
                invitacionesPendientes(TipoRecursoColaborativo.DEUDA_DIRECTA, d.getId()));
    }

    private List<InvitacionColaborativaDTO> invitacionesPendientes(
            TipoRecursoColaborativo tipo, Long recursoId) {
        return invitacionRepository.findByTipoRecursoAndRecursoIdAndEstado(
                        tipo, recursoId, EstadoInvitacionColaborativa.PENDIENTE)
                .stream()
                .filter(i -> i.getExpiraEn().after(new Date()))
                .map(i -> convertirInvitacion(i, null))
                .toList();
    }

    private static String nombre(Usuario usuario) {
        return usuario == null ? null : usuario.getNombre() + " " + usuario.getApellido();
    }

    private static Long idOperacion(ActividadColaborativa a) {
        return a.getOperacion() == null ? null : a.getOperacion().getId();
    }

    private static Long idInvitacion(ActividadColaborativa a) {
        return a.getInvitacion() == null ? null : a.getInvitacion().getId();
    }

    private static String nuevoToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256(String token) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no está disponible.", e);
        }
    }

    private static String normalizarEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static void validarEmailsInvitados(List<String> emails, String propio) {
        Set<String> unicos = new HashSet<>();
        String propioNormalizado = normalizarEmail(propio);
        for (String email : emails) {
            String normalizado = normalizarEmail(email);
            if (normalizado.equals(propioNormalizado) || !unicos.add(normalizado)) {
                throw datosInvalidos("Los correos invitados no pueden repetirse ni coincidir con el del creador.");
            }
        }
    }

    private static ErrorNegocio datosInvalidos(String detail) {
        return new ErrorNegocio(CodigoError.DATOS_INVALIDOS, detail);
    }

    private static ErrorNegocio conflicto(String detail) {
        return new ErrorNegocio(CodigoError.CONFLICTO_REGLA_NEGOCIO, detail);
    }

    private record CreadaInvitacion(InvitacionColaborativa invitacion, String codigo) {}
}
