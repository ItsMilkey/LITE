package com.example.saveup.controller;

import com.example.saveup.config.OpenApiConfig;
import com.example.saveup.dto.CuotaFijaInput;
import com.example.saveup.dto.DeudaCreacionDTO;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.introspect.BeanPropertyDefinition;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class OpenApiContractTest {

    private static final Path CONTRATO = Path.of("docs", "openapi.json");
    private static final String INSTRUCCION_REGENERAR =
            "El contrato docs/openapi.json no coincide con GET /v3/api-docs. "
                    + "Regénéralo con: .\\mvnw.cmd \"-Dopenapi.update=true\" test -Dtest=OpenApiContractTest";

    private static final List<String> METODOS = List.of("get", "post", "put", "patch", "delete", "head", "options");
    private static final List<String> ERRORES = List.of("400", "401", "403", "404", "409", "500");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("El contrato OpenAPI versionado coincide con la aplicación y cumple las reglas de T8c")
    void contratoOpenApiCoincide() throws Exception {
        MvcResult result = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode generado = objectMapper.readTree(
                result.getResponse().getContentAsString(StandardCharsets.UTF_8));

        validarContrato(generado);

        if (Boolean.getBoolean("openapi.update")) {
            Files.createDirectories(CONTRATO.getParent());
            Files.writeString(CONTRATO, objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(generado)
                    + System.lineSeparator(), StandardCharsets.UTF_8);
            return;
        }

        assertTrue(Files.exists(CONTRATO), INSTRUCCION_REGENERAR);
        JsonNode guardado = objectMapper.readTree(Files.readString(CONTRATO, StandardCharsets.UTF_8));
        assertEquals(guardado, generado, INSTRUCCION_REGENERAR);
    }

    @Test
    @DisplayName("El esquema ProblemaHttp cubre las propiedades del problem+json real")
    void esquemaProblemaHttpCubreRespuestaReal() throws Exception {
        MvcResult docs = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode contrato = objectMapper.readTree(
                docs.getResponse().getContentAsString(StandardCharsets.UTF_8));

        JsonNode propiedades = contrato.path("components").path("schemas")
                .path(OpenApiConfig.ESQUEMA_PROBLEMA).path("properties");
        assertTrue(propiedades.isObject() && !propiedades.isEmpty(),
                "El contrato debe declarar el esquema " + OpenApiConfig.ESQUEMA_PROBLEMA
                        + " con propiedades.");

        MvcResult error = mockMvc.perform(get("/api/v1/saldos/me"))
                .andExpect(status().isUnauthorized())
                .andReturn();
        JsonNode problemaReal = objectMapper.readTree(
                error.getResponse().getContentAsString(StandardCharsets.UTF_8));

        problemaReal.fieldNames().forEachRemaining(campo ->
                assertTrue(propiedades.has(campo),
                        "El campo \"" + campo + "\" del problem+json real no existe en el esquema "
                                + OpenApiConfig.ESQUEMA_PROBLEMA + "; actualiza ProblemaHttpDTO."));
    }

    @Test
    @DisplayName("El esquema OpenAPI de entrada de deuda refleja las propiedades y requeridos de los DTO reales")
    void esquemaDeudaCreacionCoincideConLosDto() throws Exception {
        MvcResult docs = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode esquemas = objectMapper.readTree(docs.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .path("components").path("schemas");

        validarEsquemaDto(esquemas.path("DeudaCreacionDTO"), DeudaCreacionDTO.class);
        validarEsquemaDto(esquemas.path("CuotaFijaInput"), CuotaFijaInput.class);
    }

    @Test
    @DisplayName("OpenAPI describe las formas de entrada de deuda, exclusividad y errores por campo")
    void documentacionDeudaDescribeFormasYErrores() throws Exception {
        MvcResult docs = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode contrato = objectMapper.readTree(docs.getResponse().getContentAsString(StandardCharsets.UTF_8));
        JsonNode schemas = contrato.path("components").path("schemas");

        validarDocumentacionDeuda(contrato.path("paths").path("/api/v1/deudas").path("post"), schemas, false);
        validarDocumentacionDeuda(
                contrato.path("paths").path("/api/v1/deudas/{deudaId}").path("put"), schemas, true);

        JsonNode propiedadesEntrada = schemas.path("DeudaCreacionDTO").path("properties");
        assertTrue(propiedadesEntrada.has("condiciones"));
        assertTrue(propiedadesEntrada.has("cuotaFija"));
        assertTrue(propiedadesEntrada.has("montoTotal"));
        assertTrue(propiedadesEntrada.has("cantidadCuotas"));
        assertTrue(schemas.path("ProblemaHttp").path("properties").path("errores").path("type")
                .asText().equals("array"), "VALIDACION_FALLIDA debe exponer errores[] por campo.");
    }

    private void validarDocumentacionDeuda(JsonNode operacion, JsonNode schemas, boolean edicion) {
        String descripcion = operacion.path("description").asText();
        for (String forma : List.of("exactamente una", "condiciones", "montoTotal + cantidadCuotas", "cuotaFija")) {
            assertTrue(descripcion.contains(forma), "Falta documentar " + forma + " en la operación de deuda.");
        }
        assertTrue(descripcion.contains("No combines estas formas"),
                "OpenAPI debe advertir que las formas alternativas son excluyentes.");
        assertTrue(descripcion.contains("400 VALIDACION_FALLIDA") && descripcion.contains("errores[]"),
                "OpenAPI debe documentar el código y la respuesta de validación con campos.");
        assertTrue(descripcion.contains("cuotaFija.valorCuota"),
                "OpenAPI debe identificar el campo señalado por un total derivado fuera de rango.");
        if (edicion) {
            assertTrue(descripcion.contains("409") && descripcion.contains("pagos"),
                    "OpenAPI debe conservar el conflicto de edición financiera cuando hay pagos.");
        }

        JsonNode errores = operacion.path("responses").path("400").path("content")
                .path("application/problem+json").path("schema");
        assertEquals("#/components/schemas/ProblemaHttp", errores.path("$ref").asText());
        assertTrue(schemas.path("ProblemaHttp").path("properties").has("errores"));
    }

    private void validarEsquemaDto(JsonNode esquema, Class<?> tipoDto) {
        assertTrue(esquema.isObject(), "OpenAPI debe declarar " + tipoDto.getSimpleName());
        BeanDescription descripcion = objectMapper.getSerializationConfig().introspect(
                objectMapper.constructType(tipoDto));
        Set<String> propiedadesDto = descripcion.findProperties().stream()
                .map(BeanPropertyDefinition::getName)
                .collect(Collectors.toSet());
        Set<String> propiedadesOpenApi = new HashSet<>();
        esquema.path("properties").fieldNames().forEachRemaining(propiedadesOpenApi::add);
        assertEquals(propiedadesDto, propiedadesOpenApi,
                "Las propiedades OpenAPI deben coincidir con " + tipoDto.getSimpleName());

        Set<String> requeridasDto = java.util.Arrays.stream(tipoDto.getDeclaredFields())
                .filter(campo -> {
                    Schema anotacion = campo.getAnnotation(Schema.class);
                    return anotacion != null && anotacion.requiredMode() == Schema.RequiredMode.REQUIRED;
                })
                .map(java.lang.reflect.Field::getName)
                .collect(Collectors.toSet());
        Set<String> requeridasPorValidacion = java.util.Arrays.stream(tipoDto.getDeclaredFields())
                .filter(campo -> campo.isAnnotationPresent(NotNull.class)
                        || campo.isAnnotationPresent(NotBlank.class))
                .map(java.lang.reflect.Field::getName)
                .collect(Collectors.toSet());
        Set<String> requeridasOpenApi = new HashSet<>();
        esquema.path("required").elements().forEachRemaining(campo -> requeridasOpenApi.add(campo.asText()));
        assertEquals(requeridasPorValidacion, requeridasDto,
                "@Schema required debe coincidir con Bean Validation en " + tipoDto.getSimpleName());
        assertEquals(requeridasDto, requeridasOpenApi,
                "Los campos requeridos OpenAPI deben derivarse de @Schema en " + tipoDto.getSimpleName());
    }

    private void validarContrato(JsonNode contrato) {
        JsonNode paths = contrato.path("paths");
        assertTrue(paths.isObject() && !paths.isEmpty(), "El contrato debe declarar rutas.");
        assertEquals("SaveUp Lite API", contrato.path("info").path("title").asText());
        assertEquals("1.0.0", contrato.path("info").path("version").asText());
        assertTrue(contrato.path("components").path("securitySchemes").has("bearerAuth"),
                "Debe existir el esquema bearerAuth.");

        Set<String> operationIds = new HashSet<>();
        Iterator<Map.Entry<String, JsonNode>> rutas = paths.fields();

        while (rutas.hasNext()) {
            Map.Entry<String, JsonNode> ruta = rutas.next();
            assertTrue(ruta.getKey().startsWith("/api/v1/"),
                    "Toda ruta pública debe empezar con /api/v1: " + ruta.getKey());

            for (String metodo : METODOS) {
                JsonNode operacion = ruta.getValue().path(metodo);
                if (operacion.isMissingNode()) {
                    continue;
                }

                String operationId = operacion.path("operationId").asText();
                assertFalse(operationId.isBlank(), "Falta operationId en " + metodo + " " + ruta.getKey());
                assertTrue(operationIds.add(operationId),
                        "operationId duplicado: " + operationId + " en " + metodo + " " + ruta.getKey());

                validarSeguridad(operacion, operationId, metodo, ruta.getKey());
                validarRespuesta2xx(operacion, metodo, ruta.getKey());
                validarErrores(operacion, metodo, ruta.getKey());
            }
        }

        assertFalse(operationIds.isEmpty(), "El contrato no contiene operaciones.");
    }

    private void validarSeguridad(JsonNode operacion, String operationId, String metodo, String ruta) {
        boolean publica = "registerUsuario".equals(operationId) || "loginUsuario".equals(operationId)
                // T9.1: el refresh token es la credencial de estos endpoints, no el bearer
                || "refrescarSesion".equals(operationId) || "cerrarSesion".equals(operationId)
                // T9.3: recuperación de contraseña, siempre sin sesión válida
                || "solicitarRecuperacionContrasena".equals(operationId)
                || "restablecerContrasena".equals(operationId)
                // T9.4: la política de versión se consulta al arrancar, sin sesión
                || "obtenerVersionApp".equals(operationId)
                // T9.6: lo invoca un cron externo; no usa bearerAuth sino X-Cron-Secret
                || "ejecutarRecordatorios".equals(operationId);
        JsonNode security = operacion.path("security");

        if (publica) {
            assertTrue(security.isMissingNode() || security.isEmpty(),
                    "La operación pública " + operationId + " no debe exigir bearerAuth.");
            return;
        }

        boolean bearer = false;
        if (security.isArray()) {
            for (JsonNode requisito : security) {
                bearer = bearer || requisito.has("bearerAuth");
            }
        }
        assertTrue(bearer, "La operación " + operationId + " (" + metodo + " " + ruta
                + ") debe exigir bearerAuth.");
    }

    private void validarRespuesta2xx(JsonNode operacion, String metodo, String ruta) {
        JsonNode respuestas = operacion.path("responses");
        boolean tiene2xx = false;

        Iterator<Map.Entry<String, JsonNode>> campos = respuestas.fields();
        while (campos.hasNext()) {
            Map.Entry<String, JsonNode> respuesta = campos.next();
            if (!respuesta.getKey().startsWith("2")) {
                continue;
            }
            tiene2xx = true;
            if ("204".equals(respuesta.getKey())) {
                continue;
            }

            JsonNode content = respuesta.getValue().path("content");
            assertFalse(content.isEmpty(), "La respuesta " + respuesta.getKey() + " de "
                    + metodo + " " + ruta + " debe declarar content.");
            content.fields().forEachRemaining(media -> {
                JsonNode schema = media.getValue().path("schema");
                assertFalse(schema.isMissingNode() || schema.isNull(),
                        "La respuesta 2xx de " + metodo + " " + ruta + " debe tener un esquema concreto.");

                boolean objetoVacio = "object".equals(schema.path("type").asText())
                        && !schema.has("$ref")
                        && schema.path("properties").isEmpty();
                assertFalse(objetoVacio,
                        "La respuesta 2xx de " + metodo + " " + ruta
                                + " no puede ser un 'object' vacío; usa un $ref o declara propiedades.");
            });
        }

        assertTrue(tiene2xx, "Falta una respuesta 2xx en " + metodo + " " + ruta);
    }

    private void validarErrores(JsonNode operacion, String metodo, String ruta) {
        JsonNode respuestas = operacion.path("responses");
        for (String codigo : ERRORES) {
            assertTrue(respuestas.has(codigo),
                    "Falta la respuesta " + codigo + " en " + metodo + " " + ruta);
            JsonNode problemJson = respuestas.path(codigo).path("content").path("application/problem+json");
            assertFalse(problemJson.isMissingNode(),
                    "La respuesta " + codigo + " de " + metodo + " " + ruta + " debe ser application/problem+json");
        }
    }
}
