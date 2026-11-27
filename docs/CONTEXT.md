# SaveUp Lite — mapa del dominio
Mapa vivo del backend; se actualiza al terminar cada tarea. La documentación completa histórica (T0–T5) vive en `docs/DOCUMENTACION_COMPLETA_SAVEUP_LITE.txt`, que **no cubre T8c–T10d** y no debe usarse como fuente vigente. Fuentes actuales: este archivo, `docs/openapi.json`, `docs/CLIENTE_FLUTTER.md` y `docs/PLAN_FORMULAS.md`.

## Entidades
- USUARIO(rut PK, nombre, apellido, email, contrasena, fechaRegistro)
- AUTH_REFRESH_TOKEN(id, usuario, tokenHash SHA-256, fechaExpiracion, fechaRevocacion?, fechaUso?) — sesión móvil (T9.1):
  refresh rotativo de 90 días; el secreto nunca se persiste. FKs hacia USUARIO con ON DELETE CASCADE (V10).
- TOKEN_VERIFICACION(id, usuario, tipo RESET_PASSWORD, tokenHash SHA-256, fechaExpiracion, usado, fechaCreacion) —
  token de un solo uso, vale 1 hora (T9.3): pedir uno nuevo invalida los anteriores; solo se persiste el hash.
  FK a USUARIO con ON DELETE CASCADE (V11).
- No hay tabla para T9.4: la política de versiones (min/latest por plataforma, URL de tienda, versiones legales)
  vive en application.properties y se resuelve en memoria (SemVerUtils + VersionAppService).
- No hay tabla para T9.5: el contador de fuerza bruta vive en una caché Caffeine en memoria
  (LoginRateLimiterService, clave email.toLowerCase()+":"+IP); se pierde al reiniciar sin riesgo de seguridad.
- CATEGORIA(id, codigo UNIQUE, nombre, iconId, colorHex, tipoPresupuesto: NECESIDAD|DESEO|AHORRO|OTROS) —
  catálogo predefinido de 18 filas (T10a). `codigo` es la clave estable (p. ej. `ALIMENTACION_BASE`, `DEUDAS`, `AHORRO`);
  el código busca por `codigo`, nunca por nombre. Las 8 filas nuevas y los renombres viven en V13.
- MOVIMIENTO(id, monto, descripcion, fecha [updatable=false], tipoMovimiento, usuario, categoria?, deuda?, metaAhorro?, movimientoOrigen?, partida?)
  Signo: + INGRESO_GENERAL y RETIRO_META; − GASTO_GENERAL, PAGO_DEUDA y ABONO_META. Saldo = SUM(monto).
  El signo NO lo decide el cliente: lo impone el tipo vía SignoMovimiento (ver reglas vigentes).
  `partida?` (T10c) es el vínculo opcional con PARTIDA_PLAN; al borrar la partida queda NULL (ON DELETE SET NULL).
- PLAN_MENSUAL(id, usuario, mes [día 1, UNIQUE(usuario, mes)], ingresoReferencia?, creadoEn, actualizadoEn) — T10c.
  Un plan existe desde el primer cambio (ingreso, partida o copia); su ausencia se representa con `existe:false`.
- PARTIDA_PLAN(id, plan, categoria, nombre, nombreNormalizado, montoPlanificado ≥ 0, orden, actualizadoEn, grupo?, deuda?) — T10c/T10d.
  UNIQUE(plan, nombreNormalizado), máximo 100 partidas por plan; SUELDO y AHORRO no se admiten como categoría.
  `grupo?` (T10d) usa ON DELETE SET NULL; `deuda?` usa ON DELETE SET NULL y el índice único parcial
  `uq_partida_plan_deuda` (plan_id, deuda_id) WHERE deuda_id IS NOT NULL: una partida por deuda y mes.
- GRUPO_PLAN(id, usuario FK CASCADE, nombre 1–60, nombreNormalizado 1–60, orden ≥ 0) — T10d (sesión 2).
  UNIQUE(usuario, nombreNormalizado), máximo 20 grupos por usuario, índices y RLS. Solo ordena y resume: no cambia dinero.
- PREFERENCIA_CATEGORIA_USUARIO(id, usuario FK CASCADE, categoria, tipoPresupuesto) — T10d (sesión 1).
  UNIQUE(usuario, categoria), `chk_pref_tipo` solo NECESIDAD/DESEO, índices y RLS. Define el **tipo efectivo**:
  preferencia del usuario si existe; si no, el tipo por defecto del catálogo.
- META_AHORRO(id, nombre, montoObjetivo?, montoActual, fechaLimite?, usuario, esCompartida?,
  permisoEdicionCompartida?, estadoCompartida?) — la meta 'Ahorros' por defecto sigue siendo individual y protegida.
- PARTICIPANTE_META(id, meta, usuario, estado PENDIENTE|ACTIVO|SALIO, permisoEdicion SOLO_CREADOR|TODOS).
- DEUDA_DIRECTA(id, nombre, descripcion?, montoOriginal, saldoPendiente, deudor?, acreedor?,
  creador, creadorEsDeudor, permisoEdicion, estado PENDIENTE|ACTIVA|PAGADA|CONDONADA;
  origenDeudaGrupalId? y origenOperacionId? — procedencia cuando nace de un adelanto, T12).
- DEUDA_GRUPAL(id, nombre, descripcion?, acreedorExterno (texto libre), montoTotal, saldoPendiente,
  creador, permisoEdicion, estado PENDIENTE|ACTIVA|SALDADA|CANCELADA) — T12: deuda compartida con un
  tercero. PARTICIPANTE_DEUDA_GRUPAL(deuda, usuario, estado ACTIVO|SALIO, responsabilidadOriginal fija,
  responsabilidadPendiente ≥ 0, puede superar la original tras reasignaciones). CUOTA_DEUDA_GRUPAL
  (deuda, numero, monto, fechaVencimiento): calendario descriptivo que NO registra pagos.
- INVITACION_COLABORATIVA(id, codigoHash SHA-256, tipoRecurso META|DEUDA_DIRECTA|DEUDA_GRUPAL,
  recursoId, emailInvitado, creador, permisoEdicion, estado, creadoEn, expiraEn, aceptadoPor?,
  responsabilidadInvitada? — solo DEUDA_GRUPAL: la que se fija al aceptar).
- OPERACION_COLABORATIVA(id, recurso, tipo APORTE_META|GASTO_META|RETIRO_META|PAGO_DEUDA|
  CONDONACION|CAMBIO_FINANCIERO|PAGO_GRUPAL|CAMBIO_REPARTO|SALIDA_DEUDA, monto, registradoPor,
  atribuidoA?, estado PENDIENTE|CONFIRMADO|RECHAZADO).
  ASIGNACION_GASTO_META conserva el prorrateo por participante; IMPUTACION_PAGO_GRUPAL guarda cuánto
  reduce cada pago la responsabilidad de cada persona; CAMBIO_RESPONSABILIDAD_GRUPAL guarda el nuevo
  pendiente propuesto en repartos y salidas; CONFIRMACION_COLABORATIVA registra
  cada respuesta y ACTIVIDAD_COLABORATIVA mantiene la bandeja persistida.
