package com.example.saveup.controller;

import com.example.saveup.dto.MetaCompartidaCreadaDTO;
import com.example.saveup.dto.MetaCompartidaResponseDTO;
import com.example.saveup.dto.OperacionColaborativaDTO;
import com.example.saveup.model.Usuario;
import com.example.saveup.repository.UsuarioRepository;
import com.example.saveup.security.JwtService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ColaboracionIntegracionTest {
    private static final String RUT_A = "12345678-5";
    private static final String RUT_B = "12345679-3";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JwtService jwtService;
    @Autowired private UsuarioRepository usuarioRepository;

    @Test
    void metaCompartidaConfirmaAportesYProrrateaGastoSinAlterarSaldoPersonal() throws Exception {
        crearUsuario(RUT_A, "ana@example.com", "Ana");
        crearUsuario(RUT_B, "bea@example.com", "Bea");
        String tokenA = token(RUT_A, "ana@example.com");
        String tokenB = token(RUT_B, "bea@example.com");

        MvcResult creada = mockMvc.perform(post("/api/v1/colaboraciones/metas")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nombre":"Viaje","montoObjetivo":100.00,"permisoEdicion":"TODOS",
                                 "emailsInvitados":["bea@example.com"]}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        MetaCompartidaCreadaDTO respuesta = objectMapper.readValue(
                creada.getResponse().getContentAsString(), MetaCompartidaCreadaDTO.class);
        Long metaId = respuesta.meta().getId();
        String codigo = respuesta.invitaciones().getFirst().codigo();

        mockMvc.perform(post("/api/v1/colaboraciones/invitaciones/aceptar")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("codigo", codigo))))
                .andExpect(status().isOk());

        aportar(tokenA, metaId, "60.00");
        aportar(tokenB, metaId, "40.00");
        assertEquals(0, new BigDecimal("-60.00").compareTo(saldo(tokenA)));
        assertEquals(0, new BigDecimal("-40.00").compareTo(saldo(tokenB)));

        MvcResult gasto = mockMvc.perform(post("/api/v1/colaboraciones/metas/" + metaId + "/gastos")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"monto":20.00,"descripcion":"Compra compartida"}
                                """))
                .andExpect(status().isOk()).andReturn();
        OperacionColaborativaDTO operacionGasto = objectMapper.readValue(
                gasto.getResponse().getContentAsString(), OperacionColaborativaDTO.class);
        assertEquals(2, operacionGasto.atribuciones().size());
        assertEquals(0, new BigDecimal("12.00").compareTo(operacionGasto.atribuciones().get(0).monto()));
        assertEquals(0, new BigDecimal("8.00").compareTo(operacionGasto.atribuciones().get(1).monto()));

        String metaJson = mockMvc.perform(get("/api/v1/colaboraciones/metas/me")
                                .header("Authorization", "Bearer " + tokenA))
                        .andExpect(status().isOk())
                        .andReturn().getResponse().getContentAsString();
        List<MetaCompartidaResponseDTO> metas = objectMapper.readValue(metaJson,
                objectMapper.getTypeFactory().constructCollectionType(List.class, MetaCompartidaResponseDTO.class));
        MetaCompartidaResponseDTO meta = metas.getFirst();
        assertEquals(metaId, meta.id());
        assertEquals(0, new BigDecimal("80.00").compareTo(meta.montoActual()));
        assertEquals(0, new BigDecimal("-60.00").compareTo(saldo(tokenA)));
        assertEquals(0, new BigDecimal("-40.00").compareTo(saldo(tokenB)));
    }

    @Test
    void pagoDirectoPropioMueveSaldoDeAmbasPartes() throws Exception {
        crearUsuario(RUT_A, "ana@example.com", "Ana");
        crearUsuario(RUT_B, "bea@example.com", "Bea");
        String tokenA = token(RUT_A, "ana@example.com");
        String tokenB = token(RUT_B, "bea@example.com");

        MvcResult creada = mockMvc.perform(post("/api/v1/colaboraciones/deudas-directas")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nombre":"Préstamo","monto":75.00,"direccion":"YO_DEBO",
                                 "emailContraparte":"bea@example.com","permisoEdicion":"TODOS"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        var deuda = objectMapper.readTree(creada.getResponse().getContentAsString());
        Long deudaId = deuda.get("id").asLong();
        String codigo = deuda.get("invitacion").get("codigo").asText();

        mockMvc.perform(post("/api/v1/colaboraciones/invitaciones/aceptar")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("codigo", codigo))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/colaboraciones/deudas-directas/" + deudaId + "/pagos")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"monto":25.00,"descripcion":"Abono"}
                                """))
                .andExpect(status().isOk());

        assertEquals(0, new BigDecimal("-25.00").compareTo(saldo(tokenA)));
        assertEquals(0, new BigDecimal("25.00").compareTo(saldo(tokenB)));
    }

    @Test
    void pagoRegistradoPorAcreedorNoMueveSaldoHastaConfirmacionDelDeudor() throws Exception {
        crearUsuario(RUT_A, "ana@example.com", "Ana");
        crearUsuario(RUT_B, "bea@example.com", "Bea");
        String tokenA = token(RUT_A, "ana@example.com");
        String tokenB = token(RUT_B, "bea@example.com");
        MvcResult creada = mockMvc.perform(post("/api/v1/colaboraciones/deudas-directas")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nombre":"Préstamo","monto":75.00,"direccion":"YO_DEBO",
                                 "emailContraparte":"bea@example.com","permisoEdicion":"TODOS"}
                                """))
                .andExpect(status().isCreated()).andReturn();
        var jsonDeuda = objectMapper.readTree(creada.getResponse().getContentAsString());
        String codigo = jsonDeuda.get("invitacion").get("codigo").asText();
        long deudaId = jsonDeuda.get("id").asLong();
        mockMvc.perform(post("/api/v1/colaboraciones/invitaciones/aceptar")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("codigo", codigo))))
                .andExpect(status().isOk());

        MvcResult pago = mockMvc.perform(post("/api/v1/colaboraciones/deudas-directas/" + deudaId + "/pagos")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"monto":25.00,"descripcion":"Pago informado","emailAtribucion":"ana@example.com"}
                                """))
                .andExpect(status().isOk()).andReturn();
        OperacionColaborativaDTO pendiente = objectMapper.readValue(
                pago.getResponse().getContentAsString(), OperacionColaborativaDTO.class);
        assertEquals("PENDIENTE", pendiente.estado().name());
        assertEquals(0, BigDecimal.ZERO.compareTo(saldo(tokenA)));
        assertEquals(0, BigDecimal.ZERO.compareTo(saldo(tokenB)));
        mockMvc.perform(get("/api/v1/colaboraciones/actividad/me")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].accionRequerida").value(true))
                .andExpect(jsonPath("$[0].operacion.estado").value("PENDIENTE"));

        mockMvc.perform(post("/api/v1/colaboraciones/operaciones/" + pendiente.id() + "/decision")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"aceptar":true}
                                """))
                .andExpect(status().isOk());
        assertEquals(0, new BigDecimal("-25.00").compareTo(saldo(tokenA)));
        assertEquals(0, new BigDecimal("25.00").compareTo(saldo(tokenB)));
    }

    private void aportar(String token, Long metaId, String monto) throws Exception {
        mockMvc.perform(post("/api/v1/colaboraciones/metas/" + metaId + "/aportes")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"monto\":" + monto + ",\"descripcion\":\"Aporte\"}"))
                .andExpect(status().isOk());
    }

    private BigDecimal saldo(String token) throws Exception {
        String body = mockMvc.perform(get("/api/v1/saldos/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("saldo").decimalValue();
    }

    private void crearUsuario(String rut, String email, String nombre) {
        Usuario usuario = new Usuario();
        usuario.setRut(rut);
        usuario.setNombre(nombre);
        usuario.setApellido("Test");
        usuario.setEmail(email);
        usuario.setContrasena("hash");
        usuarioRepository.save(usuario);
    }

    private String token(String rut, String email) {
        return jwtService.generarTokenConExpiracion(rut, email).token();
    }
}
