# Keep-alive de Render free (Cloudflare Worker)

Pinger externo que mantiene despierta la instancia free de Render sin salir del plan
gratuito. Es la pieza **principal** del keep-alive; `.github/workflows/keep_alive.yml` queda
como respaldo.

## Por qué un Worker y no solo GitHub Actions

Los `schedule` de GitHub Actions son *best effort*: se retrasan y se degradan en repos con
poca actividad. Con el cron `*/14` anterior, el workflow se disparó ~3 veces al día en vez de
96, con huecos de hasta 11 h, mientras Render duerme a los 15 min. Resultado: cada apertura de
la app pagaba el cold start (~2-3 min medidos en los logs del propio workflow).

Un Cloudflare Worker con Cron Trigger cada 5 min no depende de GitHub y entra en el plan free
(100 000 peticiones/día; este uso son ~288 al día).

```
Cron de Cloudflare (cada 5 min)
        │
        ▼
GET https://lite-backend-1wn9.onrender.com/api/v1/app/version?plataforma=ANDROID&version=1.0.0
        │
        ▼
Render ve tráfico entrante → no duerme la instancia
```

## Guía de inicio (desde cero)

### 0. Requisitos

- Cuenta de Cloudflare (gratis, sin tarjeta): <https://dash.cloudflare.com/sign-up>.
- Node.js 18 o superior instalado (`node --version`).
- El repo `LITE` clonado; todo se ejecuta desde `backend/infra/keepalive-worker`.

No hace falta instalar `wrangler` global: `npx` lo descarga en la primera ejecución.

### 1. Iniciar sesión en Cloudflare

```sh
cd backend/infra/keepalive-worker
npx wrangler login
```

Abre el navegador, pide autorizar Wrangler y vuelve a la terminal con
`Successfully logged in`. Si la cuenta es nueva, Cloudflare pedirá elegir el subdominio
`*.workers.dev` la primera vez que publiques (es gratis, se elige una vez).

Comprobar la sesión:

```sh
npx wrangler whoami
```

### 2. Revisar la configuración

`wrangler.toml` ya trae lo necesario:

```toml
name = "lite-keepalive"
main = "src/index.js"
compatibility_date = "2026-01-01"

[triggers]
crons = ["*/5 * * * *"]

[vars]
PING_URL = "https://lite-backend-1wn9.onrender.com/api/v1/app/version?plataforma=ANDROID&version=1.0.0"
```

- `crons`: cada 5 min deja 10 min de margen sobre el spin-down de 15 min de Render, así que un
  disparo perdido no duerme la API. El mínimo del plan free es 1 min.
- `PING_URL`: endpoint público del backend (`200` sin credenciales, no toca la base de datos).
  No es un secreto; si el servicio de Render cambia de nombre, se edita aquí.

### 3. Desplegar

```sh
npx wrangler deploy
```

Salida esperada (el subdominio es el tuyo):

```
Uploaded lite-keepalive (1.2 sec)
Deployed lite-keepalive triggers (0.5 sec)
  https://lite-keepalive.<tu-subdominio>.workers.dev
  schedule: */5 * * * *
```

### 4. Verificar

1. **Ping manual**: abrir la URL `https://lite-keepalive.<tu-subdominio>.workers.dev` en el
   navegador. Devuelve una línea de texto:

   ```
   2026-11-30T02:00:00.000Z 200 231ms https://lite-backend-1wn9.onrender.com/api/v1/app/version?...
   ```

   `200` y pocos milisegundos = el backend está despierto y el Worker llega al origen.
   La primera vez puede tardar ~3 min y devolver `502`/`503`: es el cold start que este
   mecanismo evita después.

2. **Cron registrado**: panel de Cloudflare → **Workers & Pages** → `lite-keepalive` →
   pestaña **Triggers**. Debe aparecer `*/5 * * * *` en *Cron Triggers*.