- DEUDA(id, nombre, descripcion?, montoTotal, cantidadCuotas, estado PENDIENTE|PAGADA|CANCELADA, fechaCreacion, usuario,
  tipoDeuda PERSONAL|TIENDA|CREDITO_CONSUMO|EDUCACION|OTRO, modalidadCalculo SIN_INTERES|TASA_CONOCIDA|CUOTA_CONOCIDA,
  montoCapital, gastosIniciales, costoAdicionalPorCuota, tasaMensual, valorCuota, fechaPrimeraCuota?,
  cuotasPagadasPrevias, montoPagadoPrevio, cargaAnualEquivalente, costoTotalCredito)
- CONFIGURACION_PRESUPUESTO(id, usuario 1:1, %necesidades, %deseos, %ahorro, activo, automatizarAhorroEnMetas)
- ASIGNACION_META_PRESUPUESTO(id, configuracion, meta, porcentajeAsignacion)
- PRESUPUESTO_CATEGORIA(id, usuario, categoria, limiteMensual > 0; UNIQUE(usuario, categoria)) — límite mensual recurrente por categoría
- DISPOSITIVO_PUSH(id, usuario, token FCM UNIQUE global, plataforma ANDROID|IOS, activo, fechaRegistro, fechaUltimoUso) —
  T9.6. Un token que cambia de cuenta se reasigna; `activo=false` = FCM lo rechazó y no se reintenta.
- RECORDATORIO_ENVIADO(id, usuario, deuda, cuotaNumero, tipo PROXIMA_VENCER|VENCE_HOY|VENCIDA, fechaEnvio;
  UNIQUE(deuda, cuota, tipo)) — T9.6, bitácora de deduplicación del job de recordatorios.

## Endpoints (protegidos salvo register/login, auth/refresh, auth/logout, recuperación de contraseña, `GET /app/version` y el disparador del cron, que usa `X-Cron-Secret` en vez de JWT)
- /api/v1/usuarios: POST register · POST login (LoginResponseDTO {token, refreshToken, expiraEn}; T9.5: verificación de
  bloqueo email+IP ANTES de la BD, cada 401 suma un intento (también correo inexistente) y un éxito resetea; 5 fallos
  → 429 INTENTOS_LOGIN_EXCEDIDOS por 15 min) · GET me (UsuarioResponseDTO, sin entidad ni hash)
  · PUT me/contrasena ({contrasenaActual, nuevaContrasena}) → 200; exige la actual (401 si no) y revoca TODAS las sesiones
  · DELETE me ({contrasena}) → 204 irreversible: borra todo el dominio del usuario y sus sesiones (T9.2; 401 si la contraseña no coincide)
- /api/v1/auth (T9.1): POST refresh (rota el par {token, refreshToken, expiraEn}; token usado/revocado → 401 REFRESH_INVALIDO
  y revoca todas las sesiones del usuario) · POST logout (revoca el refresh; idempotente)
- /api/v1/auth (T9.3, públicos): POST recuperar-contrasena ({email}) → 200 SIEMPRE con mensaje genérico (anti-enumeración);
  PENDIENTE de activación: con app.mail.enabled=false (por defecto) no genera ni envía nada (log WARN) · POST restablecer-contrasena
  ({token, nuevaContrasena}) → 200; token inválido/reusado/expirado → 400 TOKEN_VERIFICACION_INVALIDO; revoca todas las sesiones
- /api/v1/app/version (T9.4, público): GET ?plataforma=ANDROID|IOS&version=MAJOR.MINOR.PATCH → AppVersionResponseDTO
  {actualizacionObligatoria (version < min-*, app bloqueada), actualizacionSugerida (entre min-* y latest-*), mensaje,
  urlTienda, versionTerminos, versionPrivacidad}; plataforma/parámetro faltante → 400 PARAMETRO_INVALIDO,
  SemVer mal formado → 400 DATOS_INVALIDOS
- /api/v1/saldos · /api/v1/saldos/me (la primera es alias de compatibilidad con `operationId` propio; el cliente generado no duplica métodos)
- /api/v1/movimientos: POST · GET me (?limit) · GET paginados/me (?page&size&desde&hasta&tipoMovimiento&categoriaId&partidaId&montoMin&montoMax&q) · PUT {id} · DELETE {id}
  POST solo acepta INGRESO_GENERAL, GASTO_GENERAL y PAGO_DEUDA. ABONO_META y RETIRO_META se rechazan con 400:
  se registran únicamente desde la sección de metas, donde existe la meta que los respalda. T10c: `partidaId` es
  opcional en GASTO_GENERAL/PAGO_DEUDA (deriva la categoría y debe pertenecer al mes actual); INGRESO_GENERAL con
  `partidaId` → 400. PUT acepta `partidaId` o `desvincularPartida:true` (nunca ambos).
- /api/v1/planes (T10c/T10d): GET {mes} (?incluirReferencias=true) · PUT {mes}/ingreso-referencia · POST {mes}/partidas · PUT {mes}/partidas/{id} ·
  DELETE {mes}/partidas/{id} · PATCH {mes}/montos (lote atómico) · POST {mes}/copiar-desde/{mesOrigen} ·
  GET/POST /grupos · PUT/DELETE /grupos/{id} (T10d: CRUD de grupos, máx. 20 por usuario; el DELETE 204 deja las partidas sin grupo).
  `mes` es `YYYY-MM` entre 2000-01 y 2100-12. Un mes sin plan responde 200 con `existe:false`; todos los meses son
  editables. Las respuestas devuelven el plan completo recalculado (resumen, partidas —cada una con `deudaNombre`
  si está vinculada a una deuda—, porCategoria, repartoPorTipo, grupos y avisos; `referencia` solo con
  `incluirReferencias=true`).
- /api/v1/categorias: GET (18 categorías con `codigo`, orden estable por tipo y nombre) · GET sugerencia
  (`?texto&contexto=GASTO|INGRESO`, T10b: hasta 3 categorías con confianza y motivo; no persiste ni registra el texto) ·
  GET preferencias (T10d: catálogo con `tipoPorDefecto`, `tipoPreferido` y `tipoEfectivo`) ·
  PUT/DELETE {id}/tipo-preferido (T10d: reclasificar la categoría; solo NECESIDAD/DESEO, idempotente el Delete).
- /api/v1/metas: POST · GET me · POST {id}/abonar · POST {id}/retirar · PUT {id} · DELETE {id}
- /api/v1/colaboraciones (T11, fase 1): POST metas (objetivo/permisos/invitados), GET metas/me,
  POST deudas-directas (dirección YO_DEBO|ME_DEBEN), GET deudas-directas/me; GET invitaciones/me,
  POST invitaciones/aceptar (código) y POST invitaciones/{id}/{aceptar,rechazar} (correo autenticado),
  DELETE invitaciones/{id}; POST metas/{id}/{aportes,gastos,retiros,salir}, PUT metas/{id}/cambios,
  PATCH metas/{id}/cancelar; POST deudas-directas/{id}/{pagos,condonaciones}, PUT deudas-directas/{id}/cambios;
  POST operaciones/{id}/decision; GET metas/{id}/historial y deudas-directas/{id}/historial;
  GET actividad/me y PATCH actividad/{id}/leida. Invitaciones ligadas al correo, de un solo uso,
  código opaco guardado como hash y vigencia de 7 días. Los canales de esta fase son la bandeja in-app;
  no se envía correo ni push.
