package com.example.saveup.controller;

import com.example.saveup.dto.OperacionColaborativaDTO;
import com.example.saveup.model.Usuario;
import com.example.saveup.repository.UsuarioRepository;
import com.example.saveup.security.JwtService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Fase 2: deuda compartida con un acreedor externo.
 *
 * Cubre alta con reparto, aceptación que fija responsabilidades, pagos con
 * parte propia inmediata y resto sujeto a confirmación, rechazo que no
 * revierte hechos, adelantos como deuda directa ligada, reparto pendiente,
 * salida con reasignación y cancelación previa a la activación.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ColaboracionGrupalIntegracionTest {
    private static final String RUT_A = "12345678-5";
    private static final String RUT_B = "12345679-3";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JwtService jwtService;
    @Autowired private UsuarioRepository usuarioRepository;

    @Test
    void creaDeudaGrupalConRepartoCuotasYAceptacionQueFijaResponsabilidades() throws Exception {
        String tokenA = preparar(RUT_A, "ana@example.com", "Ana");
        String tokenB = preparar(RUT_B, "bea@example.com", "Bea");

        // Suma de responsabilidades distinta al total: rechazado.
        mockMvc.perform(post("/api/v1/colaboraciones/deudas-grupales")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nombre":"Carro","acreedorExterno":"Financiera X","montoTotal":100.00,
                                 "permisoEdicion":"TODOS",
                                 "participantes":[{"email":"ana@example.com","monto":60.00},
                                                  {"email":"bea@example.com","monto":50.00}]}
                                """))
                .andExpect(status().isBadRequest());

        MvcResult creada = mockMvc.perform(post("/api/v1/colaboraciones/deudas-grupales")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nombre":"Carro","descripcion":"Crédito del auto",
                                 "acreedorExterno":"Financiera X","montoTotal":100.00,
                                 "permisoEdicion":"TODOS",
                                 "participantes":[{"email":"ana@example.com","monto":60.00},
                                                  {"email":"bea@example.com","monto":40.00}],
                                 "cuotas":[{"monto":50.00,"fechaVencimiento":"2026-12-05"},
                                           {"monto":50.00,"fechaVencimiento":"2027-01-05"}]}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode deudaJson = objectMapper.readTree(creada.getResponse().getContentAsString());
        long deudaId = deudaJson.get("deuda").get("id").asLong();
        assertEquals("PENDIENTE", deudaJson.get("deuda").get("estado").asText());
        assertEquals("Financiera X", deudaJson.get("deuda").get("acreedorExterno").asText());
        assertEquals(2, deudaJson.get("deuda").get("cuotas").size());
        String codigo = deudaJson.get("invitaciones").get(0).get("codigo").asText();
        assertEquals(0, new BigDecimal("40.00")
                .compareTo(dec(deudaJson.get("invitaciones").get(0).get("responsabilidadInvitada"))));

        // Registrar la obligación no mueve el efectivo de nadie.
        assertEquals(0, BigDecimal.ZERO.compareTo(saldo(tokenA)));
        assertEquals(0, BigDecimal.ZERO.compareTo(saldo(tokenB)));

        mockMvc.perform(post("/api/v1/colaboraciones/invitaciones/aceptar")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("codigo", codigo))))
                .andExpect(status().isOk());

        JsonNode snapshot = snapshotGrupal(tokenB);
        assertEquals("ACTIVA", snapshot.get("estado").asText());
        assertEquals(2, snapshot.get("participantes").size());
        assertEquals(0, new BigDecimal("40.00")
                .compareTo(dec(participante(snapshot, "bea@example.com").get("responsabilidadPendiente"))));
        assertEquals(0, BigDecimal.ZERO.compareTo(saldo(tokenA)));
        assertEquals(0, BigDecimal.ZERO.compareTo(saldo(tokenB)));

        // Historial y detalle accesibles para el participante.
        mockMvc.perform(get("/api/v1/colaboraciones/deudas-grupales/" + deudaId + "/historial")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk());
    }

    @Test
    void pagoGrupalAplicaPartePropiaYConfirmacionDeLosDemas() throws Exception {
        String tokenA = preparar(RUT_A, "ana@example.com", "Ana");
        String tokenB = preparar(RUT_B, "bea@example.com", "Bea");
        long deudaId = deudaActiva(tokenA, tokenB);

        // Imputación que supera la responsabilidad pendiente: rechazada.
        mockMvc.perform(post("/api/v1/colaboraciones/deudas-grupales/" + deudaId + "/pagos")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"monto":50.00,"descripcion":"Cuota 1",
                                 "imputaciones":[{"email":"ana@example.com","monto":10.00},
                                                 {"email":"bea@example.com","monto":40.01}]}
                                """))
                .andExpect(status().isBadRequest());

        MvcResult pago = mockMvc.perform(post("/api/v1/colaboraciones/deudas-grupales/" + deudaId + "/pagos")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"monto":50.00,"descripcion":"Cuota 1",
                                 "imputaciones":[{"email":"ana@example.com","monto":30.00},
                                                 {"email":"bea@example.com","monto":20.00}]}
                                """))
                .andExpect(status().isOk()).andReturn();
        OperacionColaborativaDTO operacion = objectMapper.readValue(
                pago.getResponse().getContentAsString(), OperacionColaborativaDTO.class);
        assertEquals("PENDIENTE", operacion.estado().name());
        assertEquals(2, operacion.imputacionesPago().size());

        // El pago es un hecho: salió del bolsillo de Ana y el acreedor lo recibió.
        assertEquals(0, new BigDecimal("-50.00").compareTo(saldo(tokenA)));
        assertEquals(0, BigDecimal.ZERO.compareTo(saldo(tokenB)));
        JsonNode snapshotA = snapshotGrupal(tokenA);
        assertEquals(0, new BigDecimal("50.00").compareTo(dec(snapshotA.get("saldoPendiente"))));
        // Parte propia inmediata; la de Bea espera su confirmación.
        assertEquals(0, new BigDecimal("30.00")
                .compareTo(dec(participante(snapshotA, "ana@example.com").get("responsabilidadPendiente"))));
        assertEquals(0, new BigDecimal("40.00")
                .compareTo(dec(participante(snapshotA, "bea@example.com").get("responsabilidadPendiente"))));

        mockMvc.perform(post("/api/v1/colaboraciones/operaciones/" + operacion.id() + "/decision")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"aceptar\":true}"))
                .andExpect(status().isOk());

        JsonNode snapshotB = snapshotGrupal(tokenB);
        assertEquals(0, new BigDecimal("20.00")
                .compareTo(dec(participante(snapshotB, "bea@example.com").get("responsabilidadPendiente"))));

        // Mientras un pago imputa a otra persona no se registra otra operación.
        MvcResult pendiente = mockMvc.perform(post("/api/v1/colaboraciones/deudas-grupales/" + deudaId + "/pagos")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"monto":15.00,"descripcion":"Cuota 2",
                                 "imputaciones":[{"email":"ana@example.com","monto":10.00},
                                                 {"email":"bea@example.com","monto":5.00}]}
                                """))
                .andExpect(status().isOk()).andReturn();
        mockMvc.perform(post("/api/v1/colaboraciones/deudas-grupales/" + deudaId + "/pagos")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"monto":5.00,"descripcion":"Otro",
                                 "imputaciones":[{"email":"ana@example.com","monto":5.00}]}
                                """))
                .andExpect(status().isConflict());
        // Bea rechaza la imputación pendiente y la deuda queda libre de nuevo.
        OperacionColaborativaDTO operacionPendiente = objectMapper.readValue(
                pendiente.getResponse().getContentAsString(), OperacionColaborativaDTO.class);
        assertEquals("PENDIENTE", operacionPendiente.estado().name());
        mockMvc.perform(post("/api/v1/colaboraciones/operaciones/" + operacionPendiente.id() + "/decision")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"aceptar\":false}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/colaboraciones/deudas-grupales/" + deudaId + "/pagos")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"monto":5.00,"descripcion":"Otro",
                                 "imputaciones":[{"email":"ana@example.com","monto":5.00}]}
                                """))
                .andExpect(status().isOk());
    }

    @Test
    void rechazoDeImputacionConservaLosHechosDelPagador() throws Exception {
        String tokenA = preparar(RUT_A, "ana@example.com", "Ana");
        String tokenB = preparar(RUT_B, "bea@example.com", "Bea");
        long deudaId = deudaActiva(tokenA, tokenB);

        MvcResult pago = mockMvc.perform(post("/api/v1/colaboraciones/deudas-grupales/" + deudaId + "/pagos")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"monto":50.00,"descripcion":"Cuota 1",
                                 "imputaciones":[{"email":"ana@example.com","monto":30.00},
                                                 {"email":"bea@example.com","monto":20.00}]}
                                """))
                .andExpect(status().isOk()).andReturn();
        OperacionColaborativaDTO operacion = objectMapper.readValue(
                pago.getResponse().getContentAsString(), OperacionColaborativaDTO.class);

        mockMvc.perform(post("/api/v1/colaboraciones/operaciones/" + operacion.id() + "/decision")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"aceptar\":false}"))
                .andExpect(status().isOk());

        // El acreedor recibió el pago y la parte propia de Ana sigue aplicada.
        assertEquals(0, new BigDecimal("-50.00").compareTo(saldo(tokenA)));
        JsonNode snapshot = snapshotGrupal(tokenA);
        assertEquals(0, new BigDecimal("50.00").compareTo(dec(snapshot.get("saldoPendiente"))));
        assertEquals(0, new BigDecimal("30.00")
                .compareTo(dec(participante(snapshot, "ana@example.com").get("responsabilidadPendiente"))));
        // Bea no aceptó la imputación: su responsabilidad no cambia.
        assertEquals(0, new BigDecimal("40.00")
                .compareTo(dec(participante(snapshot, "bea@example.com").get("responsabilidadPendiente"))));
    }

    @Test
    void adelantoGeneraDeudaDirectaLigadaQueLaContraparteAcepta() throws Exception {
        String tokenA = preparar(RUT_A, "ana@example.com", "Ana");
        String tokenB = preparar(RUT_B, "bea@example.com", "Bea");
        long deudaId = deudaActiva(tokenA, tokenB);

        MvcResult pago = mockMvc.perform(post("/api/v1/colaboraciones/deudas-grupales/" + deudaId + "/pagos")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"monto":50.00,"descripcion":"Cuota 1",
                                 "imputaciones":[{"email":"ana@example.com","monto":30.00},
                                                 {"email":"bea@example.com","monto":20.00}]}
                                """))
                .andExpect(status().isOk()).andReturn();
        OperacionColaborativaDTO operacion = objectMapper.readValue(
                pago.getResponse().getContentAsString(), OperacionColaborativaDTO.class);
        mockMvc.perform(post("/api/v1/colaboraciones/operaciones/" + operacion.id() + "/decision")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"aceptar\":true}"))
                .andExpect(status().isOk());

        // El adelanto solo lo propone quien desembolsó y con el pago confirmado.
        mockMvc.perform(post("/api/v1/colaboraciones/deudas-grupales/" + deudaId
                        + "/operaciones/" + operacion.id() + "/adelantos")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"bea@example.com\"}"))
                .andExpect(status().isForbidden());

        MvcResult adelanto = mockMvc.perform(post("/api/v1/colaboraciones/deudas-grupales/" + deudaId
                        + "/operaciones/" + operacion.id() + "/adelantos")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"bea@example.com\"}"))
                .andExpect(status().isCreated()).andReturn();
        JsonNode adelantoJson = objectMapper.readTree(adelanto.getResponse().getContentAsString());
        assertEquals(0, new BigDecimal("20.00").compareTo(dec(adelantoJson.get("montoOriginal"))));
        assertEquals("PENDIENTE", adelantoJson.get("estado").asText());
        String codigo = adelantoJson.get("invitacion").get("codigo").asText();

        // Duplicar el adelanto del mismo pago y persona: conflicto.
        mockMvc.perform(post("/api/v1/colaboraciones/deudas-grupales/" + deudaId
                        + "/operaciones/" + operacion.id() + "/adelantos")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"bea@example.com\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/v1/colaboraciones/invitaciones/aceptar")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("codigo", codigo))))
                .andExpect(status().isOk());

        String deudasA = mockMvc.perform(get("/api/v1/colaboraciones/deudas-directas/me")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode lista = objectMapper.readTree(deudasA);
        boolean existe = false;
        for (JsonNode deuda : lista) {
            if (deuda.get("acreedorNombre") != null && deuda.get("acreedorNombre").asText().contains("Ana")) {
                existe = true;
            }
        }
        assertTrue(existe, "La deuda directa por adelanto debe listar a Ana como acreedora.");
    }

    @Test
    void repartoPendienteRequiereTodosYSalidaReasignaConConfirmacion() throws Exception {
        String tokenA = preparar(RUT_A, "ana@example.com", "Ana");
        String tokenB = preparar(RUT_B, "bea@example.com", "Bea");
        long deudaId = deudaActiva(tokenA, tokenB);

        // El reparto debe sumar el total pendiente.
        mockMvc.perform(put("/api/v1/colaboraciones/deudas-grupales/" + deudaId + "/repartos")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"responsabilidades":[{"email":"ana@example.com","monto":70.00},
                                                      {"email":"bea@example.com","monto":40.00}]}
                                """))
                .andExpect(status().isBadRequest());

        MvcResult reparto = mockMvc.perform(put("/api/v1/colaboraciones/deudas-grupales/" + deudaId + "/repartos")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"responsabilidades":[{"email":"ana@example.com","monto":70.00},
                                                      {"email":"bea@example.com","monto":30.00}]}
                                """))
                .andExpect(status().isOk()).andReturn();
        OperacionColaborativaDTO operacion = objectMapper.readValue(
                reparto.getResponse().getContentAsString(), OperacionColaborativaDTO.class);
        assertEquals("PENDIENTE", operacion.estado().name());

        mockMvc.perform(post("/api/v1/colaboraciones/operaciones/" + operacion.id() + "/decision")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"aceptar\":true}"))
                .andExpect(status().isOk());

        JsonNode snapshot = snapshotGrupal(tokenB);
        assertEquals(0, new BigDecimal("30.00")
                .compareTo(dec(participante(snapshot, "bea@example.com").get("responsabilidadPendiente"))));
        assertEquals(0, new BigDecimal("40.00")
                .compareTo(dec(participante(snapshot, "bea@example.com").get("responsabilidadOriginal"))));

        // Salida de Bea reasignando su pendiente a Ana; Ana confirma.
        MvcResult salida = mockMvc.perform(post("/api/v1/colaboraciones/deudas-grupales/" + deudaId + "/salir")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reasignaciones":[{"email":"ana@example.com","monto":30.00}]}
                                """))
                .andExpect(status().isOk()).andReturn();
        OperacionColaborativaDTO salidaOp = objectMapper.readValue(
                salida.getResponse().getContentAsString(), OperacionColaborativaDTO.class);
        mockMvc.perform(post("/api/v1/colaboraciones/operaciones/" + salidaOp.id() + "/decision")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"aceptar\":true}"))
                .andExpect(status().isOk());

        JsonNode finalA = snapshotGrupal(tokenA);
        assertEquals(0, new BigDecimal("100.00")
                .compareTo(dec(participante(finalA, "ana@example.com").get("responsabilidadPendiente"))));
        assertEquals("SALIO", participante(finalA, "bea@example.com").get("estado").asText());

        // El historial sigue accesible para quien salió.
        mockMvc.perform(get("/api/v1/colaboraciones/deudas-grupales/" + deudaId + "/historial")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk());
    }

    @Test
    void cancelarSoloAntesDeLaPrimeraAceptacionYPagoTotalSaldaLaDeuda() throws Exception {
        String tokenA = preparar(RUT_A, "ana@example.com", "Ana");
        String tokenB = preparar(RUT_B, "bea@example.com", "Bea");
        long deudaId = deudaActiva(tokenA, tokenB);

        // Con participantes activos ya no se puede cancelar.
        mockMvc.perform(patch("/api/v1/colaboraciones/deudas-grupales/" + deudaId + "/cancelar")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isConflict());

        // Pago final que cubre lo pendiente con el acreedor: deuda saldada.
        mockMvc.perform(post("/api/v1/colaboraciones/deudas-grupales/" + deudaId + "/pagos")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"monto":100.00,"descripcion":"Pago final",
                                 "imputaciones":[{"email":"ana@example.com","monto":60.00},
                                                 {"email":"bea@example.com","monto":40.00}]}
                                """))
                .andExpect(status().isOk());
        JsonNode snapshot = snapshotGrupal(tokenA);
        assertEquals("SALDADA", snapshot.get("estado").asText());
        assertEquals(0, BigDecimal.ZERO.compareTo(dec(snapshot.get("saldoPendiente"))));
        assertEquals(0, new BigDecimal("-100.00").compareTo(saldo(tokenA)));
    }

    private long deudaActiva(String tokenA, String tokenB) throws Exception {
        MvcResult creada = mockMvc.perform(post("/api/v1/colaboraciones/deudas-grupales")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nombre":"Carro","acreedorExterno":"Financiera X","montoTotal":100.00,
                                 "permisoEdicion":"TODOS",
                                 "participantes":[{"email":"ana@example.com","monto":60.00},
                                                  {"email":"bea@example.com","monto":40.00}]}
                                """))
                .andExpect(status().isCreated()).andReturn();
        JsonNode deudaJson = objectMapper.readTree(creada.getResponse().getContentAsString());
        long deudaId = deudaJson.get("deuda").get("id").asLong();
        String codigo = deudaJson.get("invitaciones").get(0).get("codigo").asText();
        mockMvc.perform(post("/api/v1/colaboraciones/invitaciones/aceptar")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("codigo", codigo))))
                .andExpect(status().isOk());
        return deudaId;
    }

    private JsonNode snapshotGrupal(String token) throws Exception {
        String body = mockMvc.perform(get("/api/v1/colaboraciones/deudas-grupales/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode lista = objectMapper.readTree(body);
        assertTrue(lista.size() > 0, "Se esperaba al menos una deuda compartida.");
        return lista.get(0);
    }

    private JsonNode participante(JsonNode deuda, String email) {
        for (JsonNode participante : deuda.get("participantes")) {
            if (email.equals(participante.get("email").asText())) return participante;
        }
        throw new AssertionError("Participante no encontrado: " + email);
    }

    private static BigDecimal dec(JsonNode nodo) {
        return nodo.decimalValue();
    }

    private BigDecimal saldo(String token) throws Exception {
        String body = mockMvc.perform(get("/api/v1/saldos/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("saldo").decimalValue();
    }

    private String preparar(String rut, String email, String nombre) {
        Usuario usuario = new Usuario();
        usuario.setRut(rut);
        usuario.setNombre(nombre);
        usuario.setApellido("Test");
        usuario.setEmail(email);
        usuario.setContrasena("hash");
        usuarioRepository.save(usuario);
        return jwtService.generarTokenConExpiracion(rut, email).token();
    }
}
