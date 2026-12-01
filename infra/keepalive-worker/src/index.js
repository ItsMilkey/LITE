/**
 * Keep-alive de SaveUp en el plan free de Render.
 *
 * Render duerme la instancia a los 15 min sin tráfico entrante y el `schedule`
 * de GitHub Actions no tiene la precisión necesaria (se retrasa horas), así que
 * este Worker hace el ping cada 5 min desde el edge de Cloudflare: mientras
 * Render esté compartido en el cron, un disparo perdido no lo duerme.
 *
 * El ping usa un endpoint público real (`GET /api/v1/app/version`) en vez de la
 * raíz `/`, que responde 404 y no distingue "arriba" de "caído".
 */

const DEFAULT_PING_URL =
  'https://lite-backend-1wn9.onrender.com/api/v1/app/version?plataforma=ANDROID&version=1.0.0';

/**
 * @param {Record<string, string>} env
 * @returns {Promise<string>} una línea de log con el resultado
 */
async function ping(env) {
  const url = env.PING_URL ?? DEFAULT_PING_URL;
  const startedAt = Date.now();
  try {
    // `cacheTtl: 0` evita que el edge sirva una respuesta cacheada: el ping
    // tiene que llegar al origen para contar como actividad.
    const response = await fetch(url, { cf: { cacheTtl: 0 } });
    const elapsed = Date.now() - startedAt;
    return `${new Date().toISOString()} ${response.status} ${elapsed}ms ${url}`;
  } catch (error) {
    const message = error instanceof Error ? error.message : String(error);
    return `${new Date().toISOString()} ERROR ${message} ${url}`;
  }
}

export default {
  /**
   * Cron Trigger: corre según `triggers.crons` de wrangler.toml. El resultado del
   * ping se escribe con `console.log` para que `wrangler tail` muestre, sin abrir
   * Render, una línea por disparo igual a la del ping manual.
   */
  async scheduled(_event, env, ctx) {
    ctx.waitUntil(ping(env).then((linea) => console.log(linea)));
  },

  /**
   * Ejecución manual (`wrangler dev`, o abrir la URL del Worker) para comprobar
   * que el origen responde sin esperar al cron.
   */
  async fetch(_request, env) {
    return new Response(`${await ping(env)}\n`, {
      headers: { 'content-type': 'text/plain; charset=utf-8' },
    });
  },
};