- /api/v1/colaboraciones (T12, fase 2 — deuda compartida con un acreedor externo):
  POST deudas-grupales (nombre, acreedorExterno, montoTotal, permisoEdicion, participantes
  [{email, monto}] —incluye al creador; 2 a 10, suma exacta al total— y cuotas? [{monto, fechaVencimiento}]
  opcionales, suma exacta), GET deudas-grupales/me; PATCH deudas-grupales/{id}/cancelar (solo creador,
  solo PENDIENTE); POST deudas-grupales/{id}/pagos ({monto, descripcion, imputaciones [{email, monto}]}:
  la parte imputada a quien paga se aplica de inmediato —saldo con el acreedor, PAGO_DEUDA del pagador y
  su responsabilidad—, la imputada a otros queda PENDIENTE hasta su confirmación);
  PUT deudas-grupales/{id}/repartos (nuevo reparto del total pendiente, confirmación de los demás);
  POST deudas-grupales/{id}/salir (reasignaciones [{email, monto}] que sumen el pendiente de quien sale;
  sin pendiente es inmediata; confirmación de los afectados);
  POST deudas-grupales/{id}/operaciones/{opId}/adelantos (deuda directa autogenerada por la diferencia
  que desembolsó el pagador, la contraparte la acepta con la invitación); GET deudas-grupales/{id}/historial.
  Una operación pendiente bloquea nuevas operaciones sobre la misma deuda. El total es fijo: los
  intereses o cargos del acreedor quedan fuera de alcance (se registran como otra deuda).
- /api/v1/deudas: POST · GET me · GET {id} · POST {id}/pagar · PUT {id} · PATCH {id}/cancelar · PATCH {id}/fecha-primera-cuota
  (T10d: fija `fechaPrimeraCuota` sin tocar montos, tasas ni cantidad de cuotas; permite asociar al plan deudas
  creadas "Por cuotas" o que ya tienen pagos; `fechaUltimaCuota` se deriva al leer; deuda cancelada → 409,
  fecha inválida → 400) · GET {id}/amortizacion · GET {id}/pagos (?page&size, fecha desc)
- /api/v1/presupuestos: GET me (DTO; sin configuración → 404 NO_ENCONTRADO) · POST me (DTO; porcentajes deben sumar 100.00 y ninguno ser negativo) · GET ejecucion/me (?month&year) · GET categorias/me · PUT categorias/me · GET categorias/ejecucion/me (?month&year) · GET historial/me (?desde&hasta=YYYY-MM) · GET sugerencia-regla (T10d, sesión 1: mediana del % real de hasta 3 meses cerrados con ingresos, sugerencia en múltiplos de 5 que suma 100, escala si el gasto supera el ingreso; `< 2 meses` ⇒ 200 con `sugerencia:null` y motivo DATOS_INSUFICIENTES; solo lectura, para aceptar se usa POST me)
- /api/v1/presupuestos/asignaciones/me: GET (asignaciones del ahorro a metas; `[]` si no hay configuración o asignaciones) — cada porcentaje > 0, sin metas repetidas, todas del usuario y suma exacta 100.00; el POST /presupuestos/me reemplaza el conjunto solo si `asignaciones` viene, `[]` lo limpia y `null`/omitido lo conserva.
 - /api/v1/notificaciones (T9.6): POST dispositivos ({token, plataforma}; upsert idempotente, reasigna tokens entre
  cuentas) · GET dispositivos (solo activos, token enmascarado) · DELETE dispositivos ({token}; idempotente)
  `POST /recordatorios/ejecutar` (cron externo, cabecera X-Cron-Secret en vez de JWT; 202 {evaluados, enviados, omitidos};
  secreto vacío ⇒ 403). PENDIENTE de activación: con `app.push.enabled=false` (por defecto) la corrida es no-op
  total, no envía ni persiste bitácora. El job NO envía fuera de la ventana [08:00, 22:00) America/Santiago (defendida en código,
  RecordatorioService.ejecutar; el cron externo puede disparar cada hora sin riesgo) y a las 09:00 America/Santiago:
  T-3, T-0 y T+1 sobre la próxima cuota impaga; una push por usuario; deduplica por (deuda, cuota, tipo); token
  rechazado por FCM ⇒ dispositivo inactivo.
- /api/v1/reportes/movimientos/exportar (?alcance&formato&mes&anio)
- /api/v1/simulaciones: POST credito (simulación sin persistencia, motor financiero + resumen educativo)

## Funciones desactivadas por defecto (PENDIENTE de activación)

El correo de recuperación (T9.3) y los recordatorios push (T9.6) están implementados en código pero
apagados con banderas maestras — el envío real requiere proveedores externos que aún no existen:

- `app.mail.enabled` (env: `APP_MAIL_ENABLED`, por defecto `false`): apagada, `POST
  /auth/recuperar-contrasena` no genera ni envía nada (ni persiste token); responde 200 con el
  mensaje genérico de siempre y deja un log WARN. `CorreoService.enviar` también es no-op (WARN).
- `app.push.enabled` (env: `APP_PUSH_ENABLED`, por defecto `false`): apagada,
  `RecordatorioService.ejecutar(...)` es no-op total (no envía y NO persiste
  `RECORDATORIO_ENVIADO`, para no perder avisos al activar); también lo es con el `@Scheduled`
  interno y el trigger del cron. El registro y la baja de tokens (T9.6) siguen funcionando. El
  `PushSender` activo es `NoOpPushSender`; con la bandera activa cambia a `LogPushSender`
  (log-only) o `FcmPushSender` (envío real, exige `app.push.log-only=false` +
  `FIREBASE_CREDENTIALS`; si falta, la app arranca igual y cada envío falla con ERROR en el log).

En el perfil `dev` (el activo por defecto en `application.properties`) ambas banderas se sobreescriben a `true` y el
modo de envío queda en `log-only=true`; en `prod` quedan en `false`.

Qué falta: T9.3 — proveedor de correo (preferir API HTTP; Render free puede bloquear SMTP
saliente), remitente y dominio verificados, plantilla y URL de restablecimiento. T9.6 — proyecto
Firebase + credenciales, app móvil registrando tokens y disparador externo (no hay workflow de
GitHub Actions: el disparo del cron es manual/externo). Detalles en docs/DESPLIEGUE.md.

