# T11 — Colaboraciones: metas y deudas directas

## Alcance

Implementar la etapa 1 del plan de producto de metas y deudas compartidas. Deuda externa repartida entre varias
personas permanece fuera de alcance.

## Decisiones aplicadas

- Invitaciones para cuentas asociadas a un correo; token opaco de un solo uso, revocable y válido 7 días. Se persiste
  solo SHA-256. Aceptar por id exige que el correo autenticado coincida; aceptación por código queda disponible.
- Aceptar meta confirma incorporación, no vuelve a confirmar el objetivo inicial. La meta pasa a activa con la
  primera aceptación.
- El pago hecho y registrado por el deudor se aplica inmediatamente; si se registra por otra persona, confirma el
  deudor.
- Condonación parcial o total requiere que la contraparte confirme. Cambios financieros de meta/deuda requieren
  aprobación de todas las demás personas participantes.
- Gasto de meta imputado proporcionalmente a los saldos netos, centavos en escala 2; diferencia de redondeo asignada
  primero al participante con mayor saldo atribuible y desempate determinista por RUT.
- Bandeja persistida in-app. No se agrega envío de correo ni push.

## Contrato y persistencia

Contrato OpenAPI generado desde los controladores. V18 agrega `PARTICIPANTE_META`, `INVITACION_COLABORATIVA`,
`DEUDA_DIRECTA`, `OPERACION_COLABORATIVA`, `ASIGNACION_GASTO_META`, `CONFIRMACION_COLABORATIVA` y
`ACTIVIDAD_COLABORATIVA`; `META_AHORRO` recibe indicador, permiso y estado colaborativo.

Los movimientos de aporte/retiro confirmados siguen usando `ABONO_META`/`RETIRO_META`; los gastos de la meta solo
afectan el fondo y guardan atribuciones. El pago directo confirmado escribe el egreso `PAGO_DEUDA` del deudor y el
ingreso `INGRESO_GENERAL` del acreedor. Todo efecto se ejecuta en la misma transacción que la operación confirmada;
pendientes/rechazados no cambian saldos.

## Verificación

- Integración HTTP: creación e invitación, aceptación, aporte/gasto con reparto, saldos personales sin doble
  descuento, pago inmediato y pago informado pendiente hasta confirmación.
- Suite backend: `.\mvnw.cmd test "-Dtest.timezone=UTC"`.
- Contrato: `.\mvnw.cmd "-Dopenapi.update=true" test -Dtest=OpenApiContractTest`.
