const SESSION_REREAD_INTERVAL_MS = 60_000;

/**
 * Diz se já se pode reler a sessão pelo motivo da chave, e marca a releitura: uma por minuto, para várias falhas juntas
 * ou repetidas não virarem uma rajada de leituras.
 */
export function shouldRereadSession(key: string): boolean {
  const now = Date.now();
  const last = Number(sessionStorage.getItem(key));
  if (now - last < SESSION_REREAD_INTERVAL_MS) {
    return false;
  }
  sessionStorage.setItem(key, String(now));
  return true;
}