## Errores uniformes (T8b)
Todos los errores usan `application/problem+json`:
`{type:"about:blank", title, status, detail, instance, codigo, errores?, idError?}`.
`codigo` es estable para el cliente; `detail` va en español y no expone clases, SQL, rutas internas ni trazas.
`errores[]` solo en validación y `campo` usa el nombre JSON (p. ej. `condiciones.montoCapital`). `idError` solo en 500;
el mismo UUID queda en el log con la traza. Los 4xx se registran a INFO con status, `codigo`, método y path (sin query);
`DataIntegrityViolationException` mantiene el WARN. Los 500 se registran a ERROR con traza e `idError`.
- Paginación centralizada en `Paginacion.crear`: `page >= 0` y `1 <= size <= 100`; fuera de rango → 400 DATOS_INVALIDOS.
  Aplica a movimientos paginados, pagos de deuda y al `limit` de `/api/v1/movimientos/me`.

| Código | HTTP | Cuándo |
|---|---|---|
| VALIDACION_FALLIDA | 400 | Bean Validation de DTO o parámetros; incluye `errores[]` |
| SOLICITUD_INVALIDA | 400/405/415 | JSON malformado, enum desconocido, método o Content-Type no soportado |
| PARAMETRO_INVALIDO | 400 | Parámetro faltante o con tipo incorrecto |
| DATOS_INVALIDOS | 400 | DatosInvalidosException o CalculoFinancieroException (entrada inválida): detail propio. IAE de librería (NumberFormatException, DateTimeParseException) → detail genérico sin exponer su mensaje |
| NO_AUTENTICADO | 401 | Token ausente o inválido |
| TOKEN_EXPIRADO | 401 | Token válido pero expirado; el cliente refresca con /auth/refresh (T9.1) |
| REFRESH_INVALIDO | 401 | Refresh token inválido/reusado/revocado o usuario eliminado; volver al login |
| TOKEN_VERIFICACION_INVALIDO | 400 | Token de restablecimiento inexistente, ya usado o expirado (no se distingue el motivo) |
| CREDENCIALES_INVALIDAS | 401 | Email inexistente o contraseña incorrecta (también al eliminar cuenta), con el mismo mensaje |
| INTENTOS_LOGIN_EXCEDIDOS | 429 | 5 fallos de login para el mismo email.toLowerCase()+IP (T9.5); el par queda bloqueado 15 min |
| PROHIBIDO | 403 | Recurso de otro usuario; el detail es fijo |
| NO_ENCONTRADO | 404 | EntityNotFoundException o ruta inexistente |
| CONFLICTO_REGLA_NEGOCIO | 409 | Regla de negocio (ErrorNegocio) o DataIntegrityViolationException |
| USUARIO_YA_REGISTRADO | 409 | RUT o email duplicado, con mensaje genérico |
| DEUDA_SOBREPAGO | 409 | El pago supera el saldo por pagar |
| ERROR_INTERNO | 500 | Cualquier otra excepción o invariante interna (incluye IllegalStateException) |

## Contrato OpenAPI y versionado (T8c)
- Todas las rutas públicas viven bajo `/api/v1` (por ejemplo `/api/v1/usuarios/login` y `/api/v1/deudas/{id}`).
  `POST /api/v1/usuarios/register` y `POST /api/v1/usuarios/login` siguen siendo públicos; el resto exige JWT.
- El contrato versionado está en `docs/openapi.json` y se genera desde `GET /v3/api-docs` con `OpenApiContractTest`.
  Para regenerarlo: `.\mvnw.cmd "-Dopenapi.update=true" test -Dtest=OpenApiContractTest`. Sin esa propiedad, el test falla si el archivo no coincide.
- springdoc-openapi está fijado en 2.6.0 (compatible con Spring Boot 3.3). Swagger UI y `/v3/api-docs` están disponibles solo en dev;
  `application-prod.properties` los deshabilita. El cliente Flutter consume `docs/openapi.json` o el endpoint en dev.
- Cada endpoint tiene `@Tag`, un `summary` en español y un `operationId` único y estable; los DTO documentan tasas en porcentaje,
  montos con escala 2, fechas y campos obligatorios con `requiredMode = REQUIRED`.
- Todos los endpoints documentan 400/401/403/404/409/500 con el esquema `ProblemaHttp` (`application/problem+json`).
  La guía de consumo para Flutter está en `docs/CLIENTE_FLUTTER.md`.