3. **Logs en vivo**:

   ```sh
   npx wrangler tail
   ```

   Debe caer una línea cada 5 min con `200`. En las ejecuciones del cron la línea llega
   dentro de `"logs"`, junto a `"tailAttributes": { "cron": "*/5 * * * *" }`. Deja `tail`
   corriendo al menos un múltiplo de 5 (UTC), que es cuando dispara el cron; el ping manual
   no prueba el `scheduled`.

   > **Windows**: `curl.exe` e `Invoke-WebRequest` pueden fallar con
   > `SEC_E_ILLEGAL_MESSAGE` / "No se puede crear un canal seguro SSL/TLS" al abrir la URL del
   > Worker. No es el Worker: es `schannel` (el TLS de Windows) rechazando el certificado
   > wildcard `*.saveuplite.workers.dev` de Cloudflare. El dominio responde bien desde el
   > navegador, desde Node y desde la app. Para verificar por consola usar
   > `node -e "fetch('https://lite-keepalive.<tu-subdominio>.workers.dev').then(async r=>console.log(r.status, await r.text()))"`
   > o `npx wrangler tail` en vez de `curl`.

4. **Del lado de Render**: en **Logs** del servicio debe haber tráfico cada 5 min y la
   instancia debe seguir en *Running* sin reinicios por inactividad. Una petición manual a
   `GET /api/v1/app/version?plataforma=ANDROID&version=1.0.0` debe responder en décimas de
   segundo, no en minutos.

### 5. Operación

| Quiero… | Comando / acción |
|---|---|
| Cambiar el destino del ping | editar `PING_URL` en `wrangler.toml` y `npx wrangler deploy` |
| Ver logs | `npx wrangler tail` |
| Pausar el cron sin borrar nada | panel → Worker → **Triggers** → quitar el cron, o cambiar `crons = []` y redeploy |
| Borrar todo | `npx wrangler delete` |
| Desplegar desde CI | crear un API token en el panel y usar `CLOUDFLARE_API_TOKEN` con `npx wrangler deploy` |

### 6. Problemas comunes

| Síntoma | Causa probable | Solución |
|---|---|---|
| `You are not authenticated` | sesión caducada | `npx wrangler login` de nuevo |
| El deploy pide elegir subdominio | cuenta nueva sin `workers.dev` | aceptar el subdominio sugerido (gratis) |
| No aparece el cron en el panel | `[triggers]` mal escrito o deploy viejo | revisar `wrangler.toml` y volver a `npx wrangler deploy` |
| La URL del Worker devuelve `502`/`503` | la instancia de Render estaba dormida | esperar ~3 min y reintentar; el cron lo mantendrá despierto |
| Error de cuota | superaste 100 000 peticiones/día | bajar la frecuencia a `*/10 * * * *` |
| `curl`/PowerShell fallan con `SEC_E_ILLEGAL_MESSAGE` o "canal seguro SSL/TLS" | `schannel` de Windows con el certificado wildcard de `*.workers.dev` | verificar con el navegador, `node -e "fetch(...)"` o `npx wrangler tail`; no es un fallo del Worker |
| Render sigue durmiendo | el cron corre pero Render cortó por cuota de horas | revisar *Usage* en el panel de Render (750 h/mes) |

## Coste y cuota de Render

- Cloudflare Workers: plan free, sin tarjeta.
- Render free da **750 horas-instancia al mes por workspace**. Mantener el servicio despierto
  24/7 consume ~744 h en un mes de 31 días: cabe, pero deja muy poco margen para despliegues.
  Si Render corta el servicio por cuota, se recupera solo al inicio del ciclo siguiente; en ese
  caso conviene limitar el ping a la franja horaria de uso (el Worker permite un cron por franja,
  p. ej. `*/5 9-23 * * *`).
- Alternativa equivalente sin escribir código: un monitor HTTP gratuito (UptimeRobot,
  cron-job.org, Better Stack) apuntando a la misma URL cada 5 min. Elegir **una** de las dos
  opciones: dos pingers no aportan nada y solo gastan cuota.
