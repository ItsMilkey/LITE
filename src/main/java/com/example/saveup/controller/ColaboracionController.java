package com.example.saveup.controller;

import com.example.saveup.dto.*;
import com.example.saveup.service.ColaboracionService;
import com.example.saveup.service.OperacionColaborativaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/colaboraciones")
@Tag(name = "Colaboraciones", description = "Metas compartidas, deudas directas, invitaciones y actividad.")
@SecurityRequirement(name = "bearerAuth")
public class ColaboracionController {
    private final ColaboracionService service;
    private final OperacionColaborativaService operaciones;

    public ColaboracionController(ColaboracionService service, OperacionColaborativaService operaciones) {
        this.service = service;
        this.operaciones = operaciones;
    }

    @PostMapping("/metas")
    @Operation(summary = "Crea una meta compartida e invita participantes",
            description = "Cada invitación queda ligada al correo indicado, vence a los 7 días y devuelve un código de un solo uso.",
            operationId = "crearMetaCompartida")
    public ResponseEntity<MetaCompartidaCreadaDTO> crearMeta(@Valid @RequestBody CrearMetaCompartidaDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.crearMetaCompartida(dto));
    }

    @GetMapping("/metas/me")
    @Operation(summary = "Lista las metas compartidas del usuario", operationId = "listarMetasCompartidas")
    public List<MetaCompartidaResponseDTO> metas() {
        return service.metasCompartidas();
    }

    @PostMapping("/deudas-directas")
    @Operation(summary = "Registra una deuda directa e invita a la contraparte",
            description = "La deuda queda pendiente hasta que la contraparte acepta los términos.",
            operationId = "crearDeudaDirecta")
    public ResponseEntity<DeudaDirectaResponseDTO> crearDeuda(
            @Valid @RequestBody CrearDeudaDirectaDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.crearDeudaDirecta(dto));
    }

    @GetMapping("/deudas-directas/me")
    @Operation(summary = "Lista las deudas directas del usuario", operationId = "listarDeudasDirectas")
    public List<DeudaDirectaResponseDTO> deudas() {
        return service.deudasDirectas();
    }

    @PostMapping("/deudas-grupales")
    @Operation(summary = "Registra una deuda compartida con un acreedor externo e invita participantes",
            description = "La suma de responsabilidades debe coincidir con el total; cada invitación "
                    + "muestra el total y la responsabilidad ofrecida. Registrar la deuda no modifica "
                    + "el efectivo de nadie.",
            operationId = "crearDeudaGrupal")
    public ResponseEntity<DeudaGrupalCreadaDTO> crearDeudaGrupal(
            @Valid @RequestBody CrearDeudaGrupalDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.crearDeudaGrupal(dto));
    }

    @GetMapping("/deudas-grupales/me")
    @Operation(summary = "Lista las deudas compartidas del usuario",
            operationId = "listarDeudasGrupales")
    public List<DeudaGrupalResponseDTO> deudasGrupales() {
        return service.deudasGrupales();
    }

    @PatchMapping("/deudas-grupales/{deudaId}/cancelar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Cancela una deuda compartida que todavía no activó nadie",
            operationId = "cancelarDeudaGrupal")
    public ResponseEntity<Void> cancelarDeudaGrupal(@PathVariable Long deudaId) {
        service.cancelarDeudaGrupal(deudaId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/deudas-grupales/{deudaId}/pagos")
    @Operation(summary = "Registra un pago real al acreedor externo con imputación",
            description = "Lo imputado a quien paga se aplica de inmediato; lo imputado a otras "
                    + "personas queda pendiente hasta su confirmación.",
            operationId = "registrarPagoDeudaGrupal")
    public OperacionColaborativaDTO pagarGrupal(@PathVariable Long deudaId,
                                                @Valid @RequestBody RegistrarPagoGrupalDTO dto) {
        return operaciones.registrarPagoGrupal(deudaId, dto);
    }

    @PutMapping("/deudas-grupales/{deudaId}/repartos")
    @Operation(summary = "Propone un nuevo reparto de responsabilidades pendientes",
            operationId = "proponerCambioReparto")
    public OperacionColaborativaDTO proponerCambioReparto(@PathVariable Long deudaId,
            @Valid @RequestBody ProponerCambioRepartoDTO dto) {
        return operaciones.proponerCambioReparto(deudaId, dto);
    }

    @PostMapping("/deudas-grupales/{deudaId}/salir")
    @Operation(summary = "Sale de una deuda compartida reasignando la responsabilidad pendiente",
            operationId = "salirDeudaGrupal")
    public OperacionColaborativaDTO salirDeudaGrupal(@PathVariable Long deudaId,
            @Valid @RequestBody SalirDeudaGrupalDTO dto) {
        return operaciones.salirDeudaGrupal(deudaId, dto);
    }

    @PostMapping("/deudas-grupales/{deudaId}/operaciones/{operacionId}/adelantos")
    @Operation(summary = "Propone una deuda directa por el adelanto de un pago",
            description = "Disponible para quien desembolsó más de lo que se le imputó en un pago "
                    + "confirmado; la otra persona acepta los términos como en cualquier deuda directa.",
            operationId = "registrarAdelantoDeudaGrupal")
    public ResponseEntity<DeudaDirectaResponseDTO> registrarAdelanto(@PathVariable Long deudaId,
            @PathVariable Long operacionId, @Valid @RequestBody RegistrarAdelantoDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.registrarAdelanto(deudaId, operacionId, dto));
    }

    @GetMapping("/deudas-grupales/{deudaId}/historial")
    @Operation(summary = "Lista el historial de una deuda compartida",
            operationId = "historialDeudaGrupal")
    public List<OperacionColaborativaDTO> historialDeudaGrupal(@PathVariable Long deudaId) {
        return operaciones.historial(
                com.example.saveup.model.enums.TipoRecursoColaborativo.DEUDA_GRUPAL, deudaId);
    }

    @GetMapping("/invitaciones/me")
    @Operation(summary = "Lista invitaciones pendientes del usuario", operationId = "listarInvitacionesColaborativas")
    public List<InvitacionColaborativaDTO> invitaciones() {
        return service.invitacionesPendientes();
    }

    @PostMapping("/invitaciones/aceptar")
    @Operation(summary = "Acepta una invitación con código", operationId = "aceptarInvitacionColaborativa")
    public AceptarInvitacionResponseDTO aceptar(@Valid @RequestBody AceptarInvitacionDTO dto) {
        return service.aceptarInvitacion(dto);
    }

    @PostMapping("/invitaciones/{invitacionId}/aceptar")
    @Operation(summary = "Acepta una invitación pendiente de la cuenta autenticada",
            operationId = "aceptarInvitacionColaborativaPorId")
    public AceptarInvitacionResponseDTO aceptarPorId(@PathVariable Long invitacionId) {
        return service.aceptarInvitacion(invitacionId);
    }

    @PostMapping("/invitaciones/rechazar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Rechaza una invitación colaborativa", operationId = "rechazarInvitacionColaborativa")
    public ResponseEntity<Void> rechazar(@Valid @RequestBody AceptarInvitacionDTO dto) {
        service.rechazarInvitacion(dto);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/invitaciones/{invitacionId}/rechazar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Rechaza una invitación pendiente de la cuenta autenticada",
            operationId = "rechazarInvitacionColaborativaPorId")
    public ResponseEntity<Void> rechazarPorId(@PathVariable Long invitacionId) {
        service.rechazarInvitacion(invitacionId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/invitaciones/{invitacionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Revoca una invitación pendiente", operationId = "revocarInvitacionColaborativa")
    public ResponseEntity<Void> revocar(@PathVariable Long invitacionId) {
        service.revocarInvitacion(invitacionId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/actividad/me")
    @Operation(summary = "Lista la bandeja de actividad colaborativa", operationId = "listarActividadColaborativa")
    public List<ActividadColaborativaDTO> actividad() {
        return service.actividad();
    }

    @PatchMapping("/actividad/{actividadId}/leida")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Marca una actividad como leída", operationId = "marcarActividadColaborativaLeida")
    public ResponseEntity<Void> marcarLeida(@PathVariable Long actividadId) {
        service.marcarActividadLeida(actividadId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/metas/{metaId}/aportes")
    @Operation(summary = "Registra un aporte a una meta compartida", operationId = "registrarAporteMetaCompartida")
    public OperacionColaborativaDTO aportar(@PathVariable Long metaId,
                                             @Valid @RequestBody RegistrarOperacionColaborativaDTO dto) {
        return operaciones.aportar(metaId, dto);
    }

    @PostMapping("/metas/{metaId}/gastos")
    @Operation(summary = "Registra un gasto real de una meta compartida", operationId = "registrarGastoMetaCompartida")
    public OperacionColaborativaDTO gastar(@PathVariable Long metaId,
                                            @Valid @RequestBody RegistrarOperacionColaborativaDTO dto) {
        return operaciones.gastar(metaId, dto);
    }

    @PostMapping("/metas/{metaId}/retiros")
    @Operation(summary = "Registra un retiro real de una meta compartida", operationId = "registrarRetiroMetaCompartida")
    public OperacionColaborativaDTO retirar(@PathVariable Long metaId,
                                             @Valid @RequestBody RegistrarOperacionColaborativaDTO dto) {
        return operaciones.retirar(metaId, dto);
    }

    @PostMapping("/deudas-directas/{deudaId}/pagos")
    @Operation(summary = "Registra un pago real de una deuda directa", operationId = "registrarPagoDeudaDirecta")
    public OperacionColaborativaDTO pagar(@PathVariable Long deudaId,
                                           @Valid @RequestBody RegistrarOperacionColaborativaDTO dto) {
        return operaciones.pagarDeuda(deudaId, dto);
    }

    @PostMapping("/deudas-directas/{deudaId}/condonaciones")
    @Operation(summary = "Propone condonar parte o todo el saldo", operationId = "proponerCondonacionDeudaDirecta")
    public OperacionColaborativaDTO condonar(@PathVariable Long deudaId,
                                              @Valid @RequestBody RegistrarOperacionColaborativaDTO dto) {
        return operaciones.condonar(deudaId, dto);
    }

    @PutMapping("/metas/{metaId}/cambios")
    @Operation(summary = "Propone cambios a objetivo o fecha de una meta compartida",
            operationId = "proponerCambioMetaCompartida")
    public OperacionColaborativaDTO proponerCambioMeta(@PathVariable Long metaId,
                                                        @Valid @RequestBody ProponerCambioMetaDTO dto) {
        return operaciones.proponerCambioMeta(metaId, dto);
    }

    @PatchMapping("/metas/{metaId}/cancelar")
    @Operation(summary = "Propone cancelar una meta compartida sin saldo restante",
            operationId = "cancelarMetaCompartida")
    public OperacionColaborativaDTO cancelarMeta(@PathVariable Long metaId) {
        return operaciones.cancelarMeta(metaId);
    }

    @PostMapping("/metas/{metaId}/salir")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Registra la salida de un participante sin saldo atribuible",
            operationId = "salirMetaCompartida")
    public ResponseEntity<Void> salirMeta(@PathVariable Long metaId) {
        operaciones.salirMeta(metaId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/deudas-directas/{deudaId}/cambios")
    @Operation(summary = "Propone un cambio del saldo pendiente de una deuda directa",
            operationId = "proponerCambioDeudaDirecta")
    public OperacionColaborativaDTO proponerCambioDeuda(@PathVariable Long deudaId,
            @Valid @RequestBody ProponerCambioDeudaDirectaDTO dto) {
        return operaciones.proponerCambioDeuda(deudaId, dto);
    }

    @PostMapping("/operaciones/{operacionId}/decision")
    @Operation(summary = "Acepta o rechaza una operación pendiente", operationId = "decidirOperacionColaborativa")
    public OperacionColaborativaDTO decidir(@PathVariable Long operacionId,
                                              @Valid @RequestBody DecisionOperacionColaborativaDTO dto) {
        return operaciones.decidir(operacionId, dto);
    }

    @GetMapping("/metas/{metaId}/historial")
    @Operation(summary = "Lista el historial de una meta compartida", operationId = "historialMetaCompartida")
    public List<OperacionColaborativaDTO> historialMeta(@PathVariable Long metaId) {
        return operaciones.historial(com.example.saveup.model.enums.TipoRecursoColaborativo.META, metaId);
    }

    @GetMapping("/deudas-directas/{deudaId}/historial")
    @Operation(summary = "Lista el historial de una deuda directa", operationId = "historialDeudaDirecta")
    public List<OperacionColaborativaDTO> historialDeuda(@PathVariable Long deudaId) {
        return operaciones.historial(
                com.example.saveup.model.enums.TipoRecursoColaborativo.DEUDA_DIRECTA, deudaId);
    }
}