## Reglas vigentes
- Signo del movimiento (T1d): el signo lo impone el tipo, no el cliente. `SignoMovimiento.aplicar(tipo, monto)` devuelve el monto en valor absoluto con escala 2 (HALF_UP) y lo niega si el tipo es GASTO_GENERAL, PAGO_DEUDA o ABONO_META. Monto 0 o nulo → IllegalArgumentException (400). Es la única clase que llama a `.negate()` sobre montos de movimientos.
- Productores obligados a usar SignoMovimiento: MovimientoService.registrarMovimiento, DeudaService.registrarPago, MetaAhorroService (abonar, retirar y el reintegro al eliminar meta) y SmartSplitProcessor.
- Invariante de metas: tras abonar, retirar, Smart-Split y eliminar, montoActual de la meta = −(suma de movimientos ABONO_META vinculados a esa meta). Al eliminar una meta con ahorro se crea un RETIRO_META (positivo) por el total ahorrado, sin vincular a la meta.
- CHECK CHK_MOVIMIENTO_SIGNO (V4) sobre MOVIMIENTO: (tipo IN ('INGRESO_GENERAL','RETIRO_META') AND monto > 0) OR (tipo IN ('GASTO_GENERAL','PAGO_DEUDA','ABONO_META') AND monto < 0). Creado NOT VALID: el histórico puede violarlo y el arranque no falla, pero desde ya rechaza INSERT/UPDATE inválidos. El script trae la consulta de diagnóstico agrupada por tipo y el VALIDATE CONSTRAINT comentados.
- Si se agrega un valor a TipoMovimiento hay que actualizar SignoMovimiento y el CHECK en la misma tarea.
- Smart-Split: INGRESO_GENERAL con aplicarPresupuesto=true, config.activo, automatizarAhorroEnMetas y %ahorro>0 → un ABONO_META (negativo) por asignación. Desde T4 deja el vínculo movimiento_origen_id hacia el ingreso que lo originó; el ingreso se guarda antes de repartir para conocer su id.
- Asignaciones del ahorro (F11): POST /presupuestos/me reemplaza el conjunto solo si `asignaciones` no es null; `[]` borra todas y `null`/omitido conserva. Cada porcentaje > 0, sin metas repetidas, todas del usuario y suma exacta 100.00; cualquier violación → 400 DATOS_INVALIDOS con detail (sin omitir en silencio). GET /presupuestos/asignaciones/me devuelve [{metaId, metaNombre, porcentaje}] (vacío sin configuración). Smart-Split reparte el %ahorro según esas asignaciones; con suma 100 se asigna todo el ahorro.
- Historial filtrado y edición (T4): GET /api/v1/movimientos/paginados/me acepta filtros opcionales (desde/hasta ISO inclusivos, tipoMovimiento, categoriaId, montoMin/montoMax contra la magnitud (valor absoluto) del monto, q case-insensitive en descripcion con comodines % y _ escapados) vía JPA Specifications, siempre filtrando por el RUT del token; 400 si desde>hasta, montoMin/montoMax negativos o montoMin>montoMax. PUT/DELETE /api/v1/movimientos/{id} solo aplican a INGRESO_GENERAL y GASTO_GENERAL sin deuda ni meta (el resto → 409 "se modifica desde su módulo"), exigen propiedad (ajeno → 403) y rechazan con 409 un ingreso que tenga movimientos derivados (movimiento_origen_id). La fecha no se edita y el monto se reescribe con SignoMovimiento. El PUT es parcial: descripcion, monto y categoriaId son opcionales y solo se aplican los enviados (no nulos); los omitidos conservan su valor. Los movimientos históricos sin vínculo no tienen esa restricción. La conversión LocalDate→java.util.Date del rango y la zona del negocio (America/Santiago, constante) viven en FechasMovimiento (service.movimiento). Ninguna clase usa ZoneId.systemDefault(). Queda una frontera explícita con las entidades legacy que aún usan Date (Movimiento.fecha y PartidaPlan.actualizadoEn): PlanService la cruza solo para esas entidades; los timestamps de PlanMensual ya son Instant.
- Deuda hoy (V3): montoPagado = Σ pagos PAGO_DEUDA + montoPagadoPrevio; cuotasPagadas = cuotas PAGADA de la imputación (incluye previas); PAGADA cuando pagado ≥ montoTotal; al editar sin pagos se recalculan todas las condiciones (motor MotorFinanciero) y se persisten; con pagos registrados solo se permiten nombre, descripcion, tipoDeuda y cuotasPagadasPrevias (recalcula montoPagadoPrevio desde el cronograma persistido) y enviar condiciones, cuotaFija, montoTotal o cantidadCuotas → 409; cuotasPagadasPrevias < cantidadCuotas; amortización reconstruye la tabla sin persistirla. La entrada alternativa `cuotaFija` (valorCuota, cantidadCuotas 1–360, fechaPrimeraCuota opcional) es mutuamente excluyente con condiciones y el formato histórico `montoTotal` + `cantidadCuotas`; deriva capital con `BigDecimal` exacto cuota×plazo, valida el máximo de 13 enteros y 2 decimales, y normaliza mediante MotorFinanciero a SIN_INTERES sin cambiar el modelo persistido ni la respuesta. Requiere cuotasPagadasPrevias=0 y el motor conserva exactamente la cuota ingresada en cada período; no se crean pagos. Falta de forma financiera, mezclas y total derivado sobre el máximo → 400 VALIDACION_FALLIDA con `errores[]` y campo JSON implicado (el total derivado señala `cuotaFija.valorCuota`); edición financiera con pagos → 409. `PATCH /deudas/{id}/fecha-primera-cuota` es la única edición permitida después de un pago además de la etiqueta y las previas: solo fija `fechaPrimeraCuota` (también con pagos), no toca montos, tasas ni cantidad de cuotas y una deuda cancelada responde 409.
- Modalidades y tasas (T1a/T1b/T1c): SIN_INTERES no admite tasa; TASA_CONOCIDA exige exactamente una de tasaMensual o tasaAnualEfectiva (en %; la anual se convierte con tasaAnualAMensual); CUOTA_CONOCIDA exige valorCuota > 0 y NO admite ninguna tasa (si llega alguna → 400, antes se descartaba en silencio). Los DTO exponen las tasas en porcentaje y el motor trabaja con fracciones: la aritmética ÷/×100 vive solo en la capa DTO (dto/PorcentajeTasa), nunca en los servicios ni en el motor.
- Pagos e imputación (T2): DeudaService.registrarPago es el ÚNICO productor de PAGO_DEUDA (POST /api/v1/movimientos con ese tipo delega en él). ImputacionPagos (clase pura, service.finanzas) reparte los pagos reales cuota por cuota y, dentro de cada cuota, interés → costo adicional → capital; las cuotasPagadasPrevias cuentan como completas ya pagadas y los pagos reales empiezan en la siguiente. Nada de la imputación se persiste. modoPago: CUOTA_CALCULADA cobra lo que falta de la próxima cuota impaga (cuota + costo adicional); MONTO_PERSONALIZADO (por defecto) exige monto > 0. Sobrepago o deuda no PENDIENTE → 409; deuda ajena → 403.
- DeudaResponseDTO es solo datos: las tasas, el valor de cuota, la fecha de la última cuota y los saldos los calcula DeudaService en memoria tras la proyección JPQL (motor + calendario + ImputacionPagos, sin consultas extra). También calcula la próxima cuota impaga (proximaCuotaNumero, proximaCuotaMontoPendiente y proximaFechaVencimiento si hay fechaPrimeraCuota) e interesesPagados (incluye las cuotas previas). totalPorPagar = montoTotal − (previas + pagos reales); saldoCapital = montoCapital − capital imputado (aproxima liquidar hoy; NO incluye el interés devengado del mes en curso). Si una deuda no se puede recalcular, sus campos derivados quedan en null y el listado sigue. Expone las tasas en porcentaje (tasaMensual, tasaAnualEfectiva) y oculta la fracción cruda (tasaMensualFraccion, @JsonIgnore); la conversión fracción→porcentaje la hace el propio DTO.
- Detalle e historial (T3): GET /api/v1/deudas/{id} devuelve la ficha enriquecida y valida propiedad (ajena → 403), igual que /amortizacion y el resto del módulo (SecurityUtils.validarPropietario, AccessDeniedException → 403; nunca SecurityException). GET /api/v1/deudas/{id}/pagos es paginado (fecha desc) y devuelve {id, fecha, monto (positivo), capital, interes, costos, descripcion}; el desglose de cada pago se calcula en memoria como imputación acumulada tras ese pago − la del anterior (base = cuotas previas), no se persiste y usa una sola consulta de pagos. GET /api/v1/deudas/{id}/amortizacion agrega por cuota estado (PAGADA|PARCIAL|PENDIENTE), montoPagado y previa vía ImputacionPagos. CuotaSimulacionDTO se arma con el mapper compartido `CuotaSimulacionDTO.from(tabla, fechas)`, usado por el simulador y el detalle de deuda.
- PAGO_DEUDA puede crearse por /api/v1/deudas/{id}/pagar y por POST /api/v1/movimientos, pero ambas rutas terminan en DeudaService.registrarPago: mismo movimiento (negativo, por SignoMovimiento) y mismo estado de deuda.
- Colaboraciones T11 (fase 1): las metas compartidas usan MOVIMIENTO para aportes (ABONO_META) y devoluciones (RETIRO_META); un gasto de meta solo reduce el fondo compartido y conserva su reparto en ASIGNACION_GASTO_META, sin volver a reducir saldos personales. El reparto usa aportes netos, centavos y los centavos residuales van primero al mayor saldo atribuible (empate por RUT). Una operación atribuida a otra persona queda PENDIENTE hasta su confirmación, sin movimiento ni efecto financiero; el rechazo conserva historial sin cambiar saldo. Pago propio del deudor en deuda directa se aplica de inmediato; registrado por otra persona requiere confirmación del deudor y crea PAGO_DEUDA (deudor) + INGRESO_GENERAL (acreedor). Condonación y propuestas financieras requieren aprobación bilateral/unánime. Las invitaciones se vinculan al correo normalizado, duran 7 días, son revocables y solo persisten el hash SHA-256 del código opaco. Las notificaciones de esta fase quedan en bandeja in-app; no se envía correo ni push.
- Colaboraciones T12 (fase 2): la deuda grupal refleja la obligación con el acreedor externo sin tocar efectivo al registrarla; el saldo con el acreedor solo baja con pagos reales (PAGO_GRUPAL) y queda SALDADA al llegar a cero. Un pago es un hecho de quien desembolsa: el movimiento PAGO_DEUDA del pagador, la baja del saldo externo y su parte imputada se aplican al registrarlo; las partes imputadas a otros solo reducen su responsabilidad tras confirmar, y el rechazo no revierte los hechos. Las imputaciones suman el monto exacto y no superan la responsabilidad pendiente de cada persona. El reparto (CAMBIO_REPARTO) cubre a todos los activos, suma el total pendiente y lo confirman los demás; la salida (SALIDA_DEUDA) reasigna el pendiente explícito y la confirman los afectados —quien sale queda SALIO con pendiente 0 y el historial sigue accesible—; la creadora no sale. El adelanto de un pago confirmado se propone solo por quien desembolsó y genera una deuda directa (TODOS, acreedor=pagador) que la otra persona acepta; un adelanto por persona y pago no se repite. Una operación PENDIENTE bloquea nuevas operaciones sobre la misma deuda (los repartos no se encimpan). El total de la deuda es fijo: los cargos o intereses del acreedor se registran como otra deuda.
- Ejecución presupuestaria: presupuesto = ingresos del mes × %; gasto real = GASTO_GENERAL y PAGO_DEUDA clasificados por categoria.tipoPresupuesto; ahorroRealizado = SUM de ABONO_META del mes.
- Presupuesto por categoría e historial (T5): PresupuestoService calcula el mes completo en la ventana semiabierta [inicioDeMes, inicioDeMesSiguiente) de FechasMovimiento. GET/PUT /categorias/me lee/reemplaza el conjunto de límites (PUT valida que cada categoría exista, que el límite sea > 0 y que no haya categorías repetidas; si no → 400) siempre por el RUT del token. GET /categorias/ejecucion/me devuelve por categoría {categoria, limite, gastado, porcentajeUsado, estado}: gastado = suma en abs de GASTO_GENERAL y PAGO_DEUDA de esa categoría en el mes; estado = EstadoEjecucion.desde(gastado, limite) (comparación exacta por multiplicación cruzada, sin redondear el porcentaje) → BAJO_EL_PLAN (<80 %), CERCA_DEL_PLAN (80 %–100 % inclusive) o SOBRE_EL_PLAN (>100 %). Los estados son neutros e informativos; el 100 % exacto es CERCA_DEL_PLAN. GET /historial/me?desde&hasta (YYYY-MM, inclusivos) reutiliza calcularEjecucionGeneral mes a mes (no duplica el cálculo); máximo 24 meses, rango invertido o formato inválido → 400. Un mes sin ingresos devuelve ceros (sin dividir por 0). POST /me exige necesidades + deseos + ahorro = 100.00 con compareTo y ningún porcentaje negativo; PresupuestoService concentra el guardado y responde ConfiguracionPresupuestoResponseDTO (no la entidad).
- Contrato de datos para móviles (T8a): la zona del negocio es America/Santiago como constante de FechasMovimiento (sin ZoneId.systemDefault()); los instantes (Movimiento.fecha, Deuda.fechaCreacion, Usuario.fechaRegistro, PlanMensual.creadoEn/actualizadoEn) se serializan ISO-8601 en UTC con sufijo Z y las fechas de calendario (LocalDate, incluida MetaAhorro.fechaLimite) como yyyy-MM-dd. JVM (-Duser.timezone=UTC), Hibernate (hibernate.jdbc.time_zone=UTC) y Jackson (spring.jackson.time-zone=UTC) persisten en UTC; los tests corren con -Duser.timezone=${test.timezone} (UTC por defecto). Dinero: número JSON con máximo 13 enteros + 2 decimales en todos los DTO de entrada (@Digits(13,2)); el servidor es la única fuente de aritmética y las tasas quedan fuera de esa regla.
- La categoría de `codigo` DEUDAS (NECESIDAD) se asigna automáticamente a los pagos de deuda; Smart-Split y los abonos/retiros de metas usan `codigo` AHORRO. Ningún nombre visible se usa como clave.
- Sugeridor de categoría (T10b): GET /api/v1/categorias/sugerencia?texto&contexto (contexto por defecto GASTO; INGRESO solo SUELDO/OTROS). Normaliza con NormalizadorTexto (minúsculas, sin tildes, solo a-z0-9, palabras vacías fuera) y puntúa con BigDecimal escala 2: frase 1,00 · palabra exacta 0,90 · prefijo 0,75 (token ≥ 4) · aproximada 0,65 (Damerau-Levenshtein ≤ 1 con palabras ≥ 5, ≤ 2 con ≥ 9; solo si el texto normalizado tiene un único token) × peso de la entrada. Descarta < 0,60, ordena por confianza y luego `codigo`, devuelve máximo 3 y `ambigua` si hay ≥ 2 y la diferencia es estrictamente < 0,10. El texto de más de 80 caracteres (trim) → 400 PARAMETRO_INVALIDO; menos de 3 caracteres normalizados → 200 con lista vacía. La respuesta ecoa el texto original; no persiste, no registra el texto (G9) y nunca devuelve OTROS por su cuenta. El historial es una interfaz que en T10c se conecta a las partidas del usuario (ver regla del plan) y sube la categoría a 0,95 con motivo HISTORIAL. El diccionario semilla vive en `src/main/resources/categorias/diccionario.json`; los códigos desconocidos se ignoran con WARN.
- Plan del mes y partidas (T10c): `PlanService` valida propiedad y reglas, carga con un número fijo de consultas (máx. 6 sin referencias: cinco de T10c más la de grupos de T10d; con `incluirReferencias=true` suma `primerMovimiento` y la consulta de rango) y delega todo el dinero en `CalculadoraPlan` (puro, sin Spring ni BD). Partida: nombre 1–80 (Bean Validation; el servicio recorta y rechaza caracteres de control), único por `nombre_normalizado` dentro del plan (máx. 100); monto ≥ 0 con 2 decimales; categoría distinta de SUELDO/AHORRO. Cambiar la categoría de una partida con movimientos → 409; borrarla deja esos movimientos con `partida_id = NULL` para que se reimputen por categoría. Imputación: `partida_id` manda; si falta y la categoría tiene exactamente una partida, va a ella; si tiene dos o más → `CATEGORIA_AMBIGUA`; si no tiene → `SIN_PARTIDA`; un movimiento va a una sola partida y no se reparte. Solo se imputan GASTO_GENERAL y PAGO_DEUDA; INGRESO_GENERAL, ABONO_META y RETIRO_META nunca. Resumen: planificado = Σ montos; remanente = ingresoReferencia − planificado (null sin ingreso); margen = remanente/ingreso×100 (null sin ingreso o ingreso 0); excedeIngreso = planificado > ingreso (informativo); ingresoReal/gastoRealTotal/disponibleReal/ahorroRegistrado según sección 6. Por partida y categoría: real, diferencia = planificado − real, `porcentajeUsado` truncado a 2 decimales (ROUND_DOWN) y estado vía EstadoEjecucion. Todo con BigDecimal escala 2 HALF_UP. PATCH `/montos` es atómico y solo toca `actualizadoEn` de las partidas cuyo monto cambia; 400 si hay `partidaId` repetido, lote vacío o más de 100 cambios. Copiar exige origen con partidas (404), destino sin partidas (409) y meses distintos (400); copia nombre, categoría, monto y orden, y el ingreso solo si el destino no tenía. Fórmulas y vectores del cliente en `docs/PLAN_FORMULAS.md` y `docs/plan-vectores.json` (regenerar con `-Dplan.update=true`). Historial del sugeridor (T10c): `FuenteHistorialCategoriaPartidas` devuelve la categoría de la partida más reciente del mismo usuario con ese `nombre_normalizado` (una consulta indexada, sin log del texto libre, G9).
- T10d (sesión 1) — tipos y sugerencia: `PreferenciaTipoService` en `service/categoria` es el único punto que resuelve el tipo efectivo (la preferencia del usuario si existe; si no, el tipo por defecto). Las preferencias se cargan con 1 consulta por solicitud (`buscarDelUsuario` con JOIN FETCH) y se resuelven en memoria. Solo NECESIDAD y DESEO son reclasificables (cuerpo AHORRO/OTROS o categoría con otro tipo por defecto → 400 DATOS_INVALIDOS; categoría inexistente → 404 en PUT y en DELETE; DELETE idempotente 204). `OrdenCatalogo.CATALOGO` es el comparador único del catálogo (tipo → nombre) y lo usan el listado y las preferencias. PresupuestoService (T5) y PlanService usan `PreferenciaTipoService.tipoEfectivo`: la ejecución general y las partidas/categorías del plan resuelven el tipo efectivo; T5 sigue ignorando OTROS (gasto del tipo efectivo NECESIDAD/DESEO, PAGO_DEUDA cuenta). CalculadoraPlan agrega `GuiaCalculo` (configuración del usuario; null sin ella) y `repartoPorTipo` (3 filas fijas NECESIDAD, DESEO, OTROS: planificado, porcentajeDelIngreso, real, porcentajeRealDelIngresoReal, diferenciaPuntos solo para N/D; las partidas AHORRO no aparecen en ninguna fila); el plan carga 2 consultas más (preferencias + configuración) y el máximo documentado pasa a 6 con la consulta de grupos de la sesión 2. Sugerencia de regla (T10d, sección 5): `service/plan/SugeridorRegla` puro + `SugerenciaReglaService` que carga serie y guía; `GET /api/v1/presupuestos/sugerencia-regla` analiza hasta los 3 meses cerrados más recientes anteriores al mes en curso (America/Santiago; recorrido máximo 24 meses) con ingresoReal > 0; usa una sola consulta de rango (`movimientosDelRango`, tipos INGRESO_GENERAL/GASTO_GENERAL/PAGO_DEUDA) y agrupa por mes en memoria con `FechasMovimiento` (America/Santiago); el gasto se resuelve por tipo efectivo y OTROS queda fuera. `actual` = mediana (promedio de los centrales con cantidad par; 10 decimales internos); si n + d > 100 se escala proporcional para sumar 100 con ahorro 0 (`gastoSuperaIngreso`); la sugerencia es múltiplos de 5 que suman 100 (base = piso, los pasos que faltan van a los mayores restos; empate por orden necesidades, deseos, ahorro) y con menos de 2 meses válidos es null con motivo DATOS_INSUFICIENTES. `igualALaGuia` compara la sugerencia con la configuración (false sin ella). Todo es informativo y de solo lectura (G7); nada corrige o bloquea, para aceptar se usa POST me. EliminacionDeCuentaService borra las preferencias (D11).
- T10d (sesión 2) — grupos, deudas vinculadas y referencias: `GrupoPlanService` valida nombre 1–60 (trim, sin caracteres de control), unicidad por `nombre_normalizado` y máximo 20 grupos (409); el GET devuelve el orden `orden, id`. Las partidas aceptan `grupoId` al crearse y `grupoId` o `quitarGrupo:true` (nunca ambos → 400) al editarse; copiar un mes conserva el grupo. El plan arma `grupos` (por cada grupo del usuario y "Sin grupo" al final solo si hay partidas sin grupo) con planificado, real, partidaIds y `porcentajeDelPlanificado` HALF_UP (nulo si el total es 0; la suma puede no dar 100,00 y no se fuerza). Una partida con `deudaId` exige deuda propia (403/404), no CANCELADA y con `fechaPrimeraCuota` (409), una cuota que venza en el mes (409) y ninguna otra partida de esa deuda en el plan (409); se fuerza la categoría DEUDAS, se prohíbe `montoPlanificado` y una categoría distinta (400), y el monto es cuota + costo adicional calculado en cada lectura por `CuotasMesService` (mismo `CondicionesCredito` que `DeudaService`). Si el vínculo ya no calcula se conserva el último monto guardado y `vinculoDesactualizado:true`. PATCH de monto sobre una partida vinculada → 409; el vínculo de deuda solo se crea al crear la partida y su categoría no se puede cambiar después (se borra y se recrea). `estadoCuota` (PENDIENTE/PARCIAL/PAGADA) se calcula en paralelo al `estado` neutro; la partida vinculada expone `deudaNombre` para mostrarla en el plan. `PATCH /deudas/{id}/fecha-primera-cuota` permite completar `fechaPrimeraCuota` en deudas con pagos sin alterar montos ni condiciones, para poder vincularlas al plan. Imputación: `partida_id` explícito manda; si falta y el movimiento es PAGO_DEUDA con deuda vinculada, va a esa partida; después aplica la categoría. Copiar un mes omite las partidas vinculadas sin cuota en el destino y las informa en `avisos` (`SIN_COUOTA_EN_EL_MES`; lista vacía fuera de la copia). Referencias históricas (`incluirReferencias=true`): `ReferenciasHistoricas` puro calcula `{mesAnterior, promedio3Meses}` con hasta 3 meses cerrados previos, desde el mes del primer movimiento, HALF_UP a 2 decimales (meses sin gasto = 0; nulo si no hay meses); una consulta de rango más `primerMovimiento` para fijar el inicio, y agrupación por mes en memoria con `FechasMovimiento` (America/Santiago). D50 verificado contra PostgreSQL 16 real con Testcontainers (migración sobre datos existentes, constraints, RLS, índices y ON DELETE SET NULL).
- Seguridad: JWT HMAC-SHA256 stateless; SecurityUtils.validarPropietario(rut).
- Sesión móvil (T9.1): access de 15 min + refresh opaco rotativo de 90 días persistido solo como hash SHA-256
  (ver RefreshTokenService). La rotación marca fechaUso/fechaRevocación del token consumido; el reuso de un token
  revocado revoca TODAS las sesiones del usuario (detección de robo). El logout revoca y la eliminación de cuenta
  borra los refresh tokens.
