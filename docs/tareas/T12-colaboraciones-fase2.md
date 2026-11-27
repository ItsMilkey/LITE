# T12 — Colaboraciones: deuda compartida con un tercero

## Alcance

Implementar la etapa 2 del plan de producto: una deuda con un acreedor externo repartida entre 2 a 10
participantes, con cuotas opcionales, pagos con imputación, adelantos entre participantes y salida con
reasignación. Cambios del total por intereses o cargos del acreedor quedan fuera de alcance (se registran
como otra deuda).

## Decisiones aplicadas

- Cuotas personalizadas: cada cuota define monto y fecha, el orden de la lista define el número y la suma
  debe coincidir con el total. El calendario describe pagos acordados, nunca pagos realizados.
- El total de la deuda es fijo en fase 2: no existe operación de ajuste por intereses o correcciones.
- Reparto inicial definido por quien crea con la suma exacta al total; la invitación muestra el total, el
  acreedor externo y la responsabilidad ofrecida, y aceptarla fija esa responsabilidad.
- El pago es un hecho de quien desembolsa: el movimiento `PAGO_DEUDA` del pagador, la baja del saldo con
  el acreedor y su parte imputada se aplican al registrarlo. Las partes imputadas a otros quedan
  pendientes hasta su confirmación; el rechazo no revierte los hechos ni libera al acreedor externo.
- Adelantos: quien desembolsó de más propone una deuda directa por la diferencia imputada a otra persona;
  la contraparte la acepta con la invitación (maquinaria de T11). Un adelanto por persona y pago.
- Salir reasigna explícitamente la responsabilidad pendiente y los afectados confirman; sin pendiente es
  inmediata. Quien creó no sale: cancela antes de la activación o la deuda se salda con pagos.
- Una operación pendiente bloquea nuevas operaciones sobre la misma deuda: repartos y salidas nunca se
  enciman con pagos en confirmación.

## Contrato y persistencia

Contrato OpenAPI regenerado. V19 agrega `DEUDA_GRUPAL`, `PARTICIPANTE_DEUDA_GRUPAL`, `CUOTA_DEUDA_GRUPAL`,
`IMPUTACION_PAGO_GRUPAL` y `CAMBIO_RESPONSABILIDAD_GRUPAL`; `INVITACION_COLABORATIVA` recibe
`responsabilidad_invitada` y `DEUDA_DIRECTA` las columnas de procedencia `origen_deuda_grupal_id` y
`origen_operacion_id`. Los checks de recurso/tipo se extienden con `DEUDA_GRUPAL`, `PAGO_GRUPAL`,
`CAMBIO_REPARTO` y `SALIDA_DEUDA`; restricciones, índices y RLS como en T11.

El pendiente de un participante puede superar su responsabilidad original tras reasignaciones (el check
solo exige ≥ 0); el original queda fijo como historial del reparto inicial.

## Verificación

- Integración HTTP (`ColaboracionGrupalIntegracionTest`): alta con validaciones de suma, aceptación que
  fija responsabilidades, pago con parte propia inmediata y confirmación de los demás, bloqueo por
  operación pendiente, rechazo que conserva hechos, adelanto con deuda directa ligada y su duplicado,
  reparto confirmado, salida con reasignación y saldada por pago total.
- Suite backend: `.\mvnw.cmd test "-Dtest.timezone=UTC"` (688 en verde).
- Contrato: `.\mvnw.cmd "-Dopenapi.update=true" test -Dtest=OpenApiContractTest`.
- Migración V19 verificada en PostgreSQL 16 (Docker) con flujo real por API.