- Borrado de cuenta (T9.2): DELETE /api/v1/usuarios/me exige la contraseña actual (BCrypt; si no → 401
  CREDENCIALES_INVALIDAS genérico) y corre en una transacción (@Transactional en UsuarioService.eliminarCuenta):
  EliminacionDeCuentaService borra hijo→padre (asignaciones → presupuesto_categoria → configuración → preferencias
  → movimientos → partidas → grupos → planes → metas → deudas → refresh tokens) y al final se elimina el usuario. Desde V10 las FKs hacia USUARIO tienen
  ON DELETE CASCADE (respaldo); las FKs entre hijos siguen en NO ACTION a propósito. RUT/correo quedan libres
  para re-registro.
- Contraseñas (T9.3): PasswordService concentra recuperación y cambio. Política única (ContrasenaValida, paquete
  validation): 8–64 caracteres, al menos una letra y un número, máximo 72 bytes en UTF-8 (límite de BCrypt sin
  truncar; aplica también a cambio y restablecimiento vía ContrasenaMaxBytes). El login NO la valida: compara la
  contraseña contra el hash tal cual. POST /auth/recuperar-contrasena responde
  200 genérico siempre (no existe el correo → no registra nada, solo un log INFO); si existe, invalida los tokens
  RESET_PASSWORD previos, guarda un token opaco (hash SHA-256, 1 h, un solo uso en TOKEN_VERIFICACION) y lo envía
  con CorreoService: app.mail.log-only=true lo loguea en consola (dev/test, sin SMTP); false usa JavaMailSender
  (exige spring.mail.* en prod; sin bean configurado falla con ERROR_INTERNO). POST /auth/restablecer-contrasena
  valida el hash, marca usado, guarda BCrypt y revoca TODAS las sesiones (RefreshTokenService.revocarTodas);
  token inválido/reusado/expirado → 400 TOKEN_VERIFICACION_INVALIDO con la misma superficie. PUT /usuarios/me/contrasena
  exige la contraseña actual (si no → 401 CREDENCIALES_INVALIDAS) y también revoca todas las sesiones; el JWT de
  acceso vigente mantiene su validez residual (máx. 15 min) porque es stateless. La URL opcional de restablecimiento
  se configura en app.mail.url-restablecer (vacía = el correo muestra solo el token).
- Versión mínima (T9.4): GET /api/v1/app/version compara la versión SemVer reportada por la app contra los umbrales
  por plataforma de application.properties (app.version.min-*/latest-* con MAJOR.MINOR.PATCH). version < min-* →
  actualizacionObligatoria=true (bloqueo), entre min-* y latest-* → actualizacionSugerida=true; los tres mensajes son
  constantes en VersionAppService. SemVerUtils (service.version) valida el formato (3 segmentos de hasta 3 dígitos;
  fallo → 400 DATOS_INVALIDOS) y compara numéricamente por segmentos ("1.10.0" > "1.9.1"), admitiendo ceros a la
  izquierda. Publicar release = subir latest-*; activar bloqueo = subir min-*. Las plataformas son el enum
  Plataforma (ANDROID, IOS): valor desconocido o parámetro faltante → 400 PARAMETRO_INVALIDO. Las URLs de tienda y
  las versiones de legales (app.version.terminos/privacidad) viajan en la respuesta para la pantalla de legales.
- Fuerza bruta en login (T9.5): LoginRateLimiterService (paquete security, caché Caffeine con ventana de 15 min
  re-expirada por cada fallo) cuenta los intentos fallidos por la clave email.toLowerCase()+":" +IP, con IP resuelta
  de la primera dirección de X-Forwarded-For solo si `app.behind-proxy=true` (si no, getRemoteAddr(); resolverIp,
  llamada desde el controller). El bloqueo
  se consulta ANTES de tocar la BD en UsuarioService.autenticarUsuario(loginDTO, ipCliente): 5 fallos del par → 429
  INTENTOS_LOGIN_EXCEDIDOS (controller no llega a findByEmail); cada 401 (contraseña incorrecta o correo inexistente)
  suma un intento; un login exitoso resetea el contador. Contador en memoria del proceso (una instancia en Render);
  al escalar horizontalmente mover la caché a Redis. El 429 se documenta en el contrato vía el customizer de
  OpenApiConfig por operationId="loginUsuario".
- Esquema: 28 tablas tras V19; V1-V17 (ver historial), V18 (T11 fase 1: participantes de metas, invitaciones con hash/expiración, deudas directas, operaciones, reparto de gastos, confirmaciones y bandeja de actividad) y V19 (T12 fase 2: deuda grupal con acreedor externo, participantes con responsabilidad, cuotas descriptivas, imputaciones de pago, cambios de responsabilidad, responsabilidad invitada y procedencia de adelantos; restricciones, índices y RLS).

## Visión del módulo de deudas
Dos usos con un mismo motor de cálculo: (1) simular un endeudamiento antes de contraerlo (cuánto cuesta, por cuánto tiempo, efecto de tasa y plazo, con fines de decisión y educación financiera) y (2) llevar la deuda real al detalle (cuánto falta, historial de pagos). Una deuda guardada = condiciones de una simulación + pagos.

## Tareas pendientes (docs/tareas/)
[x] T0 BigDecimal · [x] T1a motor financiero y calendario · [x] T1b simulador (sin persistir) · [x] T1c deuda con condiciones, fechas y cuotas previas · [x] T2 pagos, imputación y saldos · [x] T3 detalle de deuda (ficha, cronograma, historial) · [x] T4 filtros y edición de movimientos · [x] T5 presupuesto por categoría e historial · [x] T8a contrato de datos (fechas, zona y dinero) · [x] T8b errores uniformes · [x] T8c OpenAPI, /api/v1 y guía Flutter · [x] T9.1 sesión móvil (refresh rotativo) · [x] T9.2 borrado de cuenta con cascada · [x] T9.3 contraseñas (recuperación y cambio) · [x] T9.4 versión mínima de la app · [x] T9.5 anti-fuerza bruta en login · [x] T9.6 recordatorios de vencimiento por push (FCM + job diario). **Fase A de T9 (T9.1–T9.5) y T9.6 concluidas.** Pendiente de T9: T9.7 legales — en docs/tareas/T9-sesion-movil.md. · [x] T10a catálogo de 18 categorías, código estable y estados neutros. · [x] T10b sugeridor de categoría por texto (hasta 3 sugerencias, contexto GASTO/INGRESO, sin persistencia ni logs del texto). · [x] T10c plan del mes y partidas (cálculo con vectores, imputación por partida/categoría, guardado por lote y copia de mes). · [x] T10d (sesión 1) tipos preferidos, reparto por tipo y sugerencia de regla. · [x] T10d (sesión 2) grupos, deudas vinculadas, estado de cuota, avisos de copia y referencias históricas. · BACKLOG.md (diferido).
Orden: [x] T0 → [x] T1a → [x] T1b (el frontend ya puede consumirlo) → [x] T1c → [x] T2 → [x] T3. T4 y T5 solo dependen de T0.
